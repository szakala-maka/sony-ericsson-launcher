package android.graphics;

import java.util.ArrayList;
import java.util.List;

public final class Canvas {
    public final List<String> events = new ArrayList<>();
    public int depth;
    public int save() { return ++depth; }
    public int saveLayerAlpha(int x, int y, int r, int b, int alpha) {
        events.add("layer " + alpha);
        return save();
    }
    public void restoreToCount(int count) { assert count == depth; depth--; }
    public void clipRect(int x, int y, int r, int b) {
        assert x < r && y < b && b <= 290;
        events.add("clip " + x + " " + y + " " + r + " " + b);
    }
    public void translate(int x, int y) { events.add("translate " + x + " " + y); }
    public void drawBitmap(Bitmap b, int x, int y, Paint p) {
        events.add(b.name + " " + x + " " + y + " " + (p == null ? 255 : p.alpha));
    }
    public void drawRect(int x, int y, int r, int b, Paint p) {
        assert y >= 96 && b <= 290 && b > y;
        events.add("rect " + x + " " + y + " " + r + " " + b);
    }
}
