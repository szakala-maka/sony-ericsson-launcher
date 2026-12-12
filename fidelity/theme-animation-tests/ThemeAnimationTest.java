package dev.k770.nativeui.display;

import android.graphics.Bitmap;
import dev.k770.nativeui.OriginalGif;

public final class ThemeAnimationTest {
    // Two pixels. Red moves right after restore-to-background clears the left pixel.
    private static final String HEADER = "47494638396102000100800000000000ff0000";
    private static final String LOOP = "21ff0b4e45545343415045322e300301";
    private static final String FIRST = "21f90409030000002c00000000020001000002020c0a00";
    private static final String SECOND = "21f90401000000002c0000000002000100000202440a00";

    private static byte[] bytes(String hex) {
        byte[] data = new byte[hex.length() / 2];
        for (int i = 0; i < data.length; i++)
            data[i] = (byte) Integer.parseInt(hex.substring(i * 2, i * 2 + 2), 16);
        return data;
    }
    private static void check(boolean ok, String label) {
        if (!ok) throw new AssertionError(label);
    }
    private static void playback(String loop, int w, int h) throws Exception {
        byte[] data = bytes(HEADER + loop + FIRST + SECOND + "3b");
        OriginalGif gif = OriginalGif.decode(data);
        int cost = 6 + (w == 2 && h == 1 ? 0 : w * h);
        ThemeAnimation a = ThemeAnimation.prepare(data, w, h, cost);
        check(a != null && a.pixelCost == cost, "exact budget");
        Bitmap bitmap = a.bitmap;
        int writes = 1, index = 0;
        for (long time : new long[]{-1, 0, 29, 30, 79, 80, 109, 110, 159, 160, 240, Long.MAX_VALUE, 0}) {
            int expected = gif.frameIndex(time, 50);
            if (index != expected) writes++;
            index = expected;
            a.advance(time);
            check(a.bitmap == bitmap && bitmap.writes() == writes, "identity or write count at " + time);
            for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
                int color = (x < w / 2) == (expected == 0) ? 0xffff0000 : 0;
                check(bitmap.pixel(x, y) == color, "color or transparency at " + time);
            }
        }
        check(ThemeAnimation.prepare(data, w, h, cost - 1) == null, "one pixel short");
    }
    public static void main(String[] args) throws Exception {
        playback("", 2, 1);
        playback(LOOP + "000000", 240, 30);
        playback(LOOP + "010000", 3, 5);
        playback(LOOP + "000000", 1, 1);
        check(ThemeAnimation.prepare(bytes(HEADER + FIRST + "3b"), 2, 1, 100) == null, "single frame");
        check(ThemeAnimation.prepare(bytes(HEADER + FIRST + SECOND + FIRST + "3b"), 2, 1, 6) == null,
                "third frame exceeds decoder budget");
        check(ThemeAnimation.prepare(bytes(HEADER + FIRST + SECOND), 2, 1, 100) == null, "truncated");
        check(ThemeAnimation.prepare(bytes("474946383961ffffffff800000"), 2, 1, 100) == null, "huge canvas");
        check(ThemeAnimation.prepare(new byte[64], 2, 1, 100) == null, "other format");
        System.out.println("PASS theme GIF timing, transparency, scaling, uploads, budget and fallback");
    }
}
