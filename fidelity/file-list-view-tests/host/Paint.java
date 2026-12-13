package android.graphics;

import java.awt.Font;
import java.awt.font.FontRenderContext;

public final class Paint {
    public static final int ANTI_ALIAS_FLAG=1;
    private final FontRenderContext context=new FontRenderContext(null,true,false);
    private Font font;
    public Paint(int flags){}
    public void setTypeface(Font regular){font=regular;}
    public void setTextSize(int size){font=font.deriveFont((float)size);}
    public void setFontFeatureSettings(String value){}
    public void setColor(int color){}
    public float measureText(String value){return (float)font.getStringBounds(value,context).getWidth();}
    public int breakText(String text,boolean forward,int width,float[] result){
        assert forward;
        int n=text.length();
        while(n>0&&measureText(text.substring(0,n))>width)n--;
        return n;
    }
}
