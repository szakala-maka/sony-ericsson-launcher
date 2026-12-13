package dev.k770.nativeui.media;

import android.graphics.Canvas;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public final class TrackIdViewTest {
    private final SonyUi ui;
    private final TrackIdView view;

    private TrackIdViewTest(String sony) throws Exception {
        ui = new SonyUi(Paths.get(sony));
        view = new TrackIdView(ui);
    }

    private void finish(Canvas c, String keys) throws IOException {
        c.finish();
        assert ui.heading.equals(ui.slot(3770)) : ui.heading;
        assert c.keys.equals(keys) : c.keys;
        assert c.icons.size() == 1;
    }

    private void sample(int ms, int peak, int expectedTime, int lit) throws IOException {
        Canvas c = new Canvas();
        view.sampling(c, ms, peak);
        finish(c, "/" + ui.slot(2166));
        assert c.icons.get(0) == 62208;
        assert ui.progress == expectedTime && ui.total == 6000;
        assert c.text.get(c.text.size() - 1).equals("0:0" + expectedTime / 1000 + " / 0:06");
        String status = TrackIdLabels.text(ui, "Sampling music. Please wait.");
        assert String.join(" ", c.text).startsWith(status.replace('\n', ' ')) : c.text;
        for (int i = 0; i < 20; i++) {
            int x = 31 + 9 * i;
            assert c.lcd.getRGB(x, 245) == ui.color(i < lit ? "Progress_bar_slider" : "Progress_bar_fill");
            assert c.lcd.getRGB(x + 7, 245) == 0xff000000;
        }
    }

    private void languages() throws IOException {
        for (String tag : new String[]{"ar", "az", "ru", "tr", "uk", "en"}) {
            ui.locale(tag);
            Canvas c = new Canvas();
            view.home(c);
            finish(c, ui.slot(7230) + "/" + ui.slot(2209));
            if (tag.equals("en")) assert c.icons.get(0) == 62208;
            String intro = ui.slot(7222) + " " + ui.slot(7223);
            assert String.join(" ", c.text).equals(intro.replace('\n', ' ')
                    + " Local matches only Down: Local options") : tag + c.text;
            sample(3000, 8192, 3000, 10);
            c = new Canvas();
            view.working(c, "Searching", 1, 3, "Demo");
            finish(c, "/" + ui.slot(2166));
            assert String.join(" ", c.text).equals(ui.slot(257).replace('\n', ' ') + " Demo 1 / 3") : tag + c.text;
            assert ui.progress == 1 && ui.total == 3;
            c = new Canvas();
            view.result(c, "Track", "Artist", "Album", "Demo", 0);
            finish(c, ui.slot(4194) + "/" + ui.slot(2976));
            assert c.icons.get(0) == 62207;
            assert c.text.get(0).equals(ui.slot(4232) + ": Track") : c.text;
        }
    }

    private void progress() throws IOException {
        sample(-1, -1, 0, 0);
        sample(5999, 32768, 5999, 20);
        sample(Integer.MAX_VALUE, Integer.MAX_VALUE, 6000, 20);
        for (int total : new int[]{-1, 0, 20, Integer.MAX_VALUE}) {
            Canvas c = new Canvas();
            String file = String.join("", Collections.nCopies(64, "Wide"));
            view.working(c, "Searching", Integer.MAX_VALUE, total, file);
            finish(c, "/Cancel");
            assert c.text.get(6).endsWith("...");
            assert ui.total == (total > 0 ? total : -1) && ui.progress == ui.total;
        }
        Canvas c = new Canvas();
        view.working(c, null, -7, 42, null);
        finish(c, "/Cancel");
        assert c.text.equals(Arrays.asList("Please wait", "0 / 42")) && ui.progress == 0;
    }

    private void results() throws IOException {
        String title = "A song with a title that occupies a few lines";
        String artist = "A very long artist name shared by a few performers";
        String album = "A similarly long album title for scrolling";
        String caption = "Local match\nlast line";
        List<String> lines = ui.wrap("Title: " + title + "\nArtist: " + artist
                + "\nAlbum: " + album + "\n" + caption, 20, 220);
        int last = view.maxScroll(title, artist, album, caption);
        assert last == lines.size() - 8 && last > 0;
        for (int scroll : new int[]{Integer.MIN_VALUE, 1, last, Integer.MAX_VALUE}) {
            Canvas c = new Canvas();
            view.result(c, title, artist, album, caption, scroll);
            finish(c, "Play/Back");
            int first = Math.max(0, Math.min(scroll, last));
            assert c.text.equals(lines.subList(first, first + 8)) : c.text;
            int slider = ui.color("Scrollbar_slider");
            assert (c.lcd.getRGB(232, 98) == slider) == (first == 0);
            assert (c.lcd.getRGB(232, 281) == slider) == (first == last);
        }
        Canvas c = new Canvas();
        view.result(c, "Demo", null, "", null, 99);
        finish(c, "Play/Back");
        assert view.maxScroll("Demo", null, "", null) == 0;
        assert String.join(" ", c.text).equals("Title: Demo Artist: Unknown artist Album: Unknown album");
        assert c.lcd.getRGB(232, 98) == 0xff000000;
    }

    private void missingArt() throws IOException {
        ui.failIcon = true;
        Canvas c = new Canvas();
        try {
            view.home(c);
            throw new AssertionError("Missing art was ignored");
        } catch (IOException expected) {
            c.finish();
            assert c.keys == null;
        }
    }

    public static void main(String[] args) throws Exception {
        TrackIdViewTest test = new TrackIdViewTest(args[0]);
        test.languages();
        test.progress();
        test.results();
        test.missingArt();
        System.out.println("PASS TrackID artwork, six locales, peak, elapsed, progress, result scrolling and clips");
    }
}
