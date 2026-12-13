package android.graphics;

import java.util.ArrayList;
import java.util.List;

/** Record LCD calls in order. Android still owns actual compositing and font rasterization. */
public final class Canvas {
    public final List<String> calls = new ArrayList<>();
    public int depth;
    public int save() { return ++depth; }
    public void restoreToCount(int count) { depth = count - 1; }
    public void clipRect(int l,int t,int r,int b) { calls.add("clip "+l+" "+t+" "+r+" "+b); }
    public void drawRect(int l,int t,int r,int b,Paint p) {
        calls.add("fill "+l+" "+t+" "+r+" "+b+" "+Integer.toHexString(p.color));
    }
    public void drawRoundRect(int l,int t,int r,int b,int x,int y,Paint p) {
        calls.add("round "+l+" "+t+" "+r+" "+b+" "+Integer.toHexString(p.color));
    }
    public void drawBitmap(Bitmap b,int x,int y,Paint p) { calls.add("icon "+b.id+" "+x+" "+y); }
    public void drawBitmap(Bitmap b,Rect source,Rect dest,Paint p) {
        calls.add("picture "+dest.left+" "+dest.top+" "+dest.right+" "+dest.bottom);
    }
}
