package android.graphics;

import java.util.ArrayList;
import java.util.List;

public final class Canvas {
    public int saves;
    public String keys;
    public final List<String> labels = new ArrayList<>();
    public final List<String> rectangles = new ArrayList<>();
    public int save() { return ++saves; }
    public void clipRect(int l, int t, int r, int b) {
        assert t >= 28 && b <= 290;
    }
    public void restoreToCount(int count) { assert count == saves; saves--; }
    public void drawRect(int l, int t, int r, int b, Paint paint) {
        assert l >= 0 && l < r && r <= 240 && t >= 28 && t < b && b <= 290;
        rectangles.add(l + "," + t + "," + r + "," + b + "," + Integer.toHexString(paint.color));
    }
    public void drawRoundRect(int l, int t, int r, int b, int rx, int ry, Paint paint) {
        drawRect(l, t, r, b, paint);
    }
    public void drawText(String value, int x, int y, Paint paint) {
        labels.add(value + "@" + x + "," + y + "," + paint.face);
    }
}
