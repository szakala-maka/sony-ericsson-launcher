package android.graphics;

import java.awt.AlphaComposite;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/** Only the LCD drawing operations used by ContactCardView. */
public final class Canvas {
    public final BufferedImage lcd = new BufferedImage(240, 320, BufferedImage.TYPE_INT_RGB);
    public final List<String> events = new ArrayList<>();
    private final ArrayDeque<Graphics2D> stack = new ArrayDeque<>();
    public Graphics2D g = lcd.createGraphics();

    public Canvas(BufferedImage background) {
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.drawImage(background, 0, 0, null);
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
    public void clipRect(int x, int y, int r, int b) {
        assert x >= 0 && y >= 28 && x < r && y < b && r <= 240 && b <= 290;
        g.clipRect(x, y, r - x, b - y);
    }
    public void translate(int x, int y) { g.translate(x, y); }

    public void drawBitmap(BufferedImage b, int x, int y, Paint paint) {
        assert x >= 0 && y >= 28 && x + b.getWidth() <= 240 && y + b.getHeight() <= 290;
        events.add("image " + x + " " + y + " " + b.getWidth() + " " + b.getHeight());
        if (paint != null) g.setComposite(AlphaComposite.SrcOver.derive((paint.argb >>> 24) / 255f));
        g.drawImage(b, x, y, null);
        g.setComposite(AlphaComposite.SrcOver);
    }
    public void drawRect(int x, int y, int r, int b, Paint paint) {
        assert x >= 0 && y >= 96 && x < r && y < b && r <= 240 && b <= 290;
        events.add("rect " + x + " " + y + " " + r + " " + b);
        g.setColor(new java.awt.Color(paint.argb, true));
        g.fillRect(x, y, r - x, b - y);
    }
    public void finish(String keys) {
        assert stack.isEmpty() && events.get(events.size() - 1).equals(keys) : events;
        g.dispose();
    }
}
