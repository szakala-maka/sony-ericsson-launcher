package dev.k770.nativeui.tips;

import dev.k770.nativeui.OriginalIcon;
import dev.k770.nativeui.OriginalLanguage;
import dev.k770.nativeui.SonyApp;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import javax.imageio.ImageIO;

public final class TipsTest {
    private static void check(boolean ok, String detail) {
        if (!ok) throw new AssertionError(detail);
    }

    // Same channel swap as NativeArtwork. Compare opaque pixels within RGB565 rounding.
    private static void match(Path assets, int id, BufferedImage image, int x, int y) throws Exception {
        OriginalIcon icon = OriginalIcon.decode(Files.readAllBytes(assets.resolve("bank/" + id + ".icn")));
        int[] pixels = icon.copyArgb();
        int count = 0;
        long error = 0;
        for (int i = 0; i < pixels.length; i++) {
            int p = pixels[i], row = y + i / icon.width;
            if (row >= 290 || p >>> 24 != 255) continue;
            int q = image.getRGB(x + i % icon.width, row);
            for (int shift = 0; shift <= 16; shift += 8) {
                error += Math.abs(((p >>> shift) & 255) - ((q >>> (16 - shift)) & 255));
                count++;
            }
        }
        check(count > 10 && error < 2L * count, "icon mismatch " + id);
    }

    public static void main(String[] args) throws Exception {
        Path assets = Paths.get(args[0]), frames = Paths.get(args[1]);
        OriginalLanguage language = OriginalLanguage.parse(Files.readAllBytes(
                assets.resolve("fs/tpa/preset/system/language/en.lng")));
        String[] titles = {"Contacts direct", "Speed dial", "Mute microphone", "Mute incoming call",
                "Silent mode", "Access voicemail", "Turning T9 on/off", "Shortcuts", "Camera quick keys"};
        int[] counts = {5, 7, 9, 4, 5, 3, 9, 10, 13};
        TipsBook book = new TipsBook();
        for (int i = 0; i < titles.length; i++) {
            TipsBook.Page page = book.page();
            check(book.index() == i && book.scroll() == 0, "page reset");
            check(language.slot(page.title).text.equals(titles[i]), "heading " + i);
            List<String> lines = page.lines(language);
            check(lines.size() == counts[i], "lines " + i);
            String name = i == 0 ? "078-tips-start.png" : "0" + (78+i) + "-tips-page" + (i+1) + ".png";
            BufferedImage image = ImageIO.read(frames.resolve(name).toFile());
            match(assets, book.progressIcon(), image, 0, 2);
            if (i == 7) check(lines.get(9).equals("edit."), "Shortcuts continuation");
            if (i == 8) {
                for (int k = 0; k < 3; k++) match(assets, page.paragraphs[k].icon, image, 1, 88 + 96*k);
                check(lines.get(8).equals("Adjust brightness with"), "camera line 9");
                check(lines.get(12).equals("the volume buttons."), "camera continuation");
                OriginalIcon.decode(Files.readAllBytes(assets.resolve("bank/" + page.paragraphs[3].icon + ".icn")));
            }
            for (int n = 0; n < 8; n++) book.key(SonyApp.DOWN, n);
            int limit = Math.max(0, counts[i] - 9);
            check(book.scroll() == limit, "lower bound");
            book.key(SonyApp.UP, 0);
            check(book.scroll() == Math.max(0, limit - 1), "up");
            book.restore(i, Integer.MAX_VALUE);
            check(book.scroll() == limit, "restore");
            check(!book.key(SonyApp.LSK, 1) && book.index() == i, "held Continue");
            check(book.key(SonyApp.RSK, 0) == (i < 8), "early Exit");
            check(book.key(SonyApp.LSK, 0) == (i == 8), "Continue and final Exit");
        }
        book.restore(-1, -1);
        check(book.index() == 0 && book.scroll() == 0 && book.key(SonyApp.BACK, 0), "reset and Back");
        System.out.println("PASS Tips: 9 LNG pages, 9 original strips, 3 visible camera icons, scrolling and exit");
    }
}
