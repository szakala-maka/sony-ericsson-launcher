package android.graphics;

/** Only the full-surface copies used by SonyUi.firmwareSized are needed. */
public final class Bitmap {
    public enum Config { ARGB_8888 }
    public final int id, w, h;
    public final int[] pixels;

    public Bitmap(int id, int w, int h, int[] pixels) {
        this.id = id;
        this.w = w;
        this.h = h;
        this.pixels = pixels;
    }

    public static Bitmap createBitmap(int w, int h, Config config) {
        return new Bitmap(-1, w, h, new int[w * h]);
    }
    public int getGenerationId() { return 1; }
    public int getWidth() { return w; }
    public int getHeight() { return h; }
    public void setDensity(int value) {}
    public void getPixels(int[] p, int off, int stride, int x, int y, int width, int height) {
        System.arraycopy(pixels, 0, p, off, w * h);
    }
    public void setPixels(int[] p, int off, int stride, int x, int y, int width, int height) {
        System.arraycopy(p, off, pixels, 0, w * h);
    }
}
