package android.graphics;

public final class Paint {
    public static final int ANTI_ALIAS_FLAG=1;
    public enum Join {ROUND}
    public enum Style {FILL,STROKE}
    public enum Align {LEFT,CENTER,RIGHT}
    int color;
    Style style=Style.FILL;
    public Paint(){}
    public Paint(int flags){}
    public void setStyle(Style value){style=value;}
    public void setColor(int value){color=value;}
    public void setTypeface(Object typeface){}
    public void setFontFeatureSettings(String settings){}
    public void setStrokeJoin(Join join){}
    public void setStrokeWidth(float width){}
    public void setTextSize(int size){}
    public void setTextAlign(Align align){}
}
