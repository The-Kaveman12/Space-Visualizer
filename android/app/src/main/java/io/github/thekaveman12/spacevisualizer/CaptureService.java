package io.github.thekaveman12.spacevisualizer;

import android.annotation.SuppressLint;
import android.annotation.TargetApi;
import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioPlaybackCaptureConfiguration;
import android.media.AudioRecord;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.Log;

/** Backup listening: Android 10's playback capture. Only sound is read, never the screen. */
@TargetApi(29)
public final class CaptureService extends Service {
    interface Listener { void onCapture(String result); }
    static final String STOP = "stop";
    static Listener listener;
    private MediaProjection projection;
    private Object session;
    private final Handler retry = new Handler(Looper.getMainLooper());

    @Override public IBinder onBind(Intent intent) { return null; }

    @SuppressLint("MissingPermission")
    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null || STOP.equals(intent.getAction())) { stopSelf(); return START_NOT_STICKY; }
        try {
            startForeground(1, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
            Intent consent = intent.getParcelableExtra("consent");
            projection = getSystemService(MediaProjectionManager.class).getMediaProjection(Activity.RESULT_OK, consent);
            projection.registerCallback(new MediaProjection.Callback() {
                @Override public void onStop() { stopSelf(); }
            }, new Handler(Looper.getMainLooper()));
            listen(6);
        } catch (RuntimeException e) {
            Log.w("SpaceVisualizer", "playback capture failed", e);
            tell("unsupported");
            stopSelf();
        }
        return START_NOT_STICKY;
    }

    /** Android sometimes needs a moment after permission is given before it hands over a working recorder. */
    @SuppressLint("MissingPermission")
    private void listen(int tries) {
        AudioRecord record = null;
        try {
            record = new AudioRecord.Builder()
                .setAudioFormat(new AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(48000).setChannelMask(AudioFormat.CHANNEL_IN_MONO).build())
                .setAudioPlaybackCaptureConfig(new AudioPlaybackCaptureConfiguration.Builder(projection)
                    .addMatchingUsage(AudioAttributes.USAGE_MEDIA).addMatchingUsage(AudioAttributes.USAGE_GAME)
                    .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN).build())
                .build();
        } catch (RuntimeException e) { Log.w("SpaceVisualizer", "recorder not ready", e); }
        if (record != null && record.getState() == AudioRecord.STATE_INITIALIZED) {
            session = AudioTap.startCapture(record);
            tell("ok");
            return;
        }
        if (record != null) record.release();
        if (tries > 1) { retry.postDelayed(() -> listen(tries - 1), 300); return; }
        Log.w("SpaceVisualizer", "playback capture failed: no recorder");
        tell("unsupported");
        stopSelf();
    }

    private Notification notification() {
        getSystemService(NotificationManager.class).createNotificationChannel(
            new NotificationChannel("listening", "Listening", NotificationManager.IMPORTANCE_LOW));
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        PendingIntent stop = PendingIntent.getService(this, 1, new Intent(this, CaptureService.class).setAction(STOP), PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, "listening").setSmallIcon(R.drawable.icon_front)
            .setContentTitle("Listening to your music").setContentText("Sound only. It is never recorded.")
            .setContentIntent(open).addAction(new Notification.Action.Builder(null, "Stop", stop).build()).setOngoing(true).build();
    }

    private static void tell(String result) { if (listener != null) listener.onCapture(result); }

    @Override public void onDestroy() {
        retry.removeCallbacksAndMessages(null);
        if (AudioTap.stopIfCurrent(session)) tell("stopped");
        if (projection != null) projection.stop();
        super.onDestroy();
    }
}
