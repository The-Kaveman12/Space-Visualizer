package io.github.thekaveman12.spacevisualizer;

/** Turns samples into 64 pitch bands in decibels, matching the bands the web page uses. */
final class Spectrum {
    static final int SIZE = 4096, BANDS = 64;
    private final float[] re = new float[SIZE], im = new float[SIZE], cos = new float[SIZE / 2], sin = new float[SIZE / 2];
    private final float[] db = new float[SIZE / 2];

    Spectrum() {
        for (int i = 0; i < SIZE / 2; i++) {
            cos[i] = (float) Math.cos(2 * Math.PI * i / SIZE);
            sin[i] = (float) -Math.sin(2 * Math.PI * i / SIZE);
        }
    }

    /** One character per band, holding (dB + 140) * 2. Short windows are zero-padded. */
    String bands(float[] x, int n, float rate) {
        for (int i = 0; i < SIZE; i++) {
            re[i] = i < n ? x[i] * (float) (.5 - .5 * Math.cos(2 * Math.PI * (i + .5) / n)) : 0;
            im[i] = 0;
        }
        fft();
        float scale = 4f / n; // a full-scale sine reads 0 dB through a Hann window
        for (int i = 0; i < SIZE / 2; i++) {
            float p = (re[i] * re[i] + im[i] * im[i]) * scale * scale;
            db[i] = p < 1e-14f ? -140 : (float) (10 * Math.log10(p));
        }
        float hz = rate / SIZE;
        char[] out = new char[BANDS];
        for (int b = 0; b < BANDS; b++) {
            double f0 = 38 * Math.pow(340, b / (double) BANDS) / hz, f1 = 38 * Math.pow(340, (b + 1) / (double) BANDS) / hz;
            float v = -140;
            if (f1 - f0 < 1.5) {
                double c = (f0 + f1) / 2;
                int k = (int) c;
                v = db[k] + (db[k + 1] - db[k]) * (float) (c - k);
            } else for (int k = (int) Math.ceil(f0); k <= f1 && k < db.length; k++) v = Math.max(v, db[k]);
            out[b] = (char) Math.round((Math.max(-140, Math.min(20, v)) + 140) * 2 + 1);
        }
        return new String(out);
    }

    private void fft() {
        for (int i = 1, j = 0; i < SIZE; i++) {
            int bit = SIZE >> 1;
            for (; (j & bit) != 0; bit >>= 1) j ^= bit;
            j ^= bit;
            if (i < j) { float t = re[i]; re[i] = re[j]; re[j] = t; }
        }
        for (int len = 2; len <= SIZE; len <<= 1) {
            int half = len / 2, step = SIZE / len;
            for (int s = 0; s < SIZE; s += len) for (int k = 0; k < half; k++) {
                int a = s + k, b = a + half;
                float wr = cos[k * step], wi = sin[k * step], r = re[b] * wr - im[b] * wi, q = re[b] * wi + im[b] * wr;
                re[b] = re[a] - r; im[b] = im[a] - q; re[a] += r; im[a] += q;
            }
        }
    }
}
