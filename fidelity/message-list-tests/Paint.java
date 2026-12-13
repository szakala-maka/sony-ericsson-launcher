package android.graphics;

/** Fixed advances for geometry checks. A 25 px numeral occupies 13 LCD pixels. */
public final class Paint {
    public static final int ANTI_ALIAS_FLAG = 1;
    int alpha = 255;
    private int advance;
    public Paint() {}
    public Paint(int flags) {}
    public void setTypeface(Object face) {}
    public void setFontFeatureSettings(String value) {}
    public void setTextSize(float size) { advance = Math.round(size / 2); }
    public float measureText(String value) { return value.length() * advance; }
    public int breakText(String value, boolean forward, float width, float[] measured) {
        return Math.min(value.length(), (int) width / advance);
    }
    public void setAlpha(int value) { assert value >= 0 && value <= 255; alpha = value; }
    public void setColor(int value) { alpha = 255; }
}
