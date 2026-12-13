package android.graphics;

public final class Bitmap {
    public final int id;
    private final int width, height;
    public Bitmap(int id,int width,int height) { this.id=id; this.width=width; this.height=height; }
    public int getWidth() { return width; }
    public int getHeight() { return height; }
}
