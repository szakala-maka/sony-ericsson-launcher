package android.graphics;

public final class Bitmap {
    public final int width, height;
    public boolean recycled;
    public Bitmap(int width, int height) {
        this.width = width;
        this.height = height;
    }
    public int getWidth() { return width; }
    public int getHeight() { return height; }
    public void recycle() {
        if (recycled) throw new AssertionError("Double recycle");
        recycled = true;
    }
    public static Bitmap createScaledBitmap(Bitmap image, int width, int height, boolean filter) {
        if (image.recycled || width < 1 || height < 1 || !filter) throw new AssertionError("Bad scale");
        return new Bitmap(width, height);
    }
}
