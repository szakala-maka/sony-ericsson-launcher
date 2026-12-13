package android.graphics;

import java.awt.Font;
import java.awt.font.FontRenderContext;

public final class Paint {
    public enum Align { LEFT, RIGHT }
    private static final FontRenderContext METRICS = new FontRenderContext(null, true, false);
    int color;
    float scale = 1;
    Align align;
    Font font;
    public void setTypeface(Font face) { font = face; }
    public void setTextSize(float size) { font = font.deriveFont(size); }
    public void setTextAlign(Align value) { align = value; }
    public void setTextScaleX(float value) { scale = value; }
    public void setAntiAlias(boolean on) { assert on; }
    public void setFontFeatureSettings(String value) { assert value.equals("kern=0,liga=0"); }
    public void setColor(int value) { color = value; }
    public float measureText(String value) { return scale * (float) font.getStringBounds(value, METRICS).getWidth(); }
}
