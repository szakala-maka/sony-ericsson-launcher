package android.graphics;
public final class Canvas {
    public int icons;
    public void drawRect(int x, int y, int r, int b, Paint p) {}
    public void drawBitmap(int id, int x, int y, Paint p) {
        assert id == 62209 && x == 9 && y == 97 + icons * 49;
        icons++;
    }
    public int save() { return 1; }
    public void clipRect(int x, int y, int r, int b) {}
    public void restoreToCount(int save) {}
}
