package dev.k770.nativeui.media;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import dev.k770.nativeui.SonyUi;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Locale;
import javax.imageio.ImageIO;

public final class NowPlayingTest {
    private final SonyUi ui;
    private final NowPlayingView view;
    private final Path references;

    private NowPlayingTest(String[] args) throws Exception {
        ui = new SonyUi(Paths.get(args[0]));
        view = new NowPlayingView(ui);
        references = args.length == 2 ? Paths.get(args[1]) : null;
    }

    private static int lcd565(int rgb) {
        return 0xff000000 | ((rgb >> 19 & 31) * 255 / 31 << 16)
                | ((rgb >> 10 & 63) * 255 / 63 << 8) | ((rgb >> 3 & 31) * 255 / 31);
    }

    private void checkIcon(BufferedImage original, Canvas c, int id, int x, int y) throws Exception {
        BufferedImage icon = ui.icon(id).image;
        int checked = 0;
        for (int j = 0; j < icon.getHeight(); j++) for (int i = 0; i < icon.getWidth(); i++) {
            int p = icon.getRGB(i, j);
            if ((p >>> 24) != 255) continue;
            assert c.lcd.getRGB(x + i, y + j) == p : "host " + id;
            if (original != null) assert original.getRGB(x + i, y + j) == lcd565(p) : "source " + id;
            checked++;
        }
        assert checked >= 50;
    }

    private void stopped(String folder, int step, int eq) throws Exception {
        boolean modes = step == 113;
        Canvas c = new Canvas();
        view.draw(c, "Wonderful alarm", "Unknown artist", "Unknown album", null, 0, 1, 0, 0,
                false, false, modes, modes ? 1 : 0, eq, "");
        c.finish();
        assert c.keys.equals("Play/More");
        assert c.text.equals(Arrays.asList("Wonderful alarm", "1/1", "00:00"));
        BufferedImage original = null;
        if (references != null) {
            String name = folder + "/step-" + step + ".png";
            original = ImageIO.read(references.resolve(name).toFile());
            int exact = 0, samples = 240 * 262;
            long total = 0;
            for (int y = 28; y < 290; y++) for (int x = 0; x < 240; x++) {
                int a = lcd565(c.lcd.getRGB(x, y)), b = original.getRGB(x, y);
                if (a == b) exact++;
                for (int shift = 0; shift <= 16; shift += 8)
                    total += Math.abs((a >> shift & 255) - (b >> shift & 255));
            }
            double mae = (double) total / (samples * 3);
            System.out.printf(Locale.ROOT, "%s body RGB MAE %.3f, exact %d/%d%n", name, mae, exact, samples);
            assert mae < 1 && exact > samples * 0.97 : name;
        }
        checkIcon(original, c, eq, 5, 32);
        checkIcon(original, c, 60485, 8, 268);
        if (modes) {
            checkIcon(original, c, 60473, 205, 32);
            checkIcon(original, c, 60475, 205, 56);
        }
    }

    private void dynamic() throws Exception {
        Canvas c = new Canvas();
        Bitmap cover = new Bitmap(0, 2, 1, new int[] {0xffff0000, 0xff0000ff});
        String title = "A deliberately long title spanning much more than the width of the display";
        view.draw(c, title, "Artist", "Album", cover, 2, 10, 65000, 130000,
                true, false, true, 2, true, "");
        c.finish();
        assert c.text.equals(Arrays.asList(title, "Artist", "Album", "3/10", "01:05"));
        assert c.keys.equals("Pause/More");
        assert c.icons.containsAll(Arrays.asList(60688, 60475, 60476, 60478));
        assert c.lcd.getRGB(72, 57) == 0xffff0000 && c.lcd.getRGB(167, 104) == 0xff0000ff;
        assert c.lcd.getRGB(71, 57) != 0xffff0000 && c.lcd.getRGB(167, 105) != 0xff0000ff;
        assert c.lcd.getRGB(135, 274) != 0xffffffff && c.lcd.getRGB(136, 274) == 0xffffffff;
        BufferedImage panel = ui.icon(60695).image;
        for (int y = 134; y < 164; y++) for (int x : new int[]{0, 3, 236, 239})
            assert c.lcd.getRGB(x, y) == panel.getRGB(x, y - 28);

        c = new Canvas();
        view.draw(c, "Track", "<unknown>", "", null, 1999, 2000, 5000000, 3600000,
                false, false, false, 0, false, "Error");
        c.finish();
        assert c.keys.equals("Play/More") && c.icons.contains(60477);
        assert c.text.equals(Arrays.asList("Track", "Error", "2000/2000", "60:00"));
        assert c.lcd.getRGB(220, 274) == c.lcd.getRGB(70, 274);

        c = new Canvas();
        view.draw(c, "Track", null, null, null, 0, 1, -100, 0, false, true, false, 0, false, "");
        c.finish();
        assert c.text.equals(Arrays.asList("Track", "Loading", "1/1", "00:00"));
        assert c.keys.equals("Play/More") && c.icons.contains(60485);

        c = new Canvas();
        view.draw(c, null, null, null, null, -1, 0, 11000, 0, false, false, false, 0, false, "");
        c.finish();
        assert c.text.equals(Arrays.asList("No tracks found", "00:00"));
        assert c.keys.equals("Play/More");
    }

    public static void main(String[] args) throws Exception {
        NowPlayingTest test = new NowPlayingTest(args);
        for (int step : new int[]{107, 113, 118, 122, 129, 134, 139})
            test.stopped("files-recovery-a", step, step == 122 ? 60688 : step == 129 ? 60689 : 60691);
        test.stopped("files-final-b", 176, 60693);
        test.stopped("files-final-b", 179, 60692);
        test.dynamic();
        System.out.println("PASS 9 stopped frames and 4 dynamic cases");
    }
}
