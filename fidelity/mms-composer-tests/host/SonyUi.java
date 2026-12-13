package dev.k770.nativeui;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import java.awt.Font;
import java.util.Arrays;
import java.util.List;

public final class SonyUi {
    public static final class Artwork {
        public Font regular = new Font(Font.SANS_SERIF, Font.PLAIN, 25);
        public Bitmap icon(int id) { return new Bitmap(id,0,0); }
    }
    public final Artwork artwork = new Artwork();
    public String text(String original) { return original; }
    public void text(Canvas c,String s,float x,float y,int size,int color) {
        c.calls.add("text "+(int)x+" "+(int)y+" "+size+" "+s);
    }
    public void centered(Canvas c,String s,float y,int size,int color) {
        c.calls.add("caption "+(int)y+" "+s);
    }
    public List<String> wrap(String s,int size,int width) {
        if (width!=213 || size!=25) throw new AssertionError("Wrong wrap bounds");
        return Arrays.asList(s.split("\n",-1));
    }
    public void softkeys(Canvas c,String l,String r) {
        if (c.depth!=0) throw new AssertionError("Unbalanced LCD clip");
        c.calls.add("keys "+l+" "+r);
    }
}
