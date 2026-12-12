package android.graphics;

import java.util.ArrayList;
import java.util.List;

public final class Canvas {
    public final List<String> calls = new ArrayList<>();
    public int save() { return 1; }
    public void restoreToCount(int count) { calls.add("restore:" + count); }
    public void clipRect(int l, int t, int r, int b) { calls.add("clip:" + l + "," + t + "," + r + "," + b); }
    public void drawColor(int color) { calls.add("dim:" + Integer.toHexString(color)); }
    public void drawBitmap(Object bitmap, float x, float y, Object paint) {
        calls.add(bitmap + "@" + x + "," + y);
    }
}
