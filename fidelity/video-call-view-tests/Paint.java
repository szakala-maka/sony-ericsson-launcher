package android.graphics;

import java.awt.Font;
import java.awt.font.FontRenderContext;

/** Approximate Android's integer advances using the shipped Sony typeface. */
public final class Paint {
    public static final int ANTI_ALIAS_FLAG = 1;
    private static final FontRenderContext CONTEXT = new FontRenderContext(null, true, false);
    private Font regular, font;

    public Paint(int flags) {}
    public void setTypeface(Font regular) { this.regular = regular; }
    public void setFontFeatureSettings(String settings) {}
    public void setColor(int ink) {}
    public void setTextSize(int size) { font = regular.deriveFont((float) size); }
    public float measureText(String value) {
        return (float) font.getStringBounds(value, CONTEXT).getWidth();
    }
    public int breakText(String value, boolean forwards, float limit, float[] measured) {
        int i = 0;
        while (i < value.length() && measureText(value.substring(0, i + 1)) <= limit) i++;
        return i;
    }
}
