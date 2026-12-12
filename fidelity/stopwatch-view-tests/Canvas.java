package android.graphics;

import dev.k770.nativeui.OriginalIcon;
import java.util.ArrayList;
import java.util.List;

/** Only the monochrome strokes and opaque bank pixels are rasterized. */
public final class Canvas {
    public final int[][] pixels = new int[320][240];
    public final List<String> tabs = new ArrayList<>();
    public String upper, lower, keys, title;
    public boolean background;

    public void drawRect(float left, float top, float right, float bottom, Paint paint) {
        for (int y = (int)top; y < bottom; y++)
            for (int x = (int)left; x < right; x++) pixels[y][x] = paint.color;
    }

    public void drawBitmap(OriginalIcon icon, float left, float top, Paint paint) {
        int[] raw = icon.copyArgb();
        for (int i = 0; i < raw.length; i++) {
            int p = raw[i];
            if (p >>> 24 != 255) continue;
            // Original bank channels are reversed by NativeArtwork in LCD mode.
            int r = (p >> 3 & 31) * 255 / 31;
            int g = (p >> 10 & 63) * 255 / 63;
            int b = (p >> 19 & 31) * 255 / 31;
            pixels[(int)top + i / icon.width][(int)left + i % icon.width] =
                    0xff000000 | r << 16 | g << 8 | b;
        }
    }
}
