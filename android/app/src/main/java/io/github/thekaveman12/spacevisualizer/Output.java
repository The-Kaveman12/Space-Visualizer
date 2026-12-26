package io.github.thekaveman12.spacevisualizer;

import android.annotation.SuppressLint;
import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioDeviceCallback;
import android.media.AudioDeviceInfo;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTimestamp;
import android.media.AudioTrack;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import java.util.Arrays;
import java.util.List;
import org.json.JSONException;
import org.json.JSONObject;

/** Knows where the music is coming out, and how long that speaker or headphone takes to play it. */
final class Output {
    private final AudioManager audio;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable measure = () -> new Thread(this::measure, "output-delay").start();
    private volatile String id = "speaker", name = "Phone speaker";
    private volatile boolean bluetooth;
    private volatile int latency;
    private final AudioDeviceCallback watcher = new AudioDeviceCallback() {
        @Override public void onAudioDevicesAdded(AudioDeviceInfo[] d) { changed(); }
        @Override public void onAudioDevicesRemoved(AudioDeviceInfo[] d) { changed(); }
    };

    Output(Context c) { audio = c.getSystemService(AudioManager.class); }
    void start() { audio.registerAudioDeviceCallback(watcher, main); }
    void stop() { audio.unregisterAudioDeviceCallback(watcher); main.removeCallbacks(measure); }

    private void changed() {
        main.removeCallbacks(measure);
        find();
        main.postDelayed(measure, 1200); // let the new route settle first
    }

    String json() {
        try {
            return new JSONObject().put("id", id).put("name", name).put("bluetooth", bluetooth).put("latency", latency)
                .put("volume", audio.getStreamVolume(AudioManager.STREAM_MUSIC))
                .put("loudest", audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)).toString();
        } catch (JSONException e) { return "{}"; }
    }

    private static AudioAttributes music() {
        return new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build();
    }

    private static int rank(int type) {
        switch (type) {
            case AudioDeviceInfo.TYPE_BLUETOOTH_A2DP: case 26 /* BLE headset */: case 27 /* BLE speaker */: return 4;
            case AudioDeviceInfo.TYPE_USB_HEADSET: case AudioDeviceInfo.TYPE_USB_DEVICE: return 3;
            case AudioDeviceInfo.TYPE_WIRED_HEADPHONES: case AudioDeviceInfo.TYPE_WIRED_HEADSET: return 2;
            case AudioDeviceInfo.TYPE_BUILTIN_SPEAKER: return 1;
            default: return 0;
        }
    }

    private void find() {
        List<AudioDeviceInfo> all = Arrays.asList(audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS));
        if (Build.VERSION.SDK_INT >= 33) {
            List<AudioDeviceInfo> now = audio.getAudioDevicesForAttributes(music());
            if (!now.isEmpty()) all = now;
        }
        AudioDeviceInfo best = null;
        for (AudioDeviceInfo d : all) if (best == null || rank(d.getType()) > rank(best.getType())) best = d;
        if (best == null) return;
        int rank = rank(best.getType());
        bluetooth = rank == 4;
        name = rank == 1 ? "Phone speaker" : rank == 2 ? "Wired headphones" : String.valueOf(best.getProductName());
        id = best.getType() + ":" + (rank > 2 ? name : "");
    }

    /** Plays a second of silence and asks Android when each part of it reached the ear. */
    @SuppressLint("NewApi")
    private synchronized void measure() {
        AudioTrack t = null;
        try {
            int rate = 48000, size = Math.max(9600, AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT));
            t = new AudioTrack.Builder().setAudioAttributes(music()).setBufferSizeInBytes(size)
                .setAudioFormat(new AudioFormat.Builder().setSampleRate(rate).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build()).build();
            t.play();
            short[] quiet = new short[1920]; // 20 ms
            AudioTimestamp heard = new AudioTimestamp();
            long[] found = new long[90];
            int n = 0;
            for (int i = 0; i < 90; i++) {
                if (t.write(quiet, 0, quiet.length) < 0) break;
                if (i < 30 || !t.getTimestamp(heard)) continue;
                long mixed = t.getPlaybackHeadPosition() & 0xffffffffL;
                long atEar = heard.framePosition + (System.nanoTime() - heard.nanoTime) * rate / 1000000000L;
                found[n++] = (mixed - atEar) * 1000 / rate;
            }
            if (n > 10) {
                Arrays.sort(found, 0, n);
                latency = (int) Math.max(0, Math.min(800, found[n / 2]));
            }
            Log.i("SpaceVisualizer", "output delay " + latency + " ms, bluetooth " + bluetooth);
        } catch (RuntimeException e) {
            Log.w("SpaceVisualizer", "could not measure output delay", e);
        } finally {
            if (t != null) t.release();
        }
    }
}
