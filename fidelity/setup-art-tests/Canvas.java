package android.graphics;
public final class Canvas {
    public Bitmap drawn;
    public float left, top;
    public void drawBitmap(Bitmap b, float x, float y, Paint paint) {
        if (drawn != null) throw new AssertionError("Extra draw");
        drawn = b;
        left = x;
        top = y;
    }
}
