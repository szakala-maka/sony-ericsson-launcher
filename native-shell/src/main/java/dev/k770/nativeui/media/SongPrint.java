package dev.k770.nativeui.media;

import java.util.Arrays;
import java.util.List;
import java.util.zip.CRC32;

/** Local identification of excerpts at the same pitch and playback speed. */
final class SongPrint {
    private static final int RATE = 8000, FFT_BITS = 9, WINDOW = 1 << FFT_BITS, HOP = WINDOW / 2;
    private static final int MIN = 3 * RATE, MAX = 180 * RATE, QUERY = 6 * RATE;
    private static final int PEAKS = 8, FIRST = 5, LAST = 224;
    // SP, version, original sample count, eight one-byte FFT bins per frame, CRC32.
    private static final int HEADER = 7, CRC = 4;
    private static final int OVERLAP = frames(MIN) - 1;
    private static final double THRESHOLD = 0.43, MARGIN = 0.08;
    private static final double[] TAPER = new double[WINDOW];
    private static final double[] COS = new double[WINDOW / 2], SIN = new double[WINDOW / 2];

    static {
        for (int i = 0; i < WINDOW; i++)
            TAPER[i] = 0.5 - 0.5 * Math.cos(2 * Math.PI * i / (WINDOW - 1));
        for (int i = 0; i < WINDOW / 2; i++) {
            COS[i] = Math.cos(2 * Math.PI * i / WINDOW);
            SIN[i] = -Math.sin(2 * Math.PI * i / WINDOW);
        }
    }

    private SongPrint() {}

    private static int frames(int samples) {
        return 1 + (samples - WINDOW) / HOP;
    }

    private static int size(int samples) {
        return HEADER + frames(samples) * PEAKS + CRC;
    }

    static byte[] encode(short[] pcm) {
        if (pcm == null || pcm.length < MIN || pcm.length > MAX)
            throw new IllegalArgumentException("Expected 3 to 180 seconds of 8 kHz mono PCM");
        byte[] out = new byte[size(pcm.length)];
        out[0] = 'S';
        out[1] = 'P';
        out[2] = 1;
        putInt(out, 3, pcm.length);
        double[] re = new double[WINDOW], im = new double[WINDOW];
        for (int i = 0; i < frames(pcm.length); i++) {
            if (Thread.currentThread().isInterrupted())
                throw new IllegalArgumentException("Song analysis interrupted");
            spectrum(pcm, i * HOP, re, im);
            peaks(re, out, HEADER + i * PEAKS);
        }
        if (!usable(out)) throw new IllegalArgumentException("Insufficient changing musical content");
        putInt(out, out.length - CRC, checksum(out));
        return out;
    }

    // Hann window and radix-2 FFT. Reuse the real buffer for positive-frequency power.
    private static void spectrum(short[] pcm, int start, double[] re, double[] im) {
        Arrays.fill(im, 0);
        for (int i = 0; i < WINDOW; i++)
            re[Integer.reverse(i) >>> (32 - FFT_BITS)] = pcm[start + i] * TAPER[i];
        for (int half = 1; half < WINDOW; half *= 2) {
            int step = WINDOW / (2 * half);
            for (int base = 0; base < WINDOW; base += 2 * half) {
                for (int j = 0; j < half; j++) {
                    int a = base + j, b = a + half, k = j * step;
                    double x = re[b] * COS[k] - im[b] * SIN[k];
                    double y = re[b] * SIN[k] + im[b] * COS[k];
                    re[b] = re[a] - x;
                    im[b] = im[a] - y;
                    re[a] += x;
                    im[a] += y;
                }
            }
        }
        for (int i = FIRST - 1; i <= LAST + 1; i++)
            re[i] = re[i] * re[i] + im[i] * im[i];
    }

    private static void peaks(double[] power, byte[] out, int start) {
        double total = 0, strongest = 0;
        for (int i = FIRST; i <= LAST; i++) {
            total += power[i];
            strongest = Math.max(strongest, power[i]);
        }
        // Skip silence and diffuse noise. Relative thresholds survive changes in gain.
        if (strongest < 1e6 || strongest < 0.045 * total) return;
        for (int i = FIRST; i <= LAST; i++) {
            double p = power[i];
            if (p < 0.003 * total || p <= power[i - 1] || p < power[i + 1]) continue;
            int pos = start;
            while (pos < start + PEAKS && out[pos] != 0 && power[out[pos] & 255] >= p) pos++;
            if (pos == start + PEAKS) continue;
            for (int j = start + PEAKS - 1; j > pos; j--) out[j] = out[j - 1];
            out[pos] = (byte) i;
        }
    }

    static boolean valid(byte[] print) {
        if (print == null || print.length < size(MIN) || print.length > size(MAX)
                || print[0] != 'S' || print[1] != 'P' || print[2] != 1) return false;
        int n = getInt(print, 3);
        return n >= MIN && n <= MAX && print.length == size(n)
                && checksum(print) == getInt(print, print.length - CRC) && usable(print);
    }

    private static boolean usable(byte[] print) {
        int[] dominant = new int[256], present = new int[256], seen = new int[256];
        int active = 0, consecutive = 0;
        for (int i = HEADER; i < print.length - CRC; i += PEAKS) {
            boolean padding = false;
            for (int j = i; j < i + PEAKS; j++) {
                int bin = print[j] & 255;
                if (bin == 0) padding = true;
                else {
                    if (padding || bin < FIRST || bin > LAST || seen[bin] == i) return false;
                    // Adjacent bins cannot both be local maxima. Count a peak
                    // within one bin as present even when its exact bin jitters.
                    for (int k = bin - 1; k <= bin + 1; k++) {
                        if (seen[k] != i) present[k]++;
                        seen[k] = i;
                    }
                }
            }
            if (print[i] != 0) {
                dominant[print[i] & 255]++;
                active++;
                if (i > HEADER && print[i - PEAKS] != 0) consecutive++;
            }
        }
        // Isolated noise peaks and chords whose components just swap rank
        // provide too little timing information for identification.
        if (active < 48 || consecutive < 32) return false;
        int changing = 0;
        for (int i = FIRST; i <= LAST; i++)
            if (present[i] <= active - 12) changing += dominant[i];
        return changing >= 12;
    }

    static int match(byte[] query, List<byte[]> tracks) {
        if (!valid(query) || getInt(query, 3) > QUERY || tracks == null
                || tracks.isEmpty() || tracks.size() > 128) return -1;
        Search search = new Search(query, frames(MAX));
        double best = 0, second = 0;
        int winner = -1;
        for (int i = 0; i < tracks.size(); i++) {
            byte[] track = tracks.get(i);
            if (Thread.currentThread().isInterrupted() || !valid(track)) return -1;
            // Index the shorter clip so unmatched audio outside a short reference
            // cannot dilute the score. Reuse the query index for longer tracks.
            double score = track.length < query.length
                    ? new Search(track, search.length).score(query) : search.score(track);
            if (score > best) {
                second = best;
                best = score;
                winner = i;
            } else second = Math.max(second, score);
        }
        return !Thread.currentThread().isInterrupted() && best >= THRESHOLD && best - second >= MARGIN
                ? winner : -1;
    }

    /** Inverted index of query peak times. One shared bin votes for one possible offset. */
    private static final class Search {
        final int length;
        final int[][] times;
        final int[] votes, counts = new int[256];
        final int variance;
        int dot, energy;

        Search(byte[] query, int capacity) {
            length = frames(getInt(query, 3));
            votes = new int[capacity + length];
            times = new int[256][];
            for (int i = HEADER; i < query.length - CRC; i++) counts[query[i] & 255]++;
            int sum = 0;
            for (int bin = FIRST; bin <= LAST; bin++) {
                times[bin] = new int[counts[bin]];
                sum += counts[bin] * (length - counts[bin]);
            }
            variance = sum;
            for (int i = HEADER; i < query.length - CRC; i++) {
                int bin = query[i] & 255;
                if (bin != 0) times[bin][--counts[bin]] = (i - HEADER) / PEAKS;
            }
        }

        double score(byte[] track) {
            int n = frames(getInt(track, 3));
            Arrays.fill(votes, 0, n + length, 0);
            for (int frame = 0; frame < n; frame++) {
                if ((frame & 63) == 0 && Thread.currentThread().isInterrupted()) return 0;
                int base = HEADER + frame * PEAKS;
                for (int j = base; j < base + PEAKS && track[j] != 0; j++)
                    for (int time : times[track[j] & 255]) votes[length + frame - time]++;
            }

            // Center each bin over time, then take the cosine of the two centered
            // peak maps. A sustained shared frequency contributes no evidence.
            // Zero-pad the edges so a small amount of lead-in or trailing audio
            // doesn't prevent a match. Require about three seconds of overlap.
            Arrays.fill(counts, 0);
            dot = energy = 0;
            double best = 0;
            for (int end = 0; end < n + length - OVERLAP; end++) {
                if ((end & 255) == 0 && Thread.currentThread().isInterrupted()) return 0;
                if (end < n) update(track, end, 1);
                if (end >= length) update(track, end - length, -1);
                if (end + 1 < OVERLAP || energy <= 0 || variance <= 0) continue;
                int centered = votes[end + 1] * length - dot;
                if (centered > 0)
                    best = Math.max(best, centered / Math.sqrt((double) variance * energy));
            }
            return best;
        }

        // Maintain sum(queryCount * trackCount) and sum(trackCount * (length - trackCount)).
        private void update(byte[] track, int frame, int delta) {
            int base = HEADER + frame * PEAKS;
            for (int j = base; j < base + PEAKS && track[j] != 0; j++) {
                int bin = track[j] & 255;
                dot += delta * times[bin].length;
                energy += delta * (length - 2 * counts[bin]) - 1;
                counts[bin] += delta;
            }
        }
    }

    private static int checksum(byte[] data) {
        CRC32 crc = new CRC32();
        crc.update(data, 0, data.length - CRC);
        return (int) crc.getValue();
    }

    private static int getInt(byte[] data, int offset) {
        int value = 0;
        for (int i = 0; i < 4; i++) value = (value << 8) | (data[offset + i] & 255);
        return value;
    }

    private static void putInt(byte[] data, int offset, int value) {
        for (int i = 3; i >= 0; i--) {
            data[offset + i] = (byte) value;
            value >>>= 8;
        }
    }
}
