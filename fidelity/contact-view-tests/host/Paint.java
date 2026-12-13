package android.graphics;

public final class Paint {
    int argb = 0xff000000;
    public void setColor(int color) { argb = color; }
    public void setAlpha(int alpha) { argb = argb & 0xffffff | alpha << 24; }
}
