package dev.k770.nativeui.media;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.zip.CRC32;

public final class SongPrintTest {
    private static final int RATE = 8000, QUERY = 6 * RATE;

    private static void check(boolean ok, String label) {
        if (!ok) throw new AssertionError(label);
    }

    private static void reject(short[] pcm, String label) {
        try {
            SongPrint.encode(pcm);
            throw new AssertionError(label);
        } catch (IllegalArgumentException expected) {
            // Expected for unusable PCM.
        }
    }

    private static short[] tone(double hz, double second) {
        short[] pcm = new short[QUERY];
        for (int i = 0; i < pcm.length; i++) {
            double phase = i * 2 * Math.PI / RATE;
            pcm[i] = (short) (10000 * Math.sin(hz * phase) + 8500 * Math.sin(second * phase));
        }
        return pcm;
    }

    // Same instruments, key and tempo across the library. Change the notes and chord order.
    private static short[] music(int seed, int seconds) {
        short[] pcm = new short[seconds * RATE];
        Random rng = new Random(seed);
        int[] scale = {0, 2, 4, 5, 7, 9, 11, 12, 14, 16, 19, 21};
        int beat = 2117;
        for (int start = 0; start < pcm.length; start += beat) {
            double root = 110 * Math.pow(2, scale[rng.nextInt(7)] / 12.0);
            double lead = 330 * Math.pow(2, scale[rng.nextInt(scale.length)] / 12.0);
            for (int j = 0; j < beat && start + j < pcm.length; j++) {
                double phase = j * 2 * Math.PI / RATE;
                double chord = Math.sin(root * phase) + 0.62 * Math.sin(root * 2.5 * phase)
                        + 0.55 * Math.sin(root * 3 * phase);
                double melody = Math.sin(lead * phase) + 0.38 * Math.sin(2 * lead * phase)
                        + 0.19 * Math.sin(3 * lead * phase);
                double envelope = Math.min(1, j / 60.0) * Math.exp(-1.6 * j / beat);
                pcm[start + j] = (short) (envelope * (4000 * chord + 8000 * melody)
                        + rng.nextGaussian() * 1100 * Math.exp(-j / 75.0));
            }
        }
        return pcm;
    }

    private static short[] excerpt(short[] source, int start, int count) {
        check(start >= 0 && start + count <= source.length, "excerpt bounds");
        return Arrays.copyOfRange(source, start, start + count);
    }

    // Gain, a short low-pass filter, DC offset, white noise and a faint reflection.
    private static short[] recorded(short[] source, int start) {
        short[] pcm = excerpt(source, start, QUERY);
        Random rng = new Random(start);
        double squares = 0;
        for (short s : pcm) squares += s * (double) s;
        double noise = Math.sqrt(squares / QUERY) * 0.20;
        for (int i = pcm.length - 1; i >= 0; i--) {
            double x = 0.72 * pcm[i] + 0.28 * pcm[Math.max(0, i - 1)]
                    + (i >= 133 ? 0.12 * pcm[i - 133] : 0);
            pcm[i] = (short) (170 + 0.27 * (x + noise * rng.nextGaussian()));
        }
        return pcm;
    }

    private static void verify(short[] song, List<byte[]> library, int index, String label) {
        int[] starts = {0, 1, 127, 128, 129, 4037, 17291, 37248, song.length - QUERY};
        List<byte[]> without = new ArrayList<>(library);
        without.remove(index);
        for (int offset : starts) {
            byte[] clean = SongPrint.encode(excerpt(song, offset, QUERY));
            byte[] noisy = SongPrint.encode(recorded(song, offset));
            check(SongPrint.match(clean, library) == index, label + " clean " + offset);
            check(SongPrint.match(noisy, library) == index, label + " noisy " + offset);
            check(SongPrint.match(noisy, without) == -1, label + " absent " + offset);
            byte[] partial = SongPrint.encode(excerpt(song, offset + 11903, RATE * 3));
            check(SongPrint.match(noisy, Collections.singletonList(partial)) == 0,
                    label + " three-second reference " + offset);
            check(SongPrint.match(partial, without) == -1, label + " absent short query " + offset);
        }
        System.out.println("PASS " + label + " at " + starts.length + " offsets (clean, noisy, absent, short)");
    }

    private static void bounds(short[] song, byte[] ref) {
        reject(null, "null PCM");
        reject(new short[QUERY], "silence");
        short[] dc = new short[QUERY];
        Arrays.fill(dc, Short.MAX_VALUE);
        reject(dc, "DC");
        reject(Arrays.copyOf(song, 3 * RATE - 1), "short");
        reject(new short[180 * RATE + 1], "long");
        reject(tone(440, 0), "sine");
        reject(tone(445.3125, 0), "half-bin sine");
        reject(tone(600, 900), "steady pair");
        reject(tone(445.3125, 875), "steady pair with similar peak power");
        short[] sparse = new short[QUERY];
        System.arraycopy(song, 0, sparse, 9000, RATE);
        reject(sparse, "single second surrounded by silence");
        short[] noise = new short[QUERY];
        Random rng = new Random(7);
        for (int i = 0; i < noise.length; i++) noise[i] = (short) rng.nextInt();
        reject(noise, "stationary noise");
        noise = new short[180 * RATE];
        for (int i = 0; i < noise.length; i++) noise[i] = (short) rng.nextInt();
        reject(noise, "stationary noise at maximum length");
        byte[] query = SongPrint.encode(excerpt(song, 321, QUERY));
        byte[] damaged = ref.clone();
        damaged[99] ^= 1;
        byte[] badBin = ref.clone();
        badBin[7] = 1;
        CRC32 crc = new CRC32();
        crc.update(badBin, 0, badBin.length - 4);
        ByteBuffer.wrap(badBin).putInt(badBin.length - 4, (int) crc.getValue());
        for (byte[] bad : new byte[][] {null, new byte[0], new byte[49153], damaged, badBin,
                Arrays.copyOf(ref, ref.length - 1), Arrays.copyOf(ref, ref.length + 1)}) {
            check(!SongPrint.valid(bad), "invalid print");
            check(SongPrint.match(bad, Collections.singletonList(ref)) == -1, "invalid query");
            check(SongPrint.match(query, Arrays.asList(ref, bad)) == -1, "invalid candidate");
        }
        check(SongPrint.match(query, null) == -1, "null library");
        check(SongPrint.match(query, Collections.<byte[]>emptyList()) == -1, "empty library");
        check(SongPrint.match(ref, Collections.singletonList(ref)) == -1, "oversize query");
        byte[] over = SongPrint.encode(excerpt(song, 321, QUERY + 1));
        check(SongPrint.match(over, Collections.singletonList(ref)) == -1, "one sample over");
        check(SongPrint.match(query, Arrays.asList(ref, ref.clone())) == -1, "duplicate");
        short[] close = song.clone();
        Arrays.fill(close, 0, 1700, (short) 0);
        check(SongPrint.match(query, Arrays.asList(ref, SongPrint.encode(close))) == -1, "near tie");
        short[] weak = music(913, 6);
        System.arraycopy(song, 0, weak, 0, RATE);
        check(SongPrint.match(SongPrint.encode(weak), Collections.singletonList(ref)) == -1,
                "one shared second");
        short[] reversed = excerpt(song, 321, QUERY);
        for (int i = 0; i < QUERY; i++) reversed[i] = song[321 + QUERY - 1 - i];
        check(SongPrint.match(SongPrint.encode(reversed), Collections.singletonList(ref)) == -1,
                "same spectrum played backwards");
        Thread.currentThread().interrupt();
        try {
            reject(song, "interrupted encode");
            check(SongPrint.match(query, Collections.singletonList(ref)) == -1, "interrupted match");
            check(Thread.currentThread().isInterrupted(), "interrupt preserved");
        } finally {
            Thread.interrupted();
        }
        System.out.println("PASS input bounds, corruption, ambiguity and interrupt");
    }

    private static void limits(short[] song) {
        byte[] shortRef = SongPrint.encode(excerpt(song, 14315, RATE * 3));
        byte[] query = SongPrint.encode(recorded(song, 483));
        check(SongPrint.match(query, Collections.singletonList(shortRef)) == 0, "short reference");
        byte[] shortQuery = SongPrint.encode(excerpt(song, 14331, RATE * 3));
        check(SongPrint.match(shortQuery, Collections.singletonList(shortRef)) == 0, "short query");
        short[] longSong = music(121, 180);
        byte[] last = SongPrint.encode(recorded(longSong, longSong.length - QUERY));
        long start = System.nanoTime();
        byte[] max = SongPrint.encode(longSong);
        long encoded = System.nanoTime();
        check(max.length <= 48 * 1024 && SongPrint.valid(max), "print size");
        byte[] other = SongPrint.encode(music(122, 180));
        List<byte[]> tracks = new ArrayList<>(Collections.nCopies(127, other));
        tracks.add(max);
        long before = System.nanoTime();
        check(SongPrint.match(last, tracks) == 127, "last of 128");
        long after = System.nanoTime();
        tracks.add(other);
        check(SongPrint.match(last, tracks) == -1, "more than 128");
        System.out.println("PASS 3-180 s, " + max.length + " bytes max, host encode "
                + (encoded - start) / 1000000 + " ms, 128 x 180 s search "
                + (after - before) / 1000000 + " ms");
    }

    public static void main(String[] args) throws IOException {
        List<byte[]> tracks = new ArrayList<>();
        for (int i = 0; i < 12; i++) tracks.add(SongPrint.encode(music(i, 18)));
        short[] song = music(4, 18);
        check(Arrays.equals(SongPrint.encode(song), tracks.get(4)), "deterministic encoding");
        bounds(song, tracks.get(4));
        for (int i : new int[] {0, 4, 11}) verify(music(i, 18), tracks, i, "synthetic " + i);
        for (int i = 20; i < 50; i++)
            check(SongPrint.match(SongPrint.encode(music(i, 6)), tracks) == -1, "unseen " + i);
        System.out.println("PASS 30 unseen polyphonic queries");
        ByteArrayOutputStream audio = new ByteArrayOutputStream();
        byte[] chunk = new byte[8192];
        int n;
        while ((n = System.in.read(chunk)) != -1) audio.write(chunk, 0, n);
        if (audio.size() > 0) {
            short[] alarm = new short[audio.size() / 2];
            ByteBuffer.wrap(audio.toByteArray()).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(alarm);
            tracks.add(SongPrint.encode(alarm));
            verify(alarm, tracks, tracks.size() - 1, "Wonderful alarm");
        } else System.out.println("SKIP Wonderful alarm");
        limits(song);
    }
}
