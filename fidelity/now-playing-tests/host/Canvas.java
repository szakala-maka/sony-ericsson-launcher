package android.graphics;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

public final class Canvas {
    public final BufferedImage lcd = new BufferedImage(240, 320, BufferedImage.TYPE_INT_RGB);
    public final List<String> text = new ArrayList<>();
    public final List<Integer> icons = new ArrayList<>();
    public String keys;
    private final ArrayDeque<Graphics2D> stack = new ArrayDeque<>();
    private Graphics2D g = lcd.createGraphics();

    public Canvas() {
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    }
    public int save() {
        stack.push(g);
        g = (Graphics2D) g.create();
        return stack.size();
    }
    public void restoreToCount(int count) {
        assert count == stack.size();
        g.dispose();
        g = stack.pop();
    }
    public void clipRect(int l, int t, int r, int b) { g.clipRect(l, t, r - l, b - t); }
    public void drawBitmap(Bitmap b, float x, float y, Paint paint) {
        icons.add(b.id);
        g.drawImage(b.image, (int) x, (int) y, null);
    }
    public void drawBitmap(Bitmap b, Rect src, Rect dst, Paint paint) {
        assert src == null;
        g.drawImage(b.image, dst.left, dst.top, dst.right - dst.left, dst.bottom - dst.top, null);
    }
    public void drawRect(float l, float t, float r, float b, Paint p) {
        g.setColor(new Color(p.color, true));
        g.fillRect((int) l, (int) t, (int) (r - l), (int) (b - t));
    }
    public void drawText(String value, float x, float y, Paint p) {
        text.add(value);
        Graphics2D label = (Graphics2D) g.create();
        label.setColor(new Color(p.color, true));
        label.setFont(p.font);
        label.translate(p.align == Paint.Align.RIGHT ? x - p.measureText(value) : x, y);
        label.scale(p.scale, 1);
        label.drawString(value, 0, 0);
        label.dispose();
    }
    public void finish() {
        assert stack.isEmpty();
        g.dispose();
        for (int y = 0; y < 320; y++) if (y < 28 || y >= 290)
            for (int x = 0; x < 240; x++) assert lcd.getRGB(x, y) == 0xff000000;
    }
}
