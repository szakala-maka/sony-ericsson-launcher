package android.graphics;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

/** Only the LCD drawing primitives exercised by CalculatorView. */
public final class Canvas {
    public final BufferedImage frame = new BufferedImage(240, 320, BufferedImage.TYPE_INT_RGB);
    public final boolean[][] opaque = new boolean[320][240];
    private final Graphics2D graphics = frame.createGraphics();
    private final Font number, stored;
    private final List<Shape> clips = new ArrayList<>();
    public final List<String> lines = new ArrayList<>();

    public Canvas(Font regular, Font bold) {
        number = regular.deriveFont(30f);
        stored = bold.deriveFont(20f);
        graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    }
    public int save() {
        clips.add(graphics.getClip());
        return clips.size();
    }
    public void clipRect(int l, int t, int r, int b) {
        graphics.clipRect(l, t, r - l, b - t);
    }
    public void restoreToCount(int count) {
        while (clips.size() >= count) graphics.setClip(clips.remove(clips.size() - 1));
    }
    public void drawRect(int l, int t, int r, int b, Paint p) {
        graphics.setColor(new Color(p.color, true));
        graphics.fillRect(l, t, r - l, b - t);
    }
    public void drawText(String value, int x, int y, Paint p) {
        boolean memory = y == 99;
        assert p.color == 0xff000000;
        assert x == (memory ? 23 : 225);
        assert p.font.equals(memory ? stored : number);
        assert p.align == (memory ? Paint.Align.LEFT : Paint.Align.RIGHT);
        graphics.setFont(p.font);
        graphics.setColor(Color.BLACK);
        if (!memory) x -= graphics.getFontMetrics().stringWidth(value);
        graphics.drawString(value, x, y);
        if (!value.isEmpty()) lines.add(y + "=" + value);
    }
    public void background(BufferedImage image) { graphics.drawImage(image, 0, 0, null); }
    public void drawBitmap(BufferedImage image, int x, int y, Paint paint) {
        graphics.drawImage(image, x, y, null);
        // Pixels with a fully opaque topmost bank layer must match RGB565 exactly.
        for (int j = 0; j < image.getHeight(); j++) {
            for (int i = 0; i < image.getWidth(); i++) {
                int alpha = image.getRGB(i, j) >>> 24;
                if (alpha != 0) opaque[y+j][x+i] = alpha == 255;
            }
        }
    }
    public void finish() {
        assert clips.isEmpty();
        graphics.dispose();
    }
}
