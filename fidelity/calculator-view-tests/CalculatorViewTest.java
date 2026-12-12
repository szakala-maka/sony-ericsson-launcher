import android.graphics.Canvas;
import dev.k770.nativeui.SonyUi;
import dev.k770.nativeui.organizer.CalculatorView;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javax.imageio.ImageIO;

public final class CalculatorViewTest {
    // Capture numbers grouped by identical visible content. The controller formats each line.
    private static final String[] CASES = {
        "7|2|8|- 3||", "8|6|8|- 3|5|", "10|6|8|- 3|5|5",
        "11|3|0|||5", "12|3|5|||5", "14|3|5|||", "15|3|-5|||",
        "16|6|6|× 7|42|", "17|3|2|+||", "18|6|28|÷ 2|14|",
        "19|6|1.5|+ 2|3.5|", "20|5|50%|||", "21,22,28|6|0|||",
        "23|6|200|||", "24|3|200|+ 10||", "25|6|200|+ 10%||", "26|0|220|÷||",
        "29|6|1|||", "30|6|123456789|||", "31|2|123456789|-||",
        "32|2|123456789|- 9||", "33|6|123456789|- 9|123456780|",
        "34,35|3|123456789|||", "36|3|123456780|||", "37|1|123456780|||",
        "38|1|123456780|× 9||", "103|3|0|||", "104|4|1.5|||", "105,106|4|-1.5|||"
    };

    private static int rgb565(int p) {
        return (((p >>> 19) & 31) * 255 / 31 << 16)
                | (((p >>> 10) & 63) * 255 / 63 << 8) | ((p & 255) / 8 * 255 / 31);
    }

    private static Rectangle ink(BufferedImage frame, int top, int end) {
        Rectangle bounds = new Rectangle(0, 0, -1, -1);
        for (int y = top; y < end; y++) {
            for (int x = 10; x < 229; x++) {
                if ((frame.getRGB(x, y) & 255) < 140) bounds.add(x, y);
            }
        }
        return bounds;
    }

    private static double compare(Canvas c, BufferedImage original, int step) {
        int opaque = 0, error = 0;
        for (int y = 248; y < 290; y++) {
            for (int x = 0; x < 240; x++) {
                int got = rgb565(c.frame.getRGB(x, y)), want = original.getRGB(x, y) & 0xffffff;
                if (c.opaque[y][x]) {
                    assert got == want : step + " bank pixel " + x + "," + y;
                    opaque++;
                }
                for (int shift = 0; shift <= 16; shift += 8)
                    error += Math.abs(((got >>> shift) & 255) - ((want >>> shift) & 255));
            }
        }
        assert opaque == 9026;
        double mean = error / (240.0 * 42 * 3);
        assert mean < 0.4 : step + " strip mean " + mean;
        for (int[] band : new int[][] {{75,110}, {140,170}, {170,205}, {206,239}}) {
            Rectangle got = ink(c.frame, band[0], band[1]), want = ink(original, band[0], band[1]);
            assert got.isEmpty() == want.isEmpty();
            assert Math.abs(got.x - want.x) <= 3 && Math.abs(got.y - want.y) <= 2
                    && Math.abs(got.getMaxX() - want.getMaxX()) <= 2
                    && Math.abs(got.getMaxY() - want.getMaxY()) <= 1 : step + " " + got + " vs " + want;
        }
        // Check the whole outline and a text-free band of translucent paper.
        // RGB565 blending order differs between the two renderers.
        for (int y = 73; y <= 241; y++) {
            for (int x = 8; x <= 231; x++) {
                if (y >= 75 && y < 239 && x >= 10 && x < 229
                        && (y < 110 || y > 139) && y != 205) continue;
                int got = rgb565(c.frame.getRGB(x, y)), want = original.getRGB(x, y) & 0xffffff;
                if (y == 205 && x >= 23 && x <= 225) assert got == 0 && want == 0;
                for (int shift = 0; shift <= 16; shift += 8)
                    assert Math.abs(((got >>> shift) & 255) - ((want >>> shift) & 255)) <= 10
                            : step + " paper " + x + "," + y;
            }
        }
        return mean;
    }

    public static void main(String[] args) throws Exception {
        SonyUi ui = new SonyUi(Paths.get(args[0]));
        CalculatorView view = new CalculatorView(ui);
        double worst = 0;
        int frames = 0, selections = 0;
        for (String line : CASES) {
            String[] f = line.split("\\|", -1);
            int selected = Integer.parseInt(f[1]);
            Canvas c = new Canvas(ui.regular, ui.bold);
            ui.keys = ui.title = null;
            view.draw(c, "Calculator", f[2], f[3], f[4], f[5], selected);
            c.finish();
            assert "Calculator".equals(ui.title) && "Select/More".equals(ui.keys);
            assert c.frame.getRGB(120, 27) == 0xff000000 && c.frame.getRGB(120, 28) != 0xff000000;
            List<String> expected = new ArrayList<>();
            if (!f[5].isEmpty()) expected.add("99=M: " + f[5]);
            for (int i = 0; i < 3; i++)
                if (!f[2+i].isEmpty()) expected.add((168 + i * 33) + "=" + f[2+i]);
            assert c.lines.equals(expected) : c.lines;
            assert c.frame.getRGB(4 + 34 * selected, 254) == ui.icon(58821).getRGB(0, 0);
            selections |= 1 << selected;
            for (String id : f[0].split(",")) {
                if (args.length > 1) {
                    int step = Integer.parseInt(id);
                    Path file = Paths.get(args[1], String.format(Locale.ROOT, "step-%03d.png", step));
                    worst = Math.max(worst, compare(c, ImageIO.read(file.toFile()), step));
                }
                frames++;
            }
        }
        assert frames == 33 && selections == 127;
        System.out.println("PASS calculator draw calls, status clipping, chrome labels and seven selections");
        if (args.length > 1) System.out.printf(Locale.ROOT,
                "PASS %d captures, 9026 exact opaque bank pixels each, max strip mean error %.3f, text bounds%n",
                frames, worst);
    }
}
