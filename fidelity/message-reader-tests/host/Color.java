package android.graphics;

public final class Color {
    public static final int BLACK = 0xff000000, WHITE = 0xffffffff;
    public static int red(int rgb) { return rgb >> 16 & 255; }
    public static int green(int rgb) { return rgb >> 8 & 255; }
    public static int blue(int rgb) { return rgb & 255; }
    public static int rgb(int r, int g, int b) { return BLACK | r << 16 | g << 8 | b; }
}
