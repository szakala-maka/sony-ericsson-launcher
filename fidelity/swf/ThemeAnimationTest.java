package dev.k770.nativeui.swf;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Random;
import javax.imageio.ImageIO;
import static dev.k770.nativeui.swf.SwfMovie.*;

/** Exercise the production frame routines with a host raster sink, without Android or a VM. */
public final class ThemeAnimationTest implements ThemeMovie.Sink {
    private final BufferedImage sheet = new BufferedImage(4 * 240, 3 * 320, BufferedImage.TYPE_INT_RGB);
    private BufferedImage frame;
    private SwfMovie movie;
    private final int[] count = new int[48];
    private int checks, lastId, lastColor;
    private double lastX, lastY;

    private void check(boolean ok, String message) {
        checks++;
        if (!ok) throw new AssertionError(message);
    }

    private interface Decode { void run() throws IOException; }
    private void reject(Decode decode) throws IOException {
        try {
            decode.run();
            throw new AssertionError("Unexpected movie accepted");
        } catch (IOException expected) {
            checks++;
        }
    }

    @Override public void shape(int id, ThemeMovie.Pose pose) {
        count[id]++;
        lastId = id;
        lastX = pose.x;
        lastY = pose.y;
        lastColor = pose.color(0xffffffff);
        if (frame == null) return;
        Shape shape = (Shape) movie.symbols.get(id);
        for (int i = 0; i < shape.fills.size(); i++) {
            Fill fill = shape.fills.get(i);
            Path2D path = new Path2D.Double(Path2D.WIND_EVEN_ODD);
            for (SwfPaths.Contour contour : SwfPaths.fill(shape, i + 1)) {
                Edge first = contour.edges.get(0);
                path.moveTo(first.x0, first.y0);
                for (Edge e : contour.edges) {
                    if (e.curved) path.quadTo(e.cx, e.cy, e.x1, e.y1);
                    else path.lineTo(e.x1, e.y1);
                }
                path.closePath();
            }
            if (path.getCurrentPoint() == null) continue;
            Graphics2D g = frame.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.transform(new AffineTransform(pose.a, pose.b, pose.c, pose.d, pose.x, pose.y));
            if (fill.type == 0) {
                g.setColor(new Color(pose.color(fill.color), true));
                g.fill(path);
            } else {
                BitmapSymbol image = (BitmapSymbol) movie.symbols.get(fill.bitmapId);
                BufferedImage bitmap = new BufferedImage(image.width, image.height, BufferedImage.TYPE_INT_ARGB);
                int[] pixels = image.pixels();
                for (int j = 0; j < pixels.length; j++) pixels[j] = pose.color(pixels[j]);
                bitmap.setRGB(0, 0, image.width, image.height, pixels, 0, image.width);
                Matrix m = fill.matrix;
                g.clip(path);
                g.drawImage(bitmap, new AffineTransform(m.a, m.b, m.c, m.d, m.tx, m.ty), null);
            }
            g.dispose();
        }
    }

    private void sample(ThemeMovie animation, long tick, int index) {
        java.util.Arrays.fill(count, 0);
        movie = animation.movie;
        if (animation instanceof DesktopAnimation) ((DesktopAnimation) animation).frame(this, tick, index);
        else ((StandbyAnimation) animation).frame(this, tick);
    }

    private BufferedImage capture(ThemeMovie animation, long tick, int index, int cell) {
        frame = new BufferedImage(240, 320, BufferedImage.TYPE_INT_RGB);
        sample(animation, tick, index);
        Graphics2D g = sheet.createGraphics();
        g.drawImage(frame, cell % 4 * 240, cell / 4 * 320, null);
        g.dispose();
        BufferedImage result = frame;
        frame = null;
        return result;
    }

    private int changed(BufferedImage before, BufferedImage after) {
        int n = 0;
        for (int y = 0; y < 320; y++) for (int x = 0; x < 240; x++)
            if (before.getRGB(x, y) != after.getRGB(x, y)) n++;
        return n;
    }

    private void run(String root, String output) throws IOException {
        byte[] aperture = Files.readAllBytes(Paths.get(root, "themes/Aperture.thm/Aperture_standby.swf"));
        byte[] grid = Files.readAllBytes(Paths.get(root, "themes/Grid line.thm/GridLine_standby.swf"));
        byte[] desktop = Files.readAllBytes(Paths.get(root, "original-fs/tpa/preset/system/desktop/flash/Aperture_desktop.swf"));
        StandbyAnimation a = StandbyAnimation.decode(aperture, new Random(7));
        StandbyAnimation g = StandbyAnimation.decode(grid, new Random(7));
        DesktopAnimation d = new DesktopAnimation(desktop);
        reject(() -> StandbyAnimation.decode(null, new Random()));
        reject(() -> StandbyAnimation.decode(desktop, new Random()));
        reject(() -> new DesktopAnimation(grid));
        aperture[2272] ^= 1;
        grid[34209] ^= 1;
        desktop[31] ^= 1;
        reject(() -> StandbyAnimation.decode(aperture, new Random()));
        reject(() -> StandbyAnimation.decode(grid, new Random()));
        reject(() -> new DesktopAnimation(desktop));

        sample(a, 0, 0);
        check(count[2] == 0, "Aperture init");
        sample(a, 1, 0);
        check(count[2] == 2 && lastColor == 0xffffffff, "two first-frame flashes");
        sample(a, 28, 0);
        check(count[2] == 56, "28 pairs");
        sample(a, Long.MAX_VALUE / 50, 0);
        check(count[2] > 0 && count[2] <= 56, "bounded seek");
        capture(a, 7, 0, 0);
        BufferedImage a28 = capture(a, 28, 0, 1);
        int deltaA = changed(a28, capture(a, 29, 0, 2));
        check(deltaA > 300, "moving aperture");
        capture(a, 163, 0, 3);

        BufferedImage base = capture(g, 0, 0, 4);
        check(count[2] == 1 && count[3] == 0, "Grid init");
        BitmapSymbol bg = (BitmapSymbol) g.movie.symbols.get(1);
        check(base.getRGB(0, 0) == bg.pixels()[240 * 320 - 1], "reversed background fill");
        sample(g, 11, 0);
        check(count[3] == 1 && lastColor >>> 24 == 22, "Grid enters authored frame 2");
        capture(g, 25, 0, 5);
        BufferedImage g36 = capture(g, 36, 0, 6);
        check(count[5] == 5 && count[3] == 19, "five light placements");
        int deltaG = changed(g36, capture(g, 37, 0, 7));
        check(deltaG > 300, "moving grid");
        sample(g, 81, 0);
        check(count[3] == 0, "end of wave");
        sample(g, 82, 0);
        check(count[3] == 1, "next wave");

        capture(d, 0, 4, 8);
        check(lastId == 12 && lastX == 120 && lastY == 135, "initial messaging focus");
        BufferedImage d40 = capture(d, 40, 4, 9);
        check(count[32] == 68 && lastColor == 0xffffffff, "desktop spiral and full focus");
        int deltaD = changed(d40, capture(d, 41, 3, 10));
        check(count[10] == 1 && count[12] == 1 && count[42] == 1 && count[44] == 1, "camera transition");
        check(deltaD > 300, "moving focus");
        capture(d, 52, 3, 11);
        check(count[12] == 0 && count[44] == 0 && count[42] == 1, "camera settled");
        for (int i = 0; i < 12; i++) {
            sample(d, 60 + i * 10, i);
            sample(d, 69 + i * 10, i);
            check(lastId == 4 + 2 * i && lastX == 50 + 70 * (i % 3) && lastY == 77 + 58 * (i / 3),
                    "icon placement " + i);
        }
        for (int tick = 0; tick < 2400; tick++) {
            sample(a, tick, 0);
            check(count[2] <= 56, "spiral budget");
            sample(g, tick, 0);
            check(count[3] <= 19 && count[5] <= 7, "grid budget");
            sample(d, tick, tick % 12);
            check(count[32] <= 68 && count[2] == 1, "desktop budget");
        }
        ImageIO.write(sheet, "png", Paths.get(output, "theme-frames.png").toFile());
        System.out.println("PASS " + checks + " theme checks; changed pixels (A28/29, G36/37, D40/41) "
                + deltaA + ", " + deltaG + ", " + deltaD);
    }

    public static void main(String[] args) throws IOException {
        new ThemeAnimationTest().run(args[0], args[1]);
    }
}
