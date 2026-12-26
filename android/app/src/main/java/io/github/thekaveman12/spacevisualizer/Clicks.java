package io.github.thekaveman12.spacevisualizer;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.util.Log;

/** Plays slow, even clicks as ordinary music, so they reach the ear by the same road a song does. */
final class Clicks {
    private static final int RATE = 48000, PERIOD = 57600; // one every 1.2 seconds: must match ClickSetup in index.html
    private final AudioManager audio;
    private final AudioAttributes music = new AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build();
    // Borrows the speaker: other players pause for the setup and may carry on afterwards.
    private final AudioFocusRequest focus = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
        .setAudioAttributes(music).setOnAudioFocusChangeListener(change -> { if (change < 0) stop(); }).build();
    private Thread player;

    Clicks(Context c) { audio = c.getSystemService(AudioManager.class); }

    synchronized boolean start() {
        stop();
        if (audio.requestAudioFocus(focus) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return false;
        player = new Thread(this::play, "clicks");
        player.start();
        Log.i("SpaceVisualizer", "clicks started");
        return true;
    }

    synchronized void stop() {
        if (player == null) return;
        player.interrupt();
        player = null;
        audio.abandonAudioFocusRequest(focus);
    }

    private static short[] click() {
        short[] out = new short[PERIOD * 2];
        for (int i = 0; i < RATE * 16 / 100; i++) {
            double t = i / (double) RATE;
            double s = .45 * (Math.sin(2 * Math.PI * 95 * t) * Math.exp(-28 * t) + .6 * Math.sin(2 * Math.PI * 1800 * t) * Math.exp(-180 * t));
            out[2 * i] = out[2 * i + 1] = (short) (s * 32767);
        }
        return out;
    }

    private void play() {
        AudioTrack t = null;
        try {
            int size = Math.max(19200, AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT));
            t = new AudioTrack.Builder().setAudioAttributes(music).setBufferSizeInBytes(size)
                .setAudioFormat(new AudioFormat.Builder().setSampleRate(RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build()).build();
            t.play();
            short[] cycle = click();
            int at = cycle.length - RATE; // half a second of quiet first
            while (!Thread.currentThread().isInterrupted()) {
                int n = t.write(cycle, at, Math.min(1920, cycle.length - at));
                if (n < 0) break;
                at = (at + n) % cycle.length;
            }
        } catch (RuntimeException e) {
            Log.w("SpaceVisualizer", "clicks failed", e);
        } finally {
            if (t != null) {
                try { t.pause(); t.flush(); } catch (IllegalStateException ignored) { }      // silence at once, not after the buffer runs out
                t.release();
                Log.i("SpaceVisualizer", "clicks stopped");
            }
        }
    }
}
