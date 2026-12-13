package android.graphics;

import java.util.ArrayList;
import java.util.List;

public final class Canvas {
    public final List<String> icons = new ArrayList<>(), bars = new ArrayList<>();
    public int clipRight, clipY;

    public void drawBitmap(int id, int x, int y, Paint paint) {
        icons.add(id + "@" + x + "," + y);
    }
    public void drawRect(int x, int y, int r, int b, Paint paint) {
        assert 231 <= x && x < r && r <= 240 && 64 <= y && y < b && b <= 290;
        bars.add(x + "," + y + "," + r + "," + b);
    }
    public int save() { assert clipRight == 0; return 1; }
    public void clipRect(int x, int y, int r, int b) {
        assert x == 31 && y >= 64 && b == y + 31 && b <= 290;
        clipRight = r;
        clipY = y;
    }
    public void restoreToCount(int count) { assert count == 1; clipRight = 0; }
}
