package android.graphics;

public final class Paint {
    public static final int ANTI_ALIAS_FLAG = 1;
    public enum Align { LEFT, CENTER, RIGHT }
    int color;
    String face;
    public Paint() {}
    public Paint(int flags) {}
    public void setFontFeatureSettings(String value) {}
    public void setColor(int value) { color = value; }
    public void setTextAlign(Align align) {}
    public void setTextSize(float size) {}
    public void setTypeface(String value) { face = value; }
}
