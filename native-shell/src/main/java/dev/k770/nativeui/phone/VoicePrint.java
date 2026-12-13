package dev.k770.nativeui.phone;

import java.util.Arrays;
import java.util.List;
import java.util.zip.CRC32;

/** Offline matching of isolated, previously recorded words. */
final class VoicePrint {
    private static final int RATE = 16000, WINDOW = 400, HOP = 160, FFT = 512;
    private static final int MIN_FRAMES = 14, MAX_FRAMES = 1 + (4 * RATE - WINDOW) / HOP;
    private static final int BANDS = 18, STRIDE = BANDS + 1;
    // VP, format version, then signed quarter-dB features per frame and a CRC32.
    private static final int HEADER = 3, CHECKSUM = 4;
    // Mean squared error in dB. Require a closer fit to act on a command.
    private static final double CONFIRM_LIMIT = 12, MATCH_LIMIT = 10;
    private static final double[] TAPER = new double[WINDOW];
    private static final double[] COS = new double[FFT / 2], SIN = new double[FFT / 2];
    private static final int[] EDGE = new int[BANDS + 2];

    static {
        for (int i = 0; i < WINDOW; i++)
            TAPER[i] = 0.5 - 0.5 * Math.cos(2 * Math.PI * i / (WINDOW - 1));
        for (int i = 0; i < FFT / 2; i++) {
            COS[i] = Math.cos(2 * Math.PI * i / FFT);
            SIN[i] = -Math.sin(2 * Math.PI * i / FFT);
        }
        // Equally spaced on the mel scale, from 100 to 6400 Hz.
        for (int i = 0; i < EDGE.length; i++) {
            double hz = 800 * Math.pow(7100.0 / 800, (double) i / (BANDS + 1)) - 700;
            EDGE[i] = (int) Math.round(hz * FFT / RATE);
        }
    }

    private VoicePrint() {}

    static byte[] encode(short[] pcm) {
        if (pcm == null || pcm.length < WINDOW + (MIN_FRAMES - 1) * HOP || pcm.length > 4 * RATE)
            throw new IllegalArgumentException("Invalid recording length");

        int frames = 1 + (pcm.length - WINDOW) / HOP;
        double[] power = new double[frames];
        double peak = 0;
        int clipped = 0;
        for (short sample : pcm) if (Math.abs((int) sample) >= 32760) clipped++;
        if (clipped > pcm.length / 20) throw new IllegalArgumentException("Clipped recording");
        for (int i = 0; i < frames; i++) {
            double sum = 0, squares = 0;
            for (int j = 0; j < WINDOW; j++) {
                double x = pcm[i * HOP + j];
                sum += x;
                squares += x * x;
            }
            power[i] = (squares - sum * sum / WINDOW) / WINDOW;
            peak = Math.max(peak, power[i]);
        }
        if (peak < 150 * 150) throw new IllegalArgumentException("Recording too quiet");
        double active = Math.max(80 * 80, peak * 0.01);
        int start = 0, end = frames;
        while (power[start] < active) start++;
        while (power[end - 1] < active) end--;

        int count = end - start;
        if (count < MIN_FRAMES) throw new IllegalArgumentException("Word too short");
        byte[] out = new byte[HEADER + STRIDE * count + CHECKSUM];
        out[0] = 'V';
        out[1] = 'P';
        out[2] = 1;
        double[] re = new double[FFT], im = new double[FFT], bands = new double[BANDS];
        double[] block = new double[BANDS], sum = new double[BANDS], squares = new double[BANDS];
        int blocks = 0;
        int strong = 0, voiced = 0;
        for (int i = start; i < end; i++) {
            int offset = HEADER + STRIDE * (i - start);
            double level = 10 * Math.log10(Math.max(0.0001, power[i] / peak));
            out[offset + BANDS] = (byte) Math.round(4 * Math.max(-28, level));
            if (power[i] < active * 0.25) continue;
            double concentration = spectrum(pcm, i * HOP, re, im, bands);
            boolean loud = power[i] >= active;
            if (loud) {
                strong++;
                if (concentration > 0.085) voiced++;
            }
            for (int b = 0; b < BANDS; b++) {
                out[offset + b] = (byte) Math.round(4 * bands[b]);
                if (loud) block[b] += bands[b];
            }
            // Average successive active frames so random fluctuations in
            // stationary noise do not count as a changing spectral envelope.
            if (loud && strong % 5 == 0) {
                blocks++;
                for (int b = 0; b < BANDS; b++) {
                    double value = block[b] / 5;
                    sum[b] += value;
                    squares[b] += value * value;
                    block[b] = 0;
                }
            }
        }
        // Require sustained energy, some tonal structure and changes in spectral
        // shape. Gain changes alone should not turn a steady sound into a word.
        if (strong < MIN_FRAMES || strong * 4 < count || voiced * 4 < strong)
            throw new IllegalArgumentException("Insufficient voiced sound");
        double variation = 0;
        for (int b = 0; b < BANDS; b++)
            variation += (squares[b] - sum[b] * sum[b] / blocks) / blocks;
        if (variation / BANDS < 4) throw new IllegalArgumentException("Stationary sound");

        int crc = checksum(out);
        for (int i = 0; i < CHECKSUM; i++)
            out[out.length - CHECKSUM + i] = (byte) (crc >>> (8 * i));
        return out;
    }

    // Return the fraction of spectral power carried by the strongest bin.
    private static double spectrum(short[] pcm, int start, double[] re, double[] im, double[] bands) {
        double mean = 0;
        for (int i = 0; i < WINDOW; i++) mean += pcm[start + i];
        mean /= WINDOW;
        for (int i = 0; i < WINDOW; i++) re[i] = (pcm[start + i] - mean) * TAPER[i];
        Arrays.fill(re, WINDOW, FFT, 0);
        Arrays.fill(im, 0);
        fft(re, im);

        double total = 0, largest = 0;
        for (int i = 1; i < FFT / 2; i++) {
            re[i] = re[i] * re[i] + im[i] * im[i];
            total += re[i];
            largest = Math.max(largest, re[i]);
        }
        double peak = 1;
        for (int b = 0; b < BANDS; b++) {
            int left = EDGE[b], center = EDGE[b + 1], right = EDGE[b + 2];
            double value = 0;
            for (int k = left + 1; k <= center; k++) value += re[k] * (k - left) / (center - left);
            for (int k = center + 1; k < right; k++) value += re[k] * (right - k) / (right - center);
            bands[b] = 2 * value / (right - left);
            peak = Math.max(peak, bands[b]);
        }
        // Limit sensitivity to the noise floor, then discard overall gain.
        double average = 0;
        for (int b = 0; b < BANDS; b++) {
            bands[b] = Math.max(-28, 10 * Math.log10(bands[b] / peak));
            average += bands[b] / BANDS;
        }
        for (int b = 0; b < BANDS; b++) bands[b] -= average;
        return largest / Math.max(1, total);
    }

    private static void fft(double[] re, double[] im) {
        // Bit-reverse the real input. All imaginary values are initially zero.
        for (int i = 0; i < FFT; i++) {
            int j = Integer.reverse(i) >>> (32 - Integer.numberOfTrailingZeros(FFT));
            if (j > i) {
                double x = re[i];
                re[i] = re[j];
                re[j] = x;
            }
        }
        for (int size = 2; size <= FFT; size *= 2) {
            for (int base = 0; base < FFT; base += size) {
                for (int i = base; i < base + size / 2; i++) {
                    int j = i + size / 2, k = (i - base) * (FFT / size);
                    double r = re[j] * COS[k] - im[j] * SIN[k];
                    double s = re[j] * SIN[k] + im[j] * COS[k];
                    re[j] = re[i] - r;
                    im[j] = im[i] - s;
                    re[i] += r;
                    im[i] += s;
                }
            }
        }
    }

    private static int checksum(byte[] data) {
        CRC32 crc = new CRC32();
        crc.update(data, 0, data.length - CHECKSUM);
        return (int) crc.getValue();
    }

    static boolean valid(byte[] data) {
        if (data == null) return false;
        int size = data.length - HEADER - CHECKSUM;
        if (size < MIN_FRAMES * STRIDE || size > MAX_FRAMES * STRIDE || size % STRIDE != 0
                || data[0] != 'V' || data[1] != 'P' || data[2] != 1) return false;
        int crc = checksum(data);
        for (int i = 0; i < CHECKSUM; i++)
            if (data[data.length - CHECKSUM + i] != (byte) (crc >>> (8 * i))) return false;
        // A centered, quantized frame has at most half a step of rounding
        // error per band. Relative levels must include a peak at zero dB.
        boolean peak = false, shaped = false;
        for (int offset = HEADER; offset < HEADER + size; offset += STRIDE) {
            int sum = 0;
            for (int b = 0; b < BANDS; b++) {
                int value = data[offset + b];
                if (Math.abs(value) > 112) return false;
                sum += value;
                if (value != 0) shaped = true;
            }
            int level = data[offset + BANDS];
            if (Math.abs(sum) > BANDS / 2 || level < -112 || level > 0) return false;
            if (level == 0) peak = true;
        }
        return peak && shaped;
    }

    static boolean same(byte[] a, byte[] b) {
        return valid(a) && valid(b) && distance(a, b) <= CONFIRM_LIMIT;
    }

    static int match(byte[] query, List<byte[]> samples) {
        if (!valid(query) || samples == null || samples.isEmpty() || samples.size() > 32) return -1;
        double best = Double.POSITIVE_INFINITY, second = Double.POSITIVE_INFINITY;
        int result = -1;
        for (int i = 0; i < samples.size(); i++) {
            byte[] sample = samples.get(i);
            if (!valid(sample)) return -1;
            double score = distance(query, sample);
            if (score < best) {
                second = best;
                best = score;
                result = i;
            } else if (score < second) second = score;
        }
        return best <= MATCH_LIMIT && second > best * 1.4 + 2 ? result : -1;
    }

    // Symmetric DTW. Each step consumes (1,1), (2,1) or (1,2) frames and
    // charges for every consumed frame. Keep three rows and a 20% timing band.
    private static double distance(byte[] a, byte[] b) {
        int n = (a.length - HEADER - CHECKSUM) / STRIDE;
        int m = (b.length - HEADER - CHECKSUM) / STRIDE;
        if (Math.max(n, m) > 1.6 * Math.min(n, m)) return Double.POSITIVE_INFINITY;
        double[] older = new double[m + 1], prev = new double[m + 1], row = new double[m + 1];
        double[] lastCost = new double[m + 1], cost = new double[m + 1];
        Arrays.fill(prev, Double.POSITIVE_INFINITY);
        prev[0] = 0;
        for (int i = 1; i <= n; i++) {
            Arrays.fill(row, Double.POSITIVE_INFINITY);
            Arrays.fill(cost, Double.POSITIVE_INFINITY);
            // |i/n - j/m| <= 1/5, identical in both comparison directions.
            int band = n * m / 5;
            int from = Math.max(1, (i * m - band + n - 1) / n);
            int to = Math.min(m, (i * m + band) / n);
            for (int j = from; j <= to; j++) {
                cost[j] = local(a, i, b, j);
                double path = prev[j - 1];
                if (i > 1) path = Math.min(path, older[j - 1] + lastCost[j]);
                if (j > 1) path = Math.min(path, prev[j - 2] + cost[j - 1]);
                row[j] = path + 2 * cost[j];
            }
            double[] swap = older;
            older = prev;
            prev = row;
            row = swap;
            swap = lastCost;
            lastCost = cost;
            cost = swap;
        }
        return prev[m] / (n + m);
    }

    private static double local(byte[] a, int i, byte[] b, int j) {
        int x = HEADER + (i - 1) * STRIDE, y = HEADER + (j - 1) * STRIDE;
        int sum = 0;
        for (int k = 0; k < BANDS; k++) {
            int diff = a[x + k] - b[y + k];
            sum += diff * diff;
        }
        int level = a[x + BANDS] - b[y + BANDS];
        return (sum / (double) BANDS + 0.05 * level * level) / 16;
    }
}
