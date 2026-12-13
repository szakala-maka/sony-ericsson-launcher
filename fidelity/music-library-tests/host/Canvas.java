package android.graphics;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Shape;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

/** Paint the actual bank and theme layers. Record text separately from platform rasterization. */
public final class Canvas {
    public final BufferedImage frame = new BufferedImage(240, 320, BufferedImage.TYPE_INT_RGB);
    public final List<String> lines = new ArrayList<>();
    private final Graphics2D graphics = frame.createGraphics();
    private final List<Shape> clips = new ArrayList<>();

    public int save() {
        clips.add(graphics.getClip());
        return clips.size();
    }
    public void clipRect(int l, int t, int r, int b) {
        graphics.clipRect(l, t, r - l, b - t);
    }
    public void restoreToCount(int count) {
        assert clips.size() == count;
        graphics.setClip(clips.remove(count - 1));
    }
    public void drawBitmap(BufferedImage image, int x, int y, Paint paint) {
        assert paint == null || paint.color >>> 24 == 255 : "translucent bitmap";
        graphics.drawImage(image, x, y, null);
    }
    public void drawRect(int l, int t, int r, int b, Paint paint) {
        graphics.setColor(new Color(paint.color, true));
        graphics.fillRect(l, t, r - l, b - t);
    }
    public void text(String label, int x, int y, int size, int color) {
        if (y >= 64) {
            java.awt.Rectangle clip = graphics.getClipBounds();
            assert clip.x == x && clip.contains(x, y) && clip.getMaxX() <= 231;
            if (size == 22) assert clip.getMaxX() == 221;
        }
        lines.add(x + "/" + y + "/" + size + "/" + Integer.toHexString(color) + "/" + label);
    }
    public void finish() {
        assert clips.isEmpty();
        graphics.dispose();
    }
}
