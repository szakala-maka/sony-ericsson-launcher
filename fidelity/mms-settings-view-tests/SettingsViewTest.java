package dev.k770.nativeui.mms;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import dev.k770.nativeui.NativeArtwork;
import dev.k770.nativeui.NativeChrome;
import dev.k770.nativeui.SonyUi;
import java.awt.Font;
import java.awt.font.FontRenderContext;
import java.awt.image.BufferedImage;
import java.nio.file.Paths;
import java.util.Arrays;
import javax.imageio.ImageIO;

public final class SettingsViewTest {
    private static final String[] AUTO = {"Always", "Ask in roaming", "Not in roaming", "Always ask", "Off"};
    private static final String[] ACCEPT = {"Advertisements", "Anonymous"};

    public static void main(String[] args) throws Exception {
        NativeArtwork art = new NativeArtwork(Paths.get(args[0]));
        MmsSettingsView view = new MmsSettingsView(new SonyUi(null, art, new NativeChrome(), null, null, null));
        Font regular = Font.createFont(Font.TRUETYPE_FONT, Paths.get(args[0],
                "fs/tpa/preset/system/fonts/Sans-Serif_Europe_Reg.ttf").toFile()).deriveFont(25f);
        FontRenderContext metrics = new FontRenderContext(null, true, true);
        int samples = 0;
        for (int step : new int[]{234, 235, 238, 239, 240, 241}) {
            boolean multi = step >= 238;
            String title = multi ? "Accept messages" : "Auto download";
            String[] rows = multi ? ACCEPT : AUTO;
            String left = multi ? (step < 240 ? "Unmark" : "Mark") : "Select";
            String right = multi ? "Save" : "";
            int checked = multi ? (step < 240 ? 3 : 2) : 0;
            Canvas c = new Canvas();
            view.draw(c, title, rows, 0, checked, multi, left, right);
            assert c.title.equals(title) && c.left.equals(left) && c.right.equals(right);
            assert c.depth == 0 && c.highlight == 64 && c.labels.equals(Arrays.asList(rows));
            assert c.icons.size() == rows.length;
            assert c.rects.equals(Arrays.asList(multi ? "57,142,175,143" : "57,235,175,236"));
            BufferedImage lcd = args.length == 1 ? null :
                    ImageIO.read(Paths.get(args[1], "step-" + step + ".png").toFile());
            for (int i = 0; i < rows.length; i++) {
                assert regular.getStringBounds(rows[i], metrics).getWidth() <= 200 : rows[i];
                Bitmap b = c.icons.get(i);
                assert b.id == (multi ? (step >= 240 && i == 0 ? 58912 : 58916) : (i == 0 ? 58914 : 60983));
                if (lcd != null) samples += compare(lcd, b, i);
            }
            if (lcd != null) {
                int y = multi ? 142 : 235;
                for (int x = 0; x < 240; x++)
                    assert (lcd.getRGB(x, y) == 0xffffffff) == (x >= 57 && x < 175);
            }
        }
        if (args.length > 1) System.out.println("PASS six LCDs, 18 icons, " + samples + " opaque pixels and six dividers");

        // Synthetic long picker keeps focus and stored choice independent when scrolling.
        String[] times = {"1", "2", "3", "4", "5", "6", "7", "8", "9"};
        Canvas c = new Canvas();
        view.draw(c, "Valabilitate", times, 8, 2, false, "Selectare", "Înapoi");
        assert c.title.equals("Valabilitate") && c.left.equals("Selectare") && c.right.equals("Înapoi");
        assert c.labels.equals(Arrays.asList(times).subList(2, 9)) && c.highlight == 250;
        assert c.rects.equals(Arrays.asList("231,64,240,290", "232,115,239,289"));
        assert c.icons.size() == 7 && c.icons.get(0).id == 58914 && c.icons.get(6).id == 60983;
        c = new Canvas();
        view.draw(c, "Validity period", times, 0, 8, false, "Select", "");
        assert c.labels.equals(Arrays.asList(times).subList(0, 7)) && c.highlight == 64;
        assert c.rects.get(1).equals("232,65,239,239");
        for (Bitmap icon : c.icons) assert icon.id == 60983;
        c = new Canvas();
        view.draw(c, "Accept messages", ACCEPT, 1, 1, true, "Mark", "Save");
        assert c.highlight == 95 && c.icons.get(0).id == 58916 && c.icons.get(1).id == 58912;
        System.out.println("PASS MMS radio, checkbox, localization, focus and seven-row scrolling");
    }

    private static int compare(BufferedImage lcd, Bitmap b, int row) {
        int count = 0;
        for (int i = 0; i < b.pixels.length; i++) {
            int p = b.pixels[i];
            if ((p >>> 24) != 255) continue;
            // NativeArtwork swaps red and blue. The firmware LCD quantizes to RGB565.
            int r = (p & 255) / 8 * 255 / 31;
            int g = ((p >>> 8) & 255) / 4 * 255 / 63;
            int blue = ((p >>> 16) & 255) / 8 * 255 / 31;
            int x = 4 + i % b.w, y = 68 + 31 * row + i / b.w;
            assert lcd.getRGB(x, y) == (0xff000000 | r << 16 | g << 8 | blue) : b.id + " at " + x + "," + y;
            count++;
        }
        assert count > 0;
        return count;
    }
}
