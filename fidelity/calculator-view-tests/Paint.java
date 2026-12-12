package android.graphics;

import java.awt.Font;

public final class Paint {
    public static final int ANTI_ALIAS_FLAG = 1;
    public enum Align { LEFT, RIGHT }
    int color = 0xff000000;
    Align align = Align.LEFT;
    Font font;
    public Paint() {}
    public Paint(int flags) { assert flags == ANTI_ALIAS_FLAG; }
    public void setColor(int value) { color = value; }
    public void setTextAlign(Align value) { align = value; }
    public void setTypeface(Font value) { font = value; }
    public void setTextSize(float size) { font = font.deriveFont(size); }
    public void setFontFeatureSettings(String value) { assert value.equals("kern=0,liga=0"); }
}
