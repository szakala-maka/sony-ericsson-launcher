package dev.k770.nativeui;

import java.io.IOException;
import java.util.Arrays;

/**
 * Original ICON_16BIT_V2 type-0 / A1_P coverage, without placement or color guesses.
 * MAIN 0x44b6af9c reads this header; 0x44b6b224 copies ceil(width*height/8)
 * bytes to format 0x1015 (descriptor "A1_P" at 0x457cc5e8). Its original
 * getter 0x44b0f998 reads bit (y*width+x)%8, least significant bit first,
 * and returns either 0xff000000 or zero. That is binary alpha/coverage;
 * these records contain no RGB. This class does not assign glyph colors.
 *
 * Metric names identify offsets in the original decoded structure, NOT a
 * baseline, bearing, advance, or destination coordinate. Those meanings and
 * the caller's composition/placement remain unproved. Only exact marker 0
 * and the bank's mode 0 (six bytes after marker) are supported here.
 */
public final class OriginalMono {
    public final int width, height;
    /** Signed bytes at record +3,+4,+5,+6; decoded structure +6,+8,+10,+12. */
    public final int metric06, metric08, metric0A, metric0C;
    private final byte[] original;

    private OriginalMono(byte[] bytes) {
        original = bytes.clone();
        width = original[1] & 255;
        height = original[2] & 255;
        metric06 = original[3];
        metric08 = original[4];
        metric0A = original[5];
        metric0C = original[6];
    }

    public static OriginalMono decode(byte[] bytes) throws IOException {
        // One-byte unsigned extents bound storage to 7 + ceil(255*255/8).
        if (bytes == null || bytes.length < 7 || bytes.length > 8136
                || bytes[0] != 0) {
            throw new IOException("Unsupported original monochrome header");
        }
        int width = bytes[1] & 255, height = bytes[2] & 255;
        if (width == 0 || height == 0
                || bytes.length != 7 + (width * height + 7) / 8) {
            throw new IOException("Original monochrome extent mismatch");
        }
        return new OriginalMono(bytes);
    }

    /** Exact source bytes, including unused high bits of the final byte. */
    public byte[] copyOriginalRecord() { return original.clone(); }
    public byte[] copyHeader() { return Arrays.copyOf(original, 7); }
    public byte[] copyPackedBits() { return Arrays.copyOfRange(original, 7, original.length); }

    /** 0 or 255 coverage; row starts may be inside a byte. No RGB is implied. */
    public int coverageAt(int x, int y) {
        if (x < 0 || y < 0 || x >= width || y >= height) {
            throw new IndexOutOfBoundsException("Original monochrome coordinate outside extent");
        }
        int bit = y * width + x;
        return ((original[7 + bit / 8] >>> (bit % 8)) & 1) * 255;
    }

    /** One unsigned coverage byte per pixel in y-major order, with no row padding. */
    public byte[] copyCoverage() {
        byte[] coverage = new byte[width * height];
        for (int bit = 0; bit < coverage.length; bit++) {
            coverage[bit] = (byte) (((original[7 + bit / 8] >>> (bit % 8)) & 1) * 255);
        }
        return coverage;
    }
}
