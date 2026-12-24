package io.github.thekaveman12.spacevisualizer;

import android.annotation.SuppressLint;
import android.media.AudioRecord;
import android.media.audiofx.Visualizer;
import android.util.Log;

/** Reads the phone's own sound output and keeps the latest spectrum ready for the page. */
final class AudioTap {
    private static final String TAG = "SpaceVisualizer";
    private static volatile String latest = "";
    private static Worker worker;

    private AudioTap() {}

    static String bands() { return latest; }

    /** Android's own visualizer on session 0: the mix of everything that is playing. */
    static synchronized boolean startDirect() {
        stop();
        Visualizer v = null;
        try {
            v = new Visualizer(0);
            v.setEnabled(false);
            int size = Math.min(Spectrum.SIZE, Visualizer.getCaptureSizeRange()[1]);
            v.setCaptureSize(size);
            v.setScalingMode(Visualizer.SCALING_MODE_NORMALIZED);
            if (v.setEnabled(true) != Visualizer.SUCCESS) throw new IllegalStateException("could not enable");
            run(new DirectWorker(v, size));
            Log.i(TAG, "direct listening started, " + size + " samples");
            return true;
        } catch (RuntimeException e) {
            Log.w(TAG, "direct listening unavailable", e);
            if (v != null) v.release();
            return false;
        }
    }

    /** Returns a handle, so the capture service can only ever end its own session. */
    static synchronized Object startCapture(AudioRecord record) {
        stop();
        record.startRecording();
        run(new CaptureWorker(record));
        Log.i(TAG, "playback capture started");
        return worker;
    }

    static synchronized boolean stopIfCurrent(Object handle) {
        if (handle == null || handle != worker) return false;
        stop();
        return true;
    }

    static synchronized void stop() {
        if (worker != null) worker.finish();
        worker = null;
        latest = "";
    }

    private static void run(Worker w) { worker = w; w.start(); }

    private abstract static class Worker extends Thread {
        final Spectrum spectrum = new Spectrum();
        final float[] samples = new float[Spectrum.SIZE];
        volatile boolean running = true;
        private boolean heard;

        Worker() { super("audio-tap"); }
        abstract boolean step() throws InterruptedException;
        abstract void close();

        @Override public void run() {
            try {
                while (running && step()) { /* step() does the waiting */ }
            } catch (InterruptedException | RuntimeException e) {
                if (running) Log.w(TAG, "listening stopped", e);
            } finally {
                close();
            }
        }
        void publish(int n, float rate, boolean sound) {
            if (sound && !heard) { heard = true; Log.i(TAG, "hearing audio"); }
            String s = sound ? spectrum.bands(samples, n, rate) : "";
            if (running) latest = s;
        }
        void finish() {
            running = false;
            interrupt();
            if (Thread.currentThread() != this) try { join(500); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        }
    }

    private static final class DirectWorker extends Worker {
        private final Visualizer v;
        private final byte[] wave;
        private final float rate;

        DirectWorker(Visualizer v, int size) { this.v = v; wave = new byte[size]; rate = v.getSamplingRate() / 1000f; }

        @Override boolean step() throws InterruptedException {
            if (v.getWaveForm(wave) == Visualizer.SUCCESS) {
                boolean sound = false;
                for (int i = 0; i < wave.length; i++) {
                    int s = (wave[i] & 255) - 128;
                    samples[i] = s / 128f;
                    if (s > 1 || s < -1) sound = true;
                }
                publish(wave.length, rate, sound);
            }
            sleep(14);
            return true;
        }
        @Override void close() { try { v.setEnabled(false); } catch (RuntimeException ignored) { } v.release(); }
    }

    private static final class CaptureWorker extends Worker {
        private final AudioRecord record;
        private final short[] chunk = new short[768];

        CaptureWorker(AudioRecord record) { this.record = record; }

        @SuppressLint("MissingPermission")
        @Override boolean step() {
            int n = record.read(chunk, 0, chunk.length);
            if (n < 0) return false;
            System.arraycopy(samples, n, samples, 0, samples.length - n);
            for (int i = 0; i < n; i++) samples[samples.length - n + i] = chunk[i] / 32768f;
            float peak = 0;
            for (float s : samples) peak = Math.max(peak, Math.abs(s));
            publish(samples.length, record.getSampleRate(), peak > .0002f);
            return true;
        }
        @Override void close() { try { record.stop(); } catch (RuntimeException ignored) { } record.release(); }
    }
}
