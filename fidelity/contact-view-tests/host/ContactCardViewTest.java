package dev.k770.nativeui.phone;

import android.graphics.Canvas;
import dev.k770.nativeui.SonyUi;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import javax.imageio.ImageIO;

public final class ContactCardViewTest {
    private final SonyUi ui;
    private final ContactCardView view;
    private final Path references;
    private int frames, checkedIcons;

    private ContactCardViewTest(String[] args) throws Exception {
        ui = new SonyUi(Paths.get(args[0]));
        view = new ContactCardView(ui);
        references = args.length == 2 ? Paths.get(args[1]) : null;
    }

    private Canvas frame() throws Exception { return new Canvas(ui.themeImage("Background_image")); }

    private static int lcd565(int rgb) {
        return 0xff000000 | ((rgb >> 19 & 31) * 255 / 31 << 16)
                | ((rgb >> 10 & 63) * 255 / 63 << 8) | ((rgb >> 3 & 31) * 255 / 31);
    }

    private void compare(Canvas c, int step, int... icons) throws Exception {
        BufferedImage ref = null;
        if (references != null) {
            String dir = step < 100 ? "pim-deep-01" : "pim-followup-01";
            String file = String.format(Locale.ROOT, "step-%03d.png", step);
            ref = ImageIO.read(references.resolve(dir).resolve(file).toFile());
            long error = 0;
            int samples = 0;
            for (int y = 28; y < 290; y++) for (int x = 0; x < 240; x++) {
                // The controller owns the picture. Step 951 has the same picture as 950
                // after the inactive tabs and lower rows have finished animating.
                if (step == 951 && x >= 169 && x < 224 && y >= 103 && y < 148) continue;
                samples += 3;
                int a = lcd565(c.lcd.getRGB(x, y)), b = ref.getRGB(x, y);
                for (int shift = 0; shift <= 16; shift += 8)
                    error += Math.abs((a >> shift & 255) - (b >> shift & 255));
            }
            double mae = (double) error / samples;
            System.out.printf(Locale.ROOT, "%s/%s body RGB MAE %.3f%n", dir, file, mae);
            assert mae < 5 : step;
        }
        for (int k = 0; k < icons.length; k += 3) {
            int id = icons[k], left = icons[k+1], top = icons[k+2];
            BufferedImage icon = ui.icon(id);
            int opaque = 0;
            for (int y = 0; y < icon.getHeight(); y++) for (int x = 0; x < icon.getWidth(); x++) {
                int p = icon.getRGB(x, y);
                if (p >>> 24 != 255) continue;
                opaque++;
                int px = left + x, py = top + y;
                assert c.lcd.getRGB(px, py) == p : "host " + step + "/" + id;
                if (ref != null) assert ref.getRGB(px, py) == lcd565(p) : "source " + step + "/" + id;
            }
            assert opaque > 50;
            checkedIcons++;
        }
        frames++;
    }

    private Canvas form(int tab, String title, int selected, String labels, String values, int... icons)
            throws Exception {
        Canvas c = frame();
        List<String> data = Arrays.asList(values.split("[|]", -1));
        String left = data.get(selected).isEmpty() ? "Add" : "Edit";
        view.form(c, title, tab, Arrays.asList(labels.split("[|]")), data, icons, selected, left, "Save");
        c.finish("keys " + left + " Save");
        return c;
    }

    private void run() throws Exception {
        String title = "New contact";
        Canvas c = form(0, title, 0, "Name:|New number:", "|", 60269, 0);
        assert !c.events.contains("image 4 127 25 25");
        compare(c, 772, 60270,2,30);
        c = form(0, title, 0, "Name:|New number:", "A|", 60269, 0);
        assert c.events.contains("image 18 96 194 58") && c.events.contains("rect 57 239 175 240");
        assert c.events.contains("Name: 4 120 25") && c.events.contains("A 32 145 22");
        compare(c, 779, 60270,2,30, 60277,98,30, 60248,146,30, 60261,194,30, 60269,4,127);
        c = form(0, title, 2, "Name:|Mobile:|New number:", "A|000|", 60269,60268,0);
        assert c.events.contains("image 18 210 194 58");
        compare(c, 799, 60268,4,184);
        c = form(0, "A", 0, "Name:|Mobile:|Work:|New number:", "A|000|001|", 60269,60268,60305,0);
        assert c.events.contains("rect 232 97 239 240");
        compare(c, 941, 60305,4,241);
        c = form(0, title, 3, "Name:|Mobile:|Work:|New number:", "A|000|001|", 60269,60268,60305,0);
        assert c.events.contains("rect 232 146 239 289");
        compare(c, 806, 60305,4,127);
        c = form(1, title, 0, "New email:|Web address:", "|", 0,60304);
        compare(c, 36, 60256,39,30);
        c = form(1, title, 2, "Email:|New email:|Web address:", "a||a", 60255,0,60304);
        compare(c, 43, 60256,39,30, 60255,4,127, 60304,4,241);
        c = form(2, "A", 0, "Picture|Ringtone|Voice command|Voice command",
                "||not recorded|not recorded", 0,0,60268,60305);
        assert c.events.contains("Voice command 4 248 25");
        compare(c, 943, 60276,87,30, 60268,4,253);
        c = form(2, "A", 0, "Picture|Ringtone|Voice command|Voice command",
                "Call.jpg||not recorded|not recorded", 0,0,60268,60305);
        assert c.events.contains("Call.jpg 4 142 22");
        compare(c, 951, 60276,87,30, 60268,4,253);
        String address = "Title:|Company:|Street:|City:|State:|Zip code:|Country:|Street:|City:|State:|Zip code:|Country:";
        int[] buildings = {60305,60305,60305,60305,60305,60305,60305,60259,60259,60259,60259,60259};
        c = form(3, title, 0, address, "A|||||||||||", buildings);
        assert c.events.contains("rect 232 97 239 143");
        compare(c, 819, 60247,135,30, 60271,2,30, 60257,50,30, 60305,4,100, 60305,4,157, 60305,4,214);
        c = form(3, title, 2, address, "A|A|A|||||||||", buildings);
        assert c.events.contains("Street: 32 177 25") && c.events.contains("image 18 153 194 58");
        compare(c, 831, 60305,4,157);
        c = form(3, title, 6, address, "A|A|A|A|A|000|A|||||", buildings);
        compare(c, 855, 60305,4,157, 60259,4,214);
        c = form(3, title, 10, address, "A|A|A|A|A|000|A|A|A|A|001|", buildings);
        assert c.events.contains("rect 232 243 239 289");
        compare(c, 879, 60259,4,100, 60259,4,157, 60259,4,214);
        c = form(3, title, 11, address, "A|A|A|A|A|000|A|A|A|A|001|A", buildings);
        assert c.events.contains("rect 57 239 175 240");
        compare(c, 885, 60259,4,100, 60259,4,157);
        c = form(4, title, 1, "Info:|Birthday:", "Be|02-Dec-26", 60265,60264);
        compare(c, 59, 60260,172,30, 60265,4,127, 60264,4,184);
        c = form(4, "A", 0, "Info:|Birthday:", "|02-Dec-26", 60265,60264);
        assert !c.events.contains("image 4 127 25 25");
        compare(c, 986, 60260,172,30);
        c = form(4, "A", 1, "Info:|Birthday:", "|", 60265,60264);
        assert !c.events.contains("image 4 184 25 25");
        compare(c, 1006, 60260,172,30);

        c = frame();
        view.reader(c, "A", Arrays.asList("000","001","A","A","A A A 000 A","A A A 001 A"),
                new int[]{60268,60305,60305,60305,60305,60259}, 0, "Call", "More");
        c.finish("keys Call More");
        assert c.events.contains("image 15 96 200 32") && c.events.contains("000 31 120 25");
        compare(c, 895, 60269,4,48, 60268,4,100, 60305,4,131, 60305,4,162, 60305,4,193,
                60305,4,224, 60259,4,255);
        c = frame();
        view.reader(c, "Name", Collections.nCopies(10, "Long address with spaces and extra text"),
                new int[10], 9, "Edit", "More");
        assert c.events.contains("image 15 251 200 32");
        c.finish("keys Edit More");
        c = frame();
        view.reader(c, "Name", Collections.emptyList(), new int[0], 0, "", "More");
        c.finish("keys  More");
        System.out.println("PASS " + frames + " fixtures, " + checkedIcons + " opaque icon masks"
                + (references == null ? " (host only)" : " (host + LCD)"));
    }

    public static void main(String[] args) throws Exception { new ContactCardViewTest(args).run(); }
}
