package android.graphics;

import java.util.ArrayList;
import java.util.List;

public final class Canvas {
    public final List<String> events = new ArrayList<>();
    public final List<String> lines = new ArrayList<>();
    public final List<Integer> baselines = new ArrayList<>();
    public int depth;
    public int save() { return ++depth; }
    public void restoreToCount(int count) { if (count != depth--) throw new AssertionError(); }
    public void clipRect(int x, int y, int r, int b) { events.add("clip "+x+" "+y+" "+r+" "+b); }
    public void drawRect(int x, int y, int r, int b, Paint paint) {
        events.add(Integer.toHexString(paint.color)+" "+x+" "+y+" "+r+" "+b);
    }
    public void drawColor(int color) { events.add("fill "+Integer.toHexString(color)); }
    public void drawBitmap(String key, int x, int y, Paint paint) { events.add(key+" "+x+" "+y); }
}
