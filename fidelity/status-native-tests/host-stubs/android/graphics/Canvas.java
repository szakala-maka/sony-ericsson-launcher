package android.graphics;
public final class Canvas {
    public boolean fill, border, shadow;
    public void drawRect(int x, int y, int r, int b, Paint p) {
        fill |= x == 7 && y == 70 && r == 230 && b == 283 && p.color == 0xccf6f6f6;
        border |= x == 6 && y == 69 && r == 231 && b == 70 && p.color == 0xb3000000;
        shadow |= x == 231 && y == 70 && r == 232 && b == 284 && p.color == 0x66000000;
    }
    public int save() { return 1; }
    public void clipRect(int x, int y, int r, int b) {}
    public void restoreToCount(int save) {}
}
