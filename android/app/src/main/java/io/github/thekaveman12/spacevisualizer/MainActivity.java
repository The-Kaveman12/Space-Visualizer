package io.github.thekaveman12.spacevisualizer;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.media.AudioManager;
import android.media.projection.MediaProjectionConfig;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.WindowManager;
import android.webkit.ConsoleMessage;
import android.webkit.JavascriptInterface;
import android.webkit.PermissionRequest;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.util.Log;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Collections;

/** Shows the visualizer page full screen and feeds it the sound the phone is playing. */
public final class MainActivity extends Activity {
    // Reserved by Android for app content. It never reaches the network, and counts as secure.
    private static final String HOST = "appassets.androidplatform.net", PAGE = "https://" + HOST + "/index.html";
    private static final int ASK_MIC = 1, ASK_CAPTURE = 2, ASK_FILES = 3;

    private WebView web;
    private Runnable granted, denied;
    private ValueCallback<Uri[]> files;
    private boolean direct;
    private Output output;
    private Clicks clicks;

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (Build.VERSION.SDK_INT >= 28) {
            WindowManager.LayoutParams p = getWindow().getAttributes();
            p.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            getWindow().setAttributes(p);
        }
        output = new Output(this);
        output.start();
        clicks = new Clicks(this);
        // An even 60 frames a second looks smoother than an uneven 90 or 120, and runs cooler.
        WindowManager.LayoutParams pace = getWindow().getAttributes();
        pace.preferredRefreshRate = 60;
        getWindow().setAttributes(pace);
        web = new WebView(this);
        web.setBackgroundColor(Color.BLACK);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setAllowFileAccess(false);
        s.setTextZoom(100);
        web.addJavascriptInterface(new Bridge(), "SpaceAudio");
        web.setWebViewClient(new Pages());
        web.setWebChromeClient(new Chrome());
        setContentView(web);
        CaptureService.listener = this::report;
        web.loadUrl(PAGE);
    }

    /** Methods the page can call. They arrive on a background thread. */
    private final class Bridge {
        @JavascriptInterface public String frames() { return AudioTap.frames(); }
        @JavascriptInterface public String route() { return output.json(); }
        /** A small physical tick, honouring the phone's own touch-feedback setting. */
        @JavascriptInterface public void haptic(String kind) {
            int feel = "tick".equals(kind) ? HapticFeedbackConstants.CLOCK_TICK : HapticFeedbackConstants.VIRTUAL_KEY;
            runOnUiThread(() -> getWindow().getDecorView().performHapticFeedback(feel));
        }
        @JavascriptInterface public boolean clicks(boolean on) { if (on) return clicks.start(); clicks.stop(); return true; }
        @JavascriptInterface public String about() {
            AudioManager audio = getSystemService(AudioManager.class);
            String heat = "";
            if (Build.VERSION.SDK_INT >= 29) {
                int h = getSystemService(android.os.PowerManager.class).getCurrentThermalStatus();
                heat = h <= 0 ? "cool" : h == 1 ? "slightly warm" : h == 2 ? "warm, slowing down" : "hot, slowing down";
            }
            try {
                return new org.json.JSONObject().put("phone", Build.MANUFACTURER + " " + Build.MODEL).put("android", Build.VERSION.RELEASE)
                    .put("app", getPackageManager().getPackageInfo(getPackageName(), 0).versionName)
                    .put("volume", audio.getStreamVolume(AudioManager.STREAM_MUSIC) + " of " + audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC))
                    .put("hz", Math.round(getWindowManager().getDefaultDisplay().getRefreshRate())).put("heat", heat).put("sound", AudioTap.state()).toString();
            } catch (org.json.JSONException | PackageManager.NameNotFoundException e) { return "{}"; }
        }
        @JavascriptInterface public boolean playing() { return getSystemService(AudioManager.class).isMusicActive(); }
        @JavascriptInterface public void stop() { runOnUiThread(MainActivity.this::stopListening); }
        @JavascriptInterface public void start(String how) {
            Log.i("SpaceVisualizer", "asked for " + how);
            runOnUiThread(() -> withMic(() -> { if ("capture".equals(how)) askCapture(); else startDirect(); }, () -> report("denied")));
        }
    }

    private void report(String result) {
        runOnUiThread(() -> web.evaluateJavascript("window.onSpaceAudio&&onSpaceAudio('" + result + "')", null));
    }

    private void startDirect() {
        stopListening();
        direct = AudioTap.startDirect();
        report(direct ? "ok" : "unsupported");
    }

    private void askCapture() {
        if (Build.VERSION.SDK_INT < 29) { report("old"); return; }
        MediaProjectionManager m = getSystemService(MediaProjectionManager.class);
        try {
            startActivityForResult(Build.VERSION.SDK_INT >= 34
                ? m.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay())
                : m.createScreenCaptureIntent(), ASK_CAPTURE);
        } catch (ActivityNotFoundException e) { report("unsupported"); }
    }

    private void stopListening() {
        direct = false;
        AudioTap.stop();
        stopService(new Intent(this, CaptureService.class));
    }

    private void withMic(Runnable yes, Runnable no) {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) { yes.run(); return; }
        granted = yes;
        denied = no;
        requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, ASK_MIC);
    }

    @Override public void onRequestPermissionsResult(int code, String[] names, int[] results) {
        if (code != ASK_MIC || granted == null) return;
        Runnable next = results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED ? granted : denied;
        granted = denied = null;
        next.run();
    }

    @Override protected void onActivityResult(int code, int result, Intent data) {
        if (code == ASK_FILES && files != null) {
            files.onReceiveValue(pickedFiles(result, data));
            files = null;
        } else if (code == ASK_CAPTURE) {
            if (result != RESULT_OK || data == null) { report("denied"); return; }
            direct = false;
            startForegroundService(new Intent(this, CaptureService.class).putExtra("consent", data));
        }
    }

    private static Uri[] pickedFiles(int result, Intent data) {
        if (result != RESULT_OK || data == null) return null;
        if (data.getClipData() == null) return data.getData() == null ? null : new Uri[]{data.getData()};
        Uri[] all = new Uri[data.getClipData().getItemCount()];
        for (int i = 0; i < all.length; i++) all[i] = data.getClipData().getItemAt(i).getUri();
        return all;
    }

    /** Serves the page from inside the app and refuses everything else. */
    private final class Pages extends WebViewClient {
        @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
            if (PAGE.equals(r.getUrl().toString())) try {
                return new WebResourceResponse("text/html", "utf-8", getAssets().open("index.html"));
            } catch (IOException e) { Log.e("SpaceVisualizer", "page missing", e); }
            if ("blob".equals(r.getUrl().getScheme()) || "data".equals(r.getUrl().getScheme())) return null;
            return new WebResourceResponse("text/plain", "utf-8", 404, "Not found", Collections.emptyMap(), new ByteArrayInputStream(new byte[0]));
        }
        @Override public void onPageFinished(WebView v, String url) { Log.i("SpaceVisualizer", "page ready"); }
        @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) { return !PAGE.equals(r.getUrl().toString()); }
        @Override public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail d) { recreate(); return true; }
    }

    private final class Chrome extends WebChromeClient {
        @Override public void onPermissionRequest(PermissionRequest r) {
            for (String kind : r.getResources())
                if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(kind) && HOST.equals(r.getOrigin().getHost())) {
                    withMic(() -> r.grant(new String[]{PermissionRequest.RESOURCE_AUDIO_CAPTURE}), r::deny);
                    return;
                }
            r.deny();
        }
        @Override public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> result, FileChooserParams p) {
            if (files != null) files.onReceiveValue(null);
            files = result;
            Intent pick = new Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("audio/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
            try { startActivityForResult(pick, ASK_FILES); } catch (ActivityNotFoundException e) { files = null; return false; }
            return true;
        }
        @Override public boolean onConsoleMessage(ConsoleMessage m) {
            if (m.messageLevel() == ConsoleMessage.MessageLevel.ERROR) Log.e("SpaceVisualizer", "page: " + m.message() + " line " + m.lineNumber());
            else if (m.messageLevel() == ConsoleMessage.MessageLevel.WARNING) Log.w("SpaceVisualizer", "note: " + m.message());
            return true;
        }
    }

    @SuppressWarnings("deprecation") // still the one call that works on every version from 8 up
    @Override public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus);
        if (focus) getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN
            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
    }

    // Direct listening rests while the app is off screen and picks up again on return.
    @Override protected void onStop() { super.onStop(); clicks.stop(); if (direct) AudioTap.stop(); }
    @Override protected void onStart() { super.onStart(); if (direct && !AudioTap.startDirect()) { direct = false; report("stopped"); } }

    @Override protected void onDestroy() {
        stopListening();
        output.stop();
        clicks.stop();
        CaptureService.listener = null;
        web.destroy();
        super.onDestroy();
    }
}
