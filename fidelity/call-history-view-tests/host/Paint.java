package android.graphics;

public final class Paint {
    public static final int ANTI_ALIAS_FLAG = 1;
    int alpha = 255;
    private float size;
    public Paint() {}
    public Paint(int flags) {}
    public void setTypeface(Object face) {}
    public void setFontFeatureSettings(String value) {}
    public void setTextSize(float size) { this.size = size; }
    public float measureText(String value) { return value.length() * size / 2; }
    public void setAlpha(int value) { assert value >= 0 && value <= 255; alpha = value; }
    public void setColor(int value) { alpha = 255; }
}
