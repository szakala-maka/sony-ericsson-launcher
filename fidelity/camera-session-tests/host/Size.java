package android.util;

/** Value type for host-only stream selection tests. */
public final class Size {
    private final int width, height;

    public Size(int width, int height) {
        this.width = width;
        this.height = height;
    }

    public int getWidth() { return width; }
    public int getHeight() { return height; }

    @Override public boolean equals(Object other) {
        return other instanceof Size && width == ((Size) other).width && height == ((Size) other).height;
    }

    @Override public int hashCode() { return width * 31 + height; }
}
