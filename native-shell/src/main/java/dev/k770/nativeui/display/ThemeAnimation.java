package dev.k770.nativeui.display;

import android.graphics.Bitmap;
import dev.k770.nativeui.OriginalGif;
import java.io.IOException;

/** One mutable skin bitmap. The skin budgets the bitmap separately from playback storage. */
final class ThemeAnimation {
    static final int PIXEL_BUDGET = 3 * 1024 * 1024;
    final Bitmap bitmap;
    final int pixelCost;
    private final OriginalGif gif;
    private final int[] source, output, frameEnds;
    private int index = -1;

    /** Null keeps the already validated Android still, including for single-frame GIFs. */
    static ThemeAnimation prepare(byte[] data, int width, int height, int remaining) {
        if (data.length < 13 || data[0] != 'G' || data[1] != 'I' || data[2] != 'F') return null;
        // Check the logical canvas before the decoder allocates it, even for sampled stills.
        int sw = (data[6] & 255) | (data[7] & 255) << 8;
        int sh = (data[8] & 255) | (data[9] & 255) << 8;
        long canvas = (long) sw * sh;
        long scratch = canvas + (sw == width && sh == height ? 0 : (long) width * height);
        if (canvas == 0 || scratch + 2 * canvas > remaining) return null;
        try {
            OriginalGif gif = OriginalGif.decode(data, remaining - (int) scratch);
            return gif.frameCount() > 1 ? new ThemeAnimation(gif, width, height) : null;
        } catch (IOException unsupported) {
            return null;
        }
    }

    private ThemeAnimation(OriginalGif gif, int width, int height) {
        this.gif = gif;
        source = new int[gif.width * gif.height];
        output = width == gif.width && height == gif.height ? source : new int[width * height];
        pixelCost = source.length * (gif.frameCount() + 1) + (output == source ? 0 : output.length);
        // Cache cumulative delays to avoid walking an iterator on every UI tick.
        // OriginalGif allows at most 256 delays of 655350 ms each.
        frameEnds = new int[gif.frameCount()];
        int duration = 0;
        for (int i = 0; i < frameEnds.length; i++) {
            int delay = gif.frame(i).delayMs;
            duration += delay == 0 ? 50 : delay;
            frameEnds[i] = duration;
        }
        bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        advance(0);
    }

    private int frameIndex(long elapsedMs) {
        int last = frameEnds.length - 1, duration = frameEnds[last];
        long time = Math.max(0L, elapsedMs);
        if (gif.loopCount < 0 && time >= duration
                || gif.loopCount > 0 && time / duration > gif.loopCount) return last;
        time %= duration;
        int i = 0;
        while (time >= frameEnds[i]) i++;
        return i;
    }

    void advance(long elapsedMs) {
        int next = frameIndex(elapsedMs);
        if (next == index) return;
        gif.copyArgb(next, source);
        int width = bitmap.getWidth(), height = bitmap.getHeight();
        if (source != output) {
            // Sample pixel centers with nearest-neighbor filtering, like the unfiltered still.
            for (int y = 0, dest = 0; y < height; y++) {
                int row = ((2 * y + 1) * gif.height / (2 * height)) * gif.width;
                for (int x = 0; x < width; x++) {
                    output[dest++] = source[row + (2 * x + 1) * gif.width / (2 * width)];
                }
            }
        }
        // Full replacement clears disposed pixels and changes the generation ID exactly once.
        bitmap.setPixels(output, 0, width, 0, 0, width, height);
        index = next;
    }
}
