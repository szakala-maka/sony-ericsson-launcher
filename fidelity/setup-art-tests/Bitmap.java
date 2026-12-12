package android.graphics;
import java.awt.image.BufferedImage;
public final class Bitmap extends BufferedImage {
    public enum Config { ARGB_8888 }
    public static final int DENSITY_NONE = 0;
    private Bitmap(int w, int h) { super(w, h, TYPE_INT_ARGB); }
    public static Bitmap createBitmap(int w, int h, Config config) { return new Bitmap(w, h); }
    public void setDensity(int density) { if (density != 0) throw new AssertionError(); }
    public void setPixels(int[] p, int start, int stride, int x, int y, int w, int h) {
        setRGB(x, y, w, h, p, start, stride);
    }
}
