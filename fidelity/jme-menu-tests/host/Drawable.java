package android.graphics.drawable;

public final class Drawable {
    private final String id;
    private int y;
    public Drawable(String id) { this.id = id; }
    public void setBounds(int left, int top, int right, int bottom) { y = top; }
    public void draw(android.graphics.Canvas canvas) { canvas.icons.put(y, id); }
}
