package android.graphics;

import java.util.ArrayList;
import java.util.List;

/** Record settled draw calls from the actual SonyUi bytecode. */
public final class Canvas {
    public String title, left, right;
    public final List<String> labels = new ArrayList<>();
    public final List<Bitmap> icons = new ArrayList<>();
    public final List<String> rects = new ArrayList<>();
    public int highlight = -1, depth;

    public int save() { return ++depth; }
    public void restoreToCount(int n) { assert depth == n; depth--; }
    public boolean clipRect(int l, int t, int r, int b) { return true; }
    public void drawBitmap(Bitmap image, float x, float y, Paint paint) {
        if (image.id == -1) {
            assert x == 15 && image.w == 200 && image.h == 33;
            highlight = (int) y;
        } else if (image.id > 0) {
            assert x == 4 && y == 68 + 31 * icons.size() && image.w == 25 && image.h == 25;
            icons.add(image);
        }
    }
    public void drawText(String value, float x, float y, Paint paint) {
        assert x == 31 && y == 88 + 31 * labels.size() && paint.size == 25;
        assert (paint.color == 0xffffffff) == (y != highlight + 24);
        labels.add(value);
    }
    public void drawRect(float l, float t, float r, float b, Paint paint) {
        rects.add((int) l + "," + (int) t + "," + (int) r + "," + (int) b);
    }
}
