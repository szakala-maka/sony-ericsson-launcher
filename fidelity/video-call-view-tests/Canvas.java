package android.graphics;

public final class Canvas {
    public int icon;
    public void drawBitmap(int id, int x, int y, Paint paint) {
        assert x == 108 && y == 72;
        icon = id;
    }
    public void drawRect(int left, int top, int right, int bottom, Paint paint) {
        assert top == 170 && bottom == 171;
    }
}
