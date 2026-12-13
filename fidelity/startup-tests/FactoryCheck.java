package dev.k770.nativeui;

import java.io.*;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;

public final class FactoryCheck {
    private static void mustReject(byte[] data, byte[] hash) throws IOException {
        try {
            new FactoryArtwork(new ByteArrayInputStream(data), hash);
            throw new AssertionError("Invalid cache accepted");
        } catch (IOException expected) { }
    }

    public static void main(String[] args) throws Exception {
        byte[] source = Files.readAllBytes(Paths.get(args[0]));
        byte[] hash = MessageDigest.getInstance("SHA-256").digest(source);
        OriginalTheme theme = OriginalTheme.read(new ByteArrayInputStream(source));
        byte[] data = Files.readAllBytes(Paths.get(args[1]));
        FactoryArtwork factory = new FactoryArtwork(new ByteArrayInputStream(data), hash);
        int i = 0;
        for (String key : new String[]{"Background_image", "Desktop_image", "Desktop_higlight_image"}) {
            if (!Arrays.equals(OriginalPng.decode(theme.image(key)).copyArgb(), factory.still(i++)))
                throw new AssertionError(key);
        }
        OriginalGif gif = OriginalGif.decode(theme.image("Standby_image"));
        if (gif.frameCount() != FactoryArtwork.FRAMES) throw new AssertionError("frame count");
        int[] pixels = new int[240 * 320], expected = new int[pixels.length];
        for (int n = 0; n < gif.frameCount(); n++) {
            int frame = (n * 17 + n / 3) % 51;
            factory.frame(frame, pixels);
            gif.copyArgb(frame, expected);
            if (!Arrays.equals(expected, pixels)) throw new AssertionError("frame " + frame);
        }
        for (long ms : new long[]{-1, 0, 49, 50, 51, 2499, 2500, 2549, 2550, 2551, Long.MAX_VALUE}) {
            if (gif.frameIndex(ms, 50) != Math.max(ms, 0) / 50 % FactoryArtwork.FRAMES)
                throw new AssertionError("delay " + ms);
        }
        mustReject(data, new byte[32]);
        mustReject(Arrays.copyOf(data, data.length - 1), hash);
        mustReject(Arrays.copyOf(data, data.length + 1), hash);
        for (int offset : new int[]{0, 4, 36, 100, data.length - 1}) {
            data[offset] ^= 0x40;
            mustReject(data, hash);
            data[offset] ^= 0x40;
        }
        System.out.println("PASS three stills, 51 random-access frames, loop boundaries and damaged caches");
    }
}
