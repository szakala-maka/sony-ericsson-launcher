package android.graphics;

import java.awt.Font;
import java.awt.font.FontRenderContext;

public final class Paint {
    private Font font;
    public int color;
    public void setTypeface(Font value) { font=value; }
    public void setFontFeatureSettings(String value) {}
    public void setTextSize(float size) { font=font.deriveFont(size); }
    public void setColor(int value) { color=value; }
    public float measureText(String value) {
        return (float)font.getStringBounds(value,new FontRenderContext(null,true,false)).getWidth();
    }
}
