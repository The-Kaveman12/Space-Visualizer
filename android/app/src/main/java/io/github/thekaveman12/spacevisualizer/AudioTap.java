package io.github.thekaveman12.spacevisualizer;

import android.annotation.SuppressLint;
import android.media.AudioRecord;
import android.media.AudioTimestamp;
import android.media.audiofx.Visualizer;
import android.util.Log;
import java.util.ArrayDeque;
import java.util.Arrays;

/** Reads the phone's own sound output and keeps the latest spectrum ready for the page. */
final class AudioTap {
    private static final String TAG = "SpaceVisualizer";
    private static final String SILENCE = String.valueOf(new char[Spectrum.BANDS]).replace('\0', '\1');
    private static final ArrayDeque<Frame> queue = new ArrayDeque<>();
    private static Worker worker;

    private AudioTap() {}

    private static final class Frame {
        final long at;
        final String bands;
        final boolean boosted;
        Frame(long at, String bands, boolean boosted) { this.at = at; this.bands = bands; this.boosted = boosted; }
    }

    /** Everything heard since the last call: for each slice, its age in ms (+1, and +8192 if boosted), then its 64 bands. */
    static String frames() {
        synchronized (queue) {
            StringBuilder out = new StringBuilder(queue.size() * 65);
            long now = System.nanoTime();
            for (Frame f : queue) out.append((char) (Math.max(1, Math.min(5000, (now - f.at) / 1000000 + 1)) + (f.boosted ? 8192 : 0))).append(f.bands);
            queue.clear();
            return out.toString();
        }
    }

    /** Android's own visualizer on session 0: the mix of everything that is playing. */
    static synchronized boolean startDirect() {
        stop();
        Visualizer v = null;
        try {
            v = new Visualizer(0);
            v.setEnabled(false);
            int size = Math.min(Spectrum.SIZE, Visualizer.getCaptureSizeRange()[1]);
            v.setCaptureSize(size);
            // "Normalized" scales every few milliseconds to its own peak, which flattens beats and drops.
            v.setScalingMode(Visualizer.SCALING_MODE_AS_PLAYED);
            v.setMeasurementMode(Visualizer.MEASUREMENT_MODE_PEAK_RMS);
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

    /** For the page's check screen. */
    static synchronized String state() {
        Worker w = worker;
        return w == null ? "off" : (w instanceof DirectWorker ? "direct" : "backup") + (w.boosted ? ", boosted" : "") + ", " + Math.round(w.peakDb) + " dB, repeats " + w.repeats;
    }

    static synchronized void stop() {
        if (worker != null) worker.finish();
        worker = null;
        synchronized (queue) { queue.clear(); }
    }

    private static void run(Worker w) { worker = w; w.start(); }

    private static final int WINDOW = 1024;

    private abstract static class Worker extends Thread {
        final Spectrum spectrum = new Spectrum();
        final float[] samples = new float[Spectrum.SIZE];
        volatile boolean running = true;
        private boolean heard;
        volatile boolean boosted;
        volatile float peakDb = -96;
        volatile int repeats, readings;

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
        void publish(int n, float rate, boolean sound, long at) {
            if (sound && !heard) { heard = true; Log.i(TAG, "hearing audio"); }
            Frame f = new Frame(at, sound ? spectrum.bands(samples, n, rate) : SILENCE, boosted);
            synchronized (queue) {
                if (!running) return;
                queue.add(f);
                if (queue.size() > 60) queue.poll();
            }
        }
        void finish() {
            running = false;
            interrupt();
            if (Thread.currentThread() != this) try { join(500); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        }
    }

    private static final class DirectWorker extends Worker {
        private final Visualizer v;
        private final byte[] wave, before;
        private final float rate;

        DirectWorker(Visualizer v, int size) { this.v = v; wave = new byte[size]; before = new byte[size]; rate = v.getSamplingRate() / 1000f; }

        private final Visualizer.MeasurementPeakRms level = new Visualizer.MeasurementPeakRms();
        private int loudest = 127, ticks;
        private double top = -3000; // loudest recent level, in hundredths of a dB

        @Override boolean step() throws InterruptedException {
            long at = System.nanoTime();
            if (v.getWaveForm(wave) == Visualizer.SUCCESS) {
                int peak = 0;
                // When its feed stalls, Android returns the last sound again. Passing that on would look like a held note.
                boolean same = Arrays.equals(wave, before);
                System.arraycopy(wave, 0, before, 0, wave.length);
                readings++;
                if (same && !flat(wave)) { repeats++; sleep(4); return true; }
                for (byte b : wave) peak = Math.max(peak, Math.abs((b & 255) - 128));
                float gain = 1 / 128f;
                if (v.getMeasurementPeakRms(level) == Visualizer.SUCCESS) peakDb = Math.max(-96, level.mPeak / 100f);
                if (boosted && peak > 0) {
                    // Put the ups and downs back, measured against the loudest recent moment instead of the volume
                    // setting, so the beat reads the same however low the phone is turned.
                    top = Math.max(level.mPeak, Math.max(-5600, top - .4));
                    gain = (float) Math.pow(10, Math.max(-9600, level.mPeak - top) / 2000.0) / peak;
                }
                for (int i = 0; i < wave.length; i++) samples[i] = ((wave[i] & 255) - 128) * gain;
                publish(wave.length, rate, peak > (boosted ? 1 : 0), at);
                adapt(peak);
            }
            sleep(Math.max(1, 9 - (System.nanoTime() - at) / 1000000));
            return true;
        }

        private static boolean flat(byte[] w) {
            for (byte b : w) if (Math.abs((b & 255) - 128) > 1) return false;
            return true;
        }

        /** Very low volume leaves only a few steps of detail. Then borrow Android's boost and undo its scaling. */
        private void adapt(int peak) {
            loudest = Math.max(peak, loudest);
            if (++ticks < 300) return;
            ticks = 0;
            if (!boosted && loudest > 0 && loudest < 5) setBoost(true);
            else if (boosted && level.mPeak > -2400) setBoost(false);
            loudest = 0;
        }
        private void setBoost(boolean on) {
            boosted = on;
            top = level.mPeak;
            v.setScalingMode(on ? Visualizer.SCALING_MODE_NORMALIZED : Visualizer.SCALING_MODE_AS_PLAYED);
            Log.i(TAG, "quiet boost " + on);
        }
        @Override void close() { Log.i(TAG, "direct listening ended, " + readings + " readings, " + repeats + " repeats"); try { v.setEnabled(false); } catch (RuntimeException ignored) { } v.release(); }
    }

    private static final class CaptureWorker extends Worker {
        private final AudioRecord record;
        private final short[] chunk = new short[480]; // 10 ms
        private final AudioTimestamp stamp = new AudioTimestamp();
        private final float[] recent = new float[WINDOW];
        private long total;

        CaptureWorker(AudioRecord record) { this.record = record; }

        @SuppressLint("MissingPermission")
        @Override boolean step() {
            int n = record.read(chunk, 0, chunk.length);
            if (n < 0) return false;
            long at = System.nanoTime();
            total += n;
            // When were these samples really played into the mix? Falls back to "just now".
            if (record.getTimestamp(stamp, AudioTimestamp.TIMEBASE_MONOTONIC) == AudioRecord.SUCCESS) {
                long real = stamp.nanoTime + (total - stamp.framePosition) * 1000000000L / record.getSampleRate();
                if (real < at && at - real < 300000000L) at = real;
            }
            System.arraycopy(recent, n, recent, 0, WINDOW - n);
            for (int i = 0; i < n; i++) recent[WINDOW - n + i] = chunk[i] / 32768f;
            float peak = 0;
            for (float x : recent) peak = Math.max(peak, Math.abs(x));
            peakDb = (float) Math.max(-96, 20 * Math.log10(peak + 1e-6));
            System.arraycopy(recent, 0, samples, 0, WINDOW);
            publish(WINDOW, record.getSampleRate(), peak > .0002f, at);
            return true;
        }
        @Override void close() { try { record.stop(); } catch (RuntimeException ignored) { } record.release(); }
    }
}
