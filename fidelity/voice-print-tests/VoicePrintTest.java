package dev.k770.nativeui.phone;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.zip.CRC32;

public final class VoicePrintTest {
    private static final int[][] VOWELS = {
        {760, 1190, 2560}, {300, 2250, 3050}, {320, 870, 2240},
        {540, 1840, 2520}, {490, 1010, 2550}
    };
    private static final int[][] WORDS = {
        {0, 1, 2}, {2, 1, 0}, {1, 0, 3}, {4, 2, 1}, {3, 0, 2}, {1, 3, 4}
    };

    // Harmonics of a changing fundamental, with moving formants, breath noise
    // and a dip between syllables. Vary duration, local tempo and pitch separately.
    private static short[] word(int[] vowels, int length, double pitch, double warp,
                                double gain, double noise, int padding, int seed) {
        Random random = new Random(seed);
        short[] pcm = new short[length + 2 * padding];
        double phase = random.nextDouble() * 2 * Math.PI;
        for (int i = 0; i < pcm.length; i++) {
            double sample = noise * random.nextGaussian();
            if (i >= padding && i < padding + length) {
                double t = (i - padding) / (double) length;
                double u = t + warp * Math.sin(Math.PI * t);
                double position = Math.max(0, Math.min(vowels.length - 1, u * vowels.length - 0.5));
                int left = (int) position, right = Math.min(vowels.length - 1, left + 1);
                double fraction = position - left;
                double f0 = pitch * (1 + 0.06 * Math.sin(2 * Math.PI * u));
                phase += 2 * Math.PI * f0 / 16000;
                double sound = 0;
                for (int h = 1; h * f0 < 3900; h++) {
                    double amplitude = 0.25 / h;
                    for (int k = 0; k < 3; k++) {
                        double center = VOWELS[vowels[left]][k] * (1 - fraction)
                                + VOWELS[vowels[right]][k] * fraction;
                        double z = (h * f0 - center) / (85 + 30 * k);
                        amplitude += Math.exp(-0.5 * z * z) / (k + 1);
                    }
                    sound += amplitude * Math.sin(h * phase);
                }
                double envelope = Math.min(1, Math.min(t, 1 - t) * 16)
                        * (0.75 + 0.25 * Math.sin(5 * Math.PI * u));
                sample += gain * envelope * (sound + 0.015 * random.nextGaussian());
            }
            pcm[i] = (short) Math.max(-32768, Math.min(32767, Math.round(sample)));
        }
        return pcm;
    }

    // Also used by CommandDeviceTest. This generator never plays or records sound.
    static short[] synthetic(int index, boolean repeat) {
        return repeat ? word(WORDS[index], 13600, 128, 0.05, 2650, 10, 1957, 37 + index)
                : word(WORDS[index], 11200, 127, 0, 4300, 8, 320, 5);
    }

    private static void reject(short[] pcm) {
        try {
            VoicePrint.encode(pcm);
            throw new AssertionError("Accepted unusable recording");
        } catch (IllegalArgumentException expected) {
            // Expected.
        }
    }

    private static void badAudio() {
        reject(null);
        reject(new short[0]);
        reject(new short[64001]);
        reject(new short[16000]);
        short[] pcm = new short[16000];
        Arrays.fill(pcm, (short) 16000);
        reject(pcm);
        pcm[8000] = -32000;
        reject(pcm);
        for (int i = 0; i < pcm.length; i++) pcm[i] = (short) (12000 * Math.sin(0.17 * i));
        reject(pcm);
        Random random = new Random(136);
        for (int i = 0; i < pcm.length; i++) pcm[i] = (short) (4000 * random.nextGaussian());
        reject(pcm);
        for (int i = 0; i < pcm.length; i++) pcm[i] = i % 2 == 0 ? Short.MAX_VALUE : Short.MIN_VALUE;
        reject(pcm);
        reject(word(WORDS[0], 8000, 125, 0, 50, 0, 0, 0));
        reject(word(WORDS[0], 1800, 125, 0, 5000, 0, 2400, 0));
        short[] sparse = new short[64000];
        short[] burst = word(WORDS[0], 3200, 125, 0, 4000, 0, 0, 0);
        System.arraycopy(burst, 0, sparse, 0, burst.length);
        System.arraycopy(burst, 0, sparse, sparse.length - burst.length, burst.length);
        reject(sparse);
    }

    private static void invalid(byte[] data, byte[] good) {
        assert !VoicePrint.valid(data);
        assert !VoicePrint.same(data, good);
        assert !VoicePrint.same(good, data);
        assert VoicePrint.match(data, Collections.singletonList(good)) == -1;
        assert VoicePrint.match(good, Arrays.asList(good, data)) == -1;
    }

    private static void malformed(byte[] good) {
        invalid(null, good);
        invalid(new byte[0], good);
        invalid(new byte[8193], good);
        invalid(Arrays.copyOf(good, good.length - 1), good);
        invalid(Arrays.copyOf(good, good.length + 1), good);
        invalid(new byte[good.length], good);
        for (int i : new int[]{0, 1, 2, good.length / 2, good.length - 1}) {
            byte[] copy = good.clone();
            copy[i] ^= 1;
            invalid(copy, good);
        }
        for (int i : new int[]{3, 21, -1}) {
            byte[] copy = good.clone();
            if (i < 0) Arrays.fill(copy, 3, copy.length, (byte) 0);
            else copy[i] = 127;
            CRC32 crc = new CRC32();
            crc.update(copy, 0, copy.length - 4);
            for (int j = 0; j < 4; j++)
                copy[copy.length - 4 + j] = (byte) (crc.getValue() >>> (8 * j));
            invalid(copy, good);
        }
        assert VoicePrint.match(good, null) == -1;
        assert VoicePrint.match(good, Collections.<byte[]>emptyList()) == -1;
        assert VoicePrint.match(good, Collections.nCopies(33, good)) == -1;
    }

    private static void stationaryNoise() {
        Random random = new Random(772);
        for (double decay : new double[]{0.2, 0.6, 0.9, 0.97, 0.99}) {
            for (int seed = 0; seed < 10; seed++) {
                short[] pcm = new short[14000];
                double value = 0;
                for (int i = 0; i < pcm.length; i++) {
                    value = decay * value + 500 * random.nextGaussian();
                    pcm[i] = (short) value;
                }
                reject(pcm);
            }
        }
    }

    public static void main(String[] args) {
        badAudio();
        stationaryNoise();
        List<byte[]> samples = new ArrayList<>();
        for (int[] vowels : WORDS) {
            short[] pcm = word(vowels, 11200, 127, 0, 4300, 8, 320, 5);
            short[] original = pcm.clone();
            byte[] data = VoicePrint.encode(pcm);
            assert Arrays.equals(pcm, original);
            assert VoicePrint.valid(data) && data.length <= 8192;
            assert VoicePrint.same(data, data.clone());
            assert Arrays.equals(data, VoicePrint.encode(pcm));
            samples.add(data);
        }
        malformed(samples.get(0));
        byte[] high = VoicePrint.encode(word(WORDS[0], 8900, 211, 0, 5900, 20, 2000, 2));
        short[] raised = word(WORDS[0], 9700, 224, 0.02, 3150, 55, 350, 8);
        for (int i = 0; i < raised.length; i++) raised[i] += 800;
        byte[] repeat = VoicePrint.encode(raised);
        assert VoicePrint.same(high, repeat);
        assert VoicePrint.match(repeat, Collections.singletonList(high)) == 0;
        byte[] changed = VoicePrint.encode(word(new int[]{0, 4, 2}, 12000, 127, 0, 4300, 8, 320, 5));
        assert !VoicePrint.same(changed, samples.get(0));
        assert VoicePrint.match(changed, Collections.singletonList(samples.get(0))) == -1;
        for (int variant = 0; variant < 4; variant++) {
            for (int i = 0; i < WORDS.length; i++) {
                byte[] query = VoicePrint.encode(word(WORDS[i], variant % 2 == 0 ? 13600 : 9700,
                        new double[]{128, 119, 137, 130}[variant], variant % 2 == 0 ? 0.05 : -0.035,
                        2650, new int[]{10, 50, 85, 180}[variant], 1957, 37 + i + variant));
                byte[] sample = samples.get(i);
                assert VoicePrint.same(query, sample) && VoicePrint.same(sample, query);
                assert VoicePrint.match(query, samples) == i;
                assert VoicePrint.match(query, Arrays.asList(sample, sample.clone())) == -1;
                assert VoicePrint.match(query, Arrays.asList(sample, query)) == -1;
                List<byte[]> others = new ArrayList<>(samples);
                others.remove(i);
                for (byte[] other : others) assert !VoicePrint.same(query, other);
                assert VoicePrint.match(query, others) == -1;
            }
        }
        byte[] full = VoicePrint.encode(word(WORDS[0], 64000, 127, 0, 4300, 8, 0, 22));
        assert full.length <= 8192 && VoicePrint.valid(full) && VoicePrint.same(full, full);
        assert !VoicePrint.same(full, samples.get(0));
        byte[] other = VoicePrint.encode(word(WORDS[1], 64000, 127, 0, 4300, 8, 0, 23));
        List<byte[]> limit = new ArrayList<>(Collections.nCopies(31, other));
        limit.add(full);
        assert VoicePrint.match(full, limit) == 31;
        limit.add(other);
        assert VoicePrint.match(full, limit) == -1;
        System.out.println("PASS VoicePrint");
    }
}
