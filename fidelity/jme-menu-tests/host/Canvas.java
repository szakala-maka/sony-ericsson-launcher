package android.graphics;

import java.util.LinkedHashMap;
import java.util.Map;

public final class Canvas {
    public final Map<Integer, String> labels = new LinkedHashMap<>();
    public final Map<Integer, String> icons = new LinkedHashMap<>();
    public int save() { return 1; }
    public void restoreToCount(int count) {}
    public boolean clipRect(int left, int top, int right, int bottom) { return true; }
    public void drawColor(int color) {}
}
