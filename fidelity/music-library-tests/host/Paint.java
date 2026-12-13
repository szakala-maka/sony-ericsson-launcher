package android.graphics;

public final class Paint {
    int color;
    public void setFilterBitmap(boolean filter) { assert !filter; }
    public void setColor(int argb) { color = argb; }
}
