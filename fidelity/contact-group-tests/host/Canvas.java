package android.graphics;

import java.util.ArrayList;
import java.util.List;

public final class Canvas {
    public final List<String> events = new ArrayList<>();
    public int save() { return 1; }
    public void restoreToCount(int count) {}
    public void clipRect(int x, int y, int r, int b) {}
    public void drawColor(int color) {}
    public void drawBitmap(Object bitmap, Object x, Object y, Object paint) { events.add(bitmap.toString()); }
}
