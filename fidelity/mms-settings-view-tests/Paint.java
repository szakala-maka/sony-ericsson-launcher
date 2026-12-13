package android.graphics;

public final class Paint {
    public enum Align { LEFT }
    int color;
    float size;
    public void setTextSize(float value) { size = value; }
    public void setColor(int value) { color = value; }
    public void setTextAlign(Align align) { assert align == Align.LEFT; }
    public void setAlpha(int alpha) { assert alpha == 255; }
    public Typeface setTypeface(Typeface face) { return face; }
    public void setFontFeatureSettings(String value) { assert value.equals("kern=0,liga=0"); }
    public void setAntiAlias(boolean on) {}
    public void setSubpixelText(boolean on) {}
    public void setDither(boolean on) {}
    public void setFilterBitmap(boolean on) {}
}
