package dev.k770.nativeui;

import android.graphics.Canvas;
import android.graphics.Color;
import java.awt.Font;

public final class SonyUi {
    public final Artwork artwork = new Artwork();
    public static final class Artwork {
        public Font regular;
        public String themeImage(String key) { return key; }
        public int color(String key) {
            switch (key) {
                case "Title_text": return 0xff400040;
                case "Scrollbar_slider": return 0xffd6d6d6;
                case "Scrollbar_background": return 0xff929ad1;
                default: throw new AssertionError(key);
            }
        }
    }
    public void title(Canvas c, String title) { c.events.add("title "+title); }
    public void softkeys(Canvas c, String left, String right) {
        if (c.depth != 0) throw new AssertionError("unbalanced clip");
        c.events.add(left+"/"+right);
    }
    public void text(Canvas c, String text, float x, float y, int size, int color) {
        if (color == Color.BLACK) {
            if (size != 22 || x != 1 || c.depth != 1) throw new AssertionError("body");
            c.lines.add(text);
            c.baselines.add((int)y);
        } else {
            c.events.add(text+" "+(int)x+" "+(int)y+" "+size);
        }
    }
}
