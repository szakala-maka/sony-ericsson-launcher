package android.graphics;
public final class Bitmap {
    public boolean recycled;
    public void recycle() { recycled = true; }
}
