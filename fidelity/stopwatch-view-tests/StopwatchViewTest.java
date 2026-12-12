import android.graphics.Canvas;
import dev.k770.nativeui.OriginalIcon;
import dev.k770.nativeui.SonyUi;
import dev.k770.nativeui.organizer.OrganizerData;
import dev.k770.nativeui.organizer.StopwatchView;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Locale;
import java.util.Objects;
import javax.imageio.ImageIO;

public final class StopwatchViewTest {
    private static Path frames;
    private static StopwatchView view;
    private static final OrganizerData.State state = new OrganizerData.State();
    private static final String RUN = "Stop/New lap", PAUSE = "Restart/Reset", IDLE = "Start/";
    private static int checked;

    private static BufferedImage frame(int step) throws Exception {
        return ImageIO.read(frames.resolve(String.format(Locale.ROOT, "step-%03d.png", step)).toFile());
    }

    private static int opaque(Canvas c, BufferedImage original, int x0, int y0, int x1, int y1) {
        int count = 0;
        for (int y = y0; y < y1; y++) for (int x = x0; x < x1; x++) {
            if (c.pixels[y][x] >>> 24 != 255) continue;
            assert c.pixels[y][x] == original.getRGB(x, y) : "bank pixel " + x + "," + y;
            count++;
        }
        return count;
    }

    private static Canvas render(long now, int selected) throws Exception {
        Canvas c = new Canvas();
        view.draw(c, "Stopwatch", state, now, selected);
        assert c.background && "Stopwatch".equals(c.title);
        return c;
    }

    // The narrow strip just left of the Organizer scrollbar is clear wallpaper
    // in 091. Compare the panel over it within one LCD quantization step.
    private static void panel(Canvas c, BufferedImage original) throws Exception {
        BufferedImage background = frame(91);
        for (int y = 130; y <= 274; y++) for (int x = 215; x <= 229; x++) {
            int p = c.pixels[y][x], a = p >>> 24;
            for (int shift = 0; shift <= 16; shift += 8) {
                int bg = background.getRGB(x, y) >>> shift & 255;
                int mixed = (bg * (255 - a) + (p >>> shift & 255) * a + 127) / 255;
                int bits = shift == 8 ? 6 : 5;
                int lcd = (mixed >> (8 - bits)) * 255 / ((1 << bits) - 1);
                int actual = original.getRGB(x, y) >>> shift & 255;
                assert Math.abs(lcd - actual) <= (bits == 6 ? 5 : 9) : "panel " + x + "," + y;
            }
        }
        assert c.pixels[130][10] == c.pixels[130][228] && c.pixels[274][10] == 0;
        assert c.pixels[272][11] == c.pixels[272][227];
    }

    private static void check(int step, long now, int selected, String upper, String lower,
                              String keys) throws Exception {
        state.watchRunning = RUN.equals(keys);
        Canvas c = render(now, selected);
        assert keys.equals(c.keys) : step + " " + c.keys;
        assert upper.equals(c.upper) && Objects.equals(lower, c.lower) : step + " " + c.upper + "/" + c.lower;
        assert c.tabs.size() == state.laps.size() + 1;
        for (int i = 0; i < c.tabs.size(); i++) assert c.tabs.get(i).equals(Integer.toString(i + 1));
        BufferedImage original = frame(step);
        if (step == 78) panel(c, original);
        assert opaque(c, original, 4, 75, 114, 155) == 2969;
        // Ignore the glyph interiors, retaining all four edges of the selected tab.
        for (int y = 215; y <= 266; y++) for (int x = 17; x <= 221; x++) {
            if (y >= 220 && y < 230 && (x - 17) % 22 != 0 && (x - 17) % 22 != 21) continue;
            if (y > 237 && y < 266 && x > 17 && x < 221) continue;
            assert (original.getRGB(x, y) == 0xff000000) == (c.pixels[y][x] == 0xff000000)
                    : "step " + step + " outline " + x + "," + y;
        }
        checked++;
    }

    public static void main(String[] args) throws Exception {
        Path assets = Paths.get(args[0]);
        frames = Paths.get(args[1]);
        SonyUi ui = new SonyUi(assets);
        view = new StopwatchView(ui);
        // Milliseconds within each displayed tenth are illustrative.
        check(78, 0, 0, "00:00.0", null, IDLE);
        check(79, 1250, 0, "00:01.2", null, RUN);
        state.laps.add(1300L);
        check(80, 2550, 1, "00:02.5", "00:01.2", RUN);
        state.laps.add(2600L);
        check(81, 3850, 2, "00:03.8", "00:01.2", RUN);
        state.laps.add(3930L);
        check(82, 5150, 3, "00:05.1", "00:01.2", RUN);
        check(83, 5250, 3, "00:05.2", "00:01.3", PAUSE);
        check(84, 5250, 2, "00:03.9", "00:01.3", PAUSE);
        check(85, 5250, 1, "00:02.6", "00:01.3", PAUSE);
        check(86, 5250, 0, "00:01.3", "00:01.3", PAUSE);
        check(87, 6450, 3, "00:06.4", "00:02.5", RUN);
        check(88, 6610, 3, "00:06.6", "00:02.6", PAUSE);
        check(89, 7810, 3, "00:07.8", "00:03.8", RUN);
        assert ui.slot(2168).equals("Stopwatch:\nContinue\ncounting?");
        Canvas status = new Canvas();
        status.drawBitmap(OriginalIcon.decode(Files.readAllBytes(assets.resolve("bank/62232.icn"))), 60, 2, null);
        for (int step : new int[]{91, 92}) assert opaque(status, frame(step), 60, 2, 84, 28) == 275;
        check(93, 16700, 3, "00:16.7", "00:12.7", RUN);
        state.laps.clear();
        check(97, 0, 0, "00:00.0", null, IDLE);
        check(98, 1250, 0, "00:01.2", null, RUN);
        state.laps.add(1300L);
        check(99, 2550, 1, "00:02.5", "00:01.2", RUN);
        state.laps.add(2600L);
        check(100, 3850, 2, "00:03.8", "00:01.2", RUN);
        check(101, 3950, 2, "00:03.9", "00:01.3", PAUSE);
        state.laps.clear();
        check(102, 0, 0, "00:00.0", null, IDLE);

        assert render(59999, 0).upper.equals("00:59.9");
        assert render(60000, 0).upper.equals("01:00.0");
        assert render(3600000, 0).upper.equals("60:00.0");
        for (long i = 1; i <= 1000; i++) state.laps.add(i * 1000);
        Canvas last = render(1002500, 1234);
        assert last.tabs.size() == 9 && last.tabs.get(8).equals("1001") && last.lower.equals("00:02.5");
        assert render(1002500, -1).tabs.subList(0, 2).equals(Arrays.asList("1", "2"));
        assert render(0, 1000).lower.equals("00:00.0");
        System.out.println(checked + " stopwatch frames, 2 status icons, language and boundary cases passed");
    }
}
