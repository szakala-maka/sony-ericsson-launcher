package android.graphics;

public final class Bitmap {
    final String name;
    private final int width;
    public Bitmap(String name, int width) { this.name = name; this.width = width; }
    public int getWidth() { return width; }
}
