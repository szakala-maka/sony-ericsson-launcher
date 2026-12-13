package dev.k770.nativeui.media;

import android.graphics.Canvas;
import dev.k770.nativeui.SonyUi;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Collections;
import java.util.Locale;
import javax.imageio.ImageIO;
import static dev.k770.nativeui.media.MusicLibraryView.*;

public final class MusicLibraryTest {
    private final Path lcd;
    private final SonyUi ui;
    private final MusicLibraryView view;
    private int frames;

    private MusicLibraryTest(Path root, Path lcd) throws Exception {
        this.lcd = lcd;
        ui = new SonyUi(root);
        view = new MusicLibraryView(ui);
    }

    private BufferedImage original(int step) throws Exception {
        return ImageIO.read(lcd.resolve(String.format(Locale.ROOT, "step-%03d.png", step)).toFile());
    }

    private static int rgb565(int argb) {
        return ((argb >>> 19 & 31) * 255 / 31 << 16)
                | ((argb >>> 10 & 63) * 255 / 63 << 8) | ((argb >>> 3 & 31) * 255 / 31);
    }

    // Only non-text rectangles. The emulated LCD blends alpha at a different precision.
    private static void compare(Canvas c, BufferedImage lcd, int l, int t, int r, int b, double max) {
        long error = 0;
        for (int y = t; y < b; y++) for (int x = l; x < r; x++) {
            int got = rgb565(c.frame.getRGB(x, y)), want = lcd.getRGB(x, y);
            for (int shift = 0; shift <= 16; shift += 8)
                error += Math.abs(((got >>> shift) & 255) - ((want >>> shift) & 255));
        }
        double mean = error / (3.0 * (r - l) * (b - t));
        assert mean <= max : l + "," + t + " to " + r + "," + b + " mean " + mean;
    }

    // More and Sort by belong to the controller. Check only the exposed portion of the
    // underlying selection. Dimming changes the colors but preserves its dark silhouette.
    private void underPopup(Canvas c, int step, int x) throws Exception {
        BufferedImage lcd = original(step);
        for (int y = 64; y < 145; y++) {
            assert ((lcd.getRGB(x, y) & 255) < 160) == ((c.frame.getRGB(x, y) & 255) < 160)
                    : step + " selection at " + y;
        }
    }

    private void check(int step, String title, int[] icons, int selected, String left,
                       String right, String... rows) throws Exception {
        Canvas c = new Canvas();
        view.draw(c, title, Arrays.asList(rows), icons, selected, left, right);
        c.finish();
        assert ui.keys.equals(left + "/" + right);
        assert c.frame.getRGB(100, 27) == 0xff000000 && c.frame.getRGB(100, 290) == 0xff000000;
        boolean root = icons == ROOT_ICONS;
        int titleX = icons == null || root ? 120 : 31;
        assert c.lines.get(0).equals(titleX + "/52/22/ff181818/" + title);
        assert c.lines.size() == rows.length + 1;
        BufferedImage lcd = original(step);
        if (titleX == 31) compare(c, lcd, 4, 34, 29, 59, 2);
        compare(c, lcd, 188, 28, 240, 64, 0);
        for (int i = 0; i < rows.length; i++) {
            int x = !root ? 4 : i == 0 ? 31 : 41;
            int y = 64 + i * 31;
            String ink = i == selected ? "ffffffff" : "ff292929";
            assert c.lines.get(i + 1).equals(x + "/" + (y + 24) + "/25/" + ink + "/" + rows[i]);
            if (root) compare(c, lcd, 0, y + 3, x - 1, y + 29, 2);
            if (step == 80) compare(c, lcd, 195, 66, 227, 94, 1);
        }
        // The right edge of the highlight is semi-transparent.
        compare(c, lcd, 188, 64, 229, 290, step == 80 ? 0.1 : 0);
        compare(c, lcd, 229, 64, 231, 290, 1);
        compare(c, lcd, 231, 64, 240, 290, 0);
        compare(c, lcd, 0, 65 + rows.length * 31, 240, 290, 0);
        if (step == 70) underPopup(c, 71, 220);
        if (step == 74) underPopup(c, 75, 220);
        if (step == 88) underPopup(c, 90, 2);
        frames++;
    }

    private void library() throws Exception {
        String[] root = {"Sony Ericsson", "Now playing", "Artists", "Tracks", "Playlists"};
        for (int[] pair : new int[][] {{69,1}, {77,2}, {79,3}, {105,4}, {106,1}})
            check(pair[0], "Music player", ROOT_ICONS, pair[1], "Open", "", root);
        for (int step : new int[]{70, 72})
            check(step, "Artists", new int[]{ARTIST}, 1, "Open", "More", "All", "Unknown artist");
        check(73, "Unknown artist", new int[]{ALBUM}, 1, "Open", "More", "All", "Unknown album");
        check(74, "Unknown album", new int[]{TRACK}, 0, "Play", "More", "Wonderful alarm");
        check(78, "Tracks", new int[]{TRACK}, 0, "Play", "More", "Wonderful alarm");
        check(80, "Playlists", new int[]{PLAYLIST}, 0, "Add", "More", "New playlist");
        check(88, "My playlist", null, 0, "Play", "More", "Wonderful alarm", "Climb message");

        Canvas c = new Canvas();
        view.draw(c, "Tracks", Collections.nCopies(100, "Song"), new int[]{0}, 99, "Play", "More");
        c.finish();
        assert c.lines.size() == 8 && c.lines.get(7).equals("4/274/25/ffffffff/Song");
        assert c.frame.getRGB(234, 288) == ui.color("Scrollbar_slider");
        c = new Canvas();
        view.draw(c, "Empty", Collections.emptyList(), null, -1, "", "");
        c.finish();
        assert c.lines.size() == 1;
    }

    private void information() throws Exception {
        MediaItem stock = new MediaItem(null, "Wonderful alarm", "", "", 16254, 0,
                67392, -1, "m4a", "Phone memory");
        Canvas c = new Canvas();
        c.drawBitmap(ui.background, 0, 0, null);
        view.info(c, stock, -1);
        c.finish();
        assert ui.keys.equals("OK/");
        assert c.lines.get(0).equals("120/52/22/ff400040/Information");
        String[] expected = {"Name: Wonderful", "alarm", "File size: 65 KB", "Length: 00:16",
                "File type: m4a", "Location: Phone", "memory"};
        for (int i = 0; i < expected.length; i++)
            assert c.lines.get(i + 1).equals("9/" + (90 + i * 24) + "/22/ff000000/" + expected[i]) : c.lines;
        BufferedImage lcd = original(76);
        compare(c, lcd, 6, 69, 231, 70, 5);
        compare(c, lcd, 6, 70, 9, 283, 5);
        compare(c, lcd, 214, 70, 221, 283, 5);
        compare(c, lcd, 230, 70, 232, 284, 5);
        compare(c, lcd, 7, 283, 231, 285, 5);
        // Short sheets leave translucent white as the last fill. Returning to the browser must
        // draw the bank images at full opacity, including when a playlist already exists.
        c = new Canvas();
        view.info(c, new MediaItem(null, "Track", "A", "B", 5000, 0), 0);
        view.draw(c, "Playlists", Arrays.asList("New playlist", "My playlis"),
                new int[]{PLAYLIST}, 1, "Open", "More");
        c.finish();
        underPopup(c, 103, 226);
        BufferedImage more = original(103);
        int dark = 0;
        for (int y = 70; y < 92; y++) for (int x = 201; x < 222; x++) {
            if ((c.frame.getRGB(x, y) & 255) < 50) {
                assert (more.getRGB(x, y) & 255) < 145;
                dark++;
            }
        }
        assert dark >= 97 : "missing playlist icon";
        MediaItem longTrack = new MediaItem(null, "A long track title with several words", "Artist", "Record",
                125000, 0, 1024, 0, "mp3", "Android");
        c = new Canvas();
        view.info(c, longTrack, Integer.MAX_VALUE);
        c.finish();
        assert c.lines.size() == 10 && c.lines.get(9).endsWith("/Album: Record") : c.lines;
        assert c.frame.getRGB(225, 280) == ui.color("Scrollbar_slider");
    }

    public static void main(String[] args) throws Exception {
        MusicLibraryTest test = new MusicLibraryTest(Paths.get(args[0]), Paths.get(args[1]));
        test.library();
        test.information();
        System.out.println("PASS " + test.frames + " original music list LCDs, Information panel, metadata and scrolling");
    }
}
