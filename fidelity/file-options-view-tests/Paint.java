package android.graphics;

import java.awt.Font;
import java.awt.font.FontRenderContext;

/** Measure the bundled Sony font without subpixel advances. */
public final class Paint {
    private static final FontRenderContext CONTEXT = new FontRenderContext(null, true, false);
    private Font font;
    int color;

    public void setTypeface(Font value) { font = value; }
    public void setTextSize(float size) { font = font.deriveFont(size); }
    public void setSubpixelText(boolean enabled) { if (enabled) throw new AssertionError(); }
    public void setFontFeatureSettings(String value) { }
    public void setColor(int value) { color = value; }
    public float measureText(String value) {
        return (float) font.getStringBounds(value, CONTEXT).getWidth();
    }
}
