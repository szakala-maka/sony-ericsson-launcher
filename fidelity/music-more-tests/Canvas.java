package android.graphics;

import java.util.ArrayList;
import java.util.List;

/** Record LCD calls. The reference checks use the actual theme and icon decoders. */
public final class Canvas {
    public final List<String> calls = new ArrayList<>();
    public int saves;

    public int save() { return ++saves; }
    public void restoreToCount(int count) {
        if (count != saves--) throw new AssertionError("unbalanced clip");
    }
    public void clipRect(int l, int t, int r, int b) {
        calls.add("clip " + l + " " + t + " " + r + " " + b);
    }
    public void drawRect(int l, int t, int r, int b, Paint p) {
        calls.add("rect " + l + " " + t + " " + r + " " + b + " " + Integer.toHexString(p.color));
    }
    public void drawBitmap(String name, int x, int y, Paint p) {
        calls.add(name + " " + x + " " + y);
    }
}
