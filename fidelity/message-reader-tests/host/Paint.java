package android.graphics;

import java.awt.Font;
import java.awt.font.FontRenderContext;

public final class Paint {
    public static final int ANTI_ALIAS_FLAG = 1;
    public static int calls, longest;
    public int color;
    private static final FontRenderContext CONTEXT = new FontRenderContext(null, true, true);
    private Font font;
    public Paint() {}
    public Paint(int flags) {}
    public void setTypeface(Font value) { font = value; }
    public void setFontFeatureSettings(String value) {}
    public void setTextSize(float size) { font = font.deriveFont(size); }
    public void setColor(int value) { color = value; }
    public float measureText(String text, int start, int end) {
        float total = 0;
        for (int i = start; i < end; i++) total += Math.round(font.getStringBounds(text, i, i+1, CONTEXT).getWidth());
        return total;
    }
    public void setAlpha(int alpha) { color = color & 0xffffff | alpha << 24; }

    // Round original TTF advances to whole pixels. Force awkward UTF-16 cut points too.
    public int breakText(String text, int start, int end, boolean forward, float width, float[] out) {
        calls++;
        longest = Math.max(longest, end - start);
        for (int i = start; i < end; i++) {
            char ch = text.charAt(i);
            width -= ch == '\ufffd' ? 500 : Character.isSurrogate(ch) ? 6
                    : Math.round(font.getStringBounds(text, i, i+1, CONTEXT).getWidth());
            if (width < 0) return i-start;
        }
        return end-start;
    }
}
