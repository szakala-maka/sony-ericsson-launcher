package android.graphics;

import java.awt.Font;
import java.awt.font.FontRenderContext;

/** Whole-pixel host metrics for the bundled font. */
public final class Paint {
    private static final FontRenderContext METRICS = new FontRenderContext(null, true, false);
    public enum Align { LEFT, RIGHT }
    Align align;
    public int color;
    final float scale = 1;
    public Font font;
    public void setTextAlign(Align value) { align=value; }
    public void setTextSize(float size) { font=font.deriveFont(size); }
    public void clearShadowLayer() {}
    public void setColor(int ink) { color=ink; }
    public void setAlpha(int alpha) { color=(color&0xffffff)|(alpha<<24); }
    public float measureText(String value) { return (float)font.getStringBounds(value,METRICS).getWidth(); }
}
