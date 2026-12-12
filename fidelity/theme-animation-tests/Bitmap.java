package android.graphics;

/** Host-only sink. Counts full replacements and detects a newly allocated upload buffer. */
public final class Bitmap {
    public enum Config { ARGB_8888 }
    private final int width, height;
    private int[] upload;
    private int writes;

    private Bitmap(int width, int height) {
        this.width = width;
        this.height = height;
    }
    public static Bitmap createBitmap(int width, int height, Config config) {
        return new Bitmap(width, height);
    }
    public int getWidth() { return width; }
    public int getHeight() { return height; }
    public int writes() { return writes; }
    public int pixel(int x, int y) { return upload[y * width + x]; }
    public void setPixels(int[] pixels, int offset, int stride, int x, int y, int w, int h) {
        if (offset != 0 || x != 0 || y != 0 || stride != width || w != width || h != height)
            throw new AssertionError("partial upload");
        if (upload != null && upload != pixels) throw new AssertionError("changed upload buffer");
        upload = pixels;
        writes++;
    }
}
