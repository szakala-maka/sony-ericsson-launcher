package dev.k770.nativeui.messages;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import dev.k770.nativeui.NativeArtwork;
import dev.k770.nativeui.NativeChrome;
import dev.k770.nativeui.SonyUi;
import java.awt.Font;
import java.awt.font.FontRenderContext;
import java.awt.image.BufferedImage;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import javax.imageio.ImageIO;

public final class MessageToneViewTest {
    private static final List<String> VISIBLE = Arrays.asList("Click", "Message alert 1",
            "Message alert 2", "Message alert 3", "Message alert 4", "Message alert 5", "Message alert 6");

    public static void main(String[] args) throws Exception {
        NativeArtwork art = new NativeArtwork(Paths.get(args[0]));
        MessageToneView view = new MessageToneView(new SonyUi(null, art, new NativeChrome(), null, null, null));
        Font regular = Font.createFont(Font.TRUETYPE_FONT, Paths.get(args[0],
                "fs/tpa/preset/system/fonts/Sans-Serif_Europe_Reg.ttf").toFile()).deriveFont(25f);
        FontRenderContext metrics = new FontRenderContext(null, true, true);
        for (String tone : VISIBLE) assert regular.getStringBounds(tone, metrics).getWidth() <= 184 : tone;

        List<String> tones = new ArrayList<>(VISIBLE);
        tones.addAll(Arrays.asList("Android A", "Android B"));
        Canvas c = new Canvas();
        view.draw(c, "Message alert", tones, 1, 1, "Select", "Play");
        assert c.title.equals("Message alert") && c.left.equals("Select") && c.right.equals("Play");
        checkRows(c, VISIBLE, 95, 1);
        assert c.rects.equals(Arrays.asList("231,64,240,290", "232,65,239,239"));
        if (args.length > 1) compareOriginal(ImageIO.read(Paths.get(args[1]).toFile()), c);

        // The playing row, installed tone and first visible index can all differ.
        c = new Canvas();
        view.draw(c, "Alertă mesaj", tones, 7, 1, "Selectare", "Oprire");
        assert c.title.equals("Alertă mesaj") && c.left.equals("Selectare") && c.right.equals("Oprire");
        checkRows(c, tones.subList(1, 8), 250, 0);
        assert c.rects.equals(Arrays.asList("231,64,240,290", "232,90,239,264"));
        c = new Canvas();
        view.draw(c, "Alert", tones, 8, 7, "Select", "Play");
        checkRows(c, tones.subList(2, 9), 250, 5);
        assert c.rects.equals(Arrays.asList("231,64,240,290", "232,115,239,289"));
        c = new Canvas();
        view.draw(c, "Alert", tones, 0, 8, "Select", "Play");
        checkRows(c, VISIBLE, 64, -1);
        c = new Canvas();
        view.draw(c, "Alert", VISIBLE, 6, -1, "Select", "");
        checkRows(c, VISIBLE, 250, -1);
        assert c.rects.isEmpty() && c.right.isEmpty();

        List<String> shortList = Arrays.asList("Unu", "Doi", "Trei");
        c = new Canvas();
        view.draw(c, "Alertă", shortList, 0, 2, "Selectare", "Redare");
        checkRows(c, shortList, 64, 2);
        assert c.rects.equals(Arrays.asList("57,173,175,174"));
        System.out.println("PASS localized rows and keys, selection, preview, scrolling and divider");
    }

    private static void checkRows(Canvas c, List<String> rows, int highlight, int dot) {
        assert c.depth == 0 && c.highlight == highlight && c.labels.equals(rows);
        assert c.icons.size() == rows.size();
        for (int i = 0; i < rows.size(); i++) assert c.icons.get(i).id == (i == dot ? 58914 : 60983);
    }

    private static void compareOriginal(BufferedImage lcd, Canvas c) {
        assert lcd.getWidth() == 240 && lcd.getHeight() == 320;
        int samples = 0;
        for (int row = 0; row < c.icons.size(); row++) {
            Bitmap icon = c.icons.get(row);
            int before = samples;
            for (int i = 0; i < icon.pixels.length; i++) {
                int p = icon.pixels[i];
                if ((p >>> 24) != 255) continue;
                // NativeArtwork's LCD channel order followed by RGB565 quantization.
                int r = (p & 255) / 8 * 255 / 31;
                int g = ((p >>> 8) & 255) / 4 * 255 / 63;
                int b = ((p >>> 16) & 255) / 8 * 255 / 31;
                int x = 4 + i % icon.w, y = 68 + row * 31 + i / icon.w;
                assert lcd.getRGB(x, y) == (0xff000000 | r << 16 | g << 8 | b) : icon.id + " at " + x + "," + y;
                samples++;
            }
            assert samples > before;
        }
        // Sample the top of the selected bar away from the radio and the glyphs.
        int top = c.highlight;
        for (int x = 24; x < 231; x++) {
            assert (red(lcd, x, top) < 120) == (x < 215);
        }
        assert red(lcd, 15, top + 3) < 50 && red(lcd, 14, top + 3) > 140;
        assert red(lcd, 205, top + 31) > 190 && red(lcd, 205, top + 32) < 180;
        for (int y = 279; y < 290; y++) {
            for (int x = 57; x < 175; x++) assert lcd.getRGB(x, y) != 0xffffffff;
        }
        // Original scroll offset is evidence only. Android's first seven rows start at index zero.
        for (int y = 64; y < 290; y++) {
            assert (lcd.getRGB(235, y) == 0xffd5d6d5) == (y >= 91 && y <= 261);
        }
        assert lcd.getRGB(235, 90) == 0xffeeeeee && lcd.getRGB(235, 262) == 0xff949594;
        System.out.println("PASS original LCD, seven placements, " + samples
                + " opaque icon pixels, highlight edges and original thumb bounds");
    }

    private static int red(BufferedImage image, int x, int y) {
        return (image.getRGB(x, y) >>> 16) & 255;
    }
}
