package dev.k770.nativeui.organizer;

import dev.k770.nativeui.OriginalIcon;
import dev.k770.nativeui.OriginalLanguage;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.List;
import javax.imageio.ImageIO;

public final class NotesViewTest {
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private static void wraps(String text, int width, String... expected) {
        List<String> lines = NotesViewLayout.wrap(text, (a, b) -> Math.min(width, b - a));
        check(lines.equals(Arrays.asList(expected)), "Unexpected lines " + lines);
    }

    private static void pin(OriginalIcon icon, Path file) throws Exception {
        BufferedImage frame = ImageIO.read(file.toFile());
        int[] pixels = icon.copyArgb();
        int opaque = 0;
        for (int i = 0; i < pixels.length; i++) {
            int p = pixels[i];
            if ((p >>> 24) != 255) continue;
            // The original LCD reads the icon channels in BGR order and quantizes to RGB565.
            int r = (p & 255) / 8 * 255 / 31;
            int g = (p >>> 8 & 255) / 4 * 255 / 63;
            int b = (p >>> 16 & 255) / 8 * 255 / 31;
            int actual = frame.getRGB(4 + i % icon.width, 99 + i / icon.width);
            check((actual & 0xffffff) == (r << 16 | g << 8 | b), "Pin mismatch at " + i);
            opaque++;
        }
        check(opaque == 188, "Pin mask changed");
        System.out.println("PASS all 188 opaque pin pixels at (4,99)");
    }

    public static void main(String[] args) throws Exception {
        wraps("", 4, "");
        wraps("abc defghi", 4, "abc", "defg", "hi");
        wraps("one two", 3, "one", "two");
        wraps("a\r\nb\nc\u2029\u2029", 5, "a", "b", "c", "", "");
        wraps("a\ud83d\ude42b", 2, "a", "\ud83d\ude42", "b");
        wraps("\ud83d\ude42", 1, "\ud83d\ude42");
        wraps("abc", 0, "a", "b", "c");
        check(NotesViewLayout.preview("First\u2029Second").equals("First"), "Preview");
        Path assets = Paths.get(args[0]);
        OriginalLanguage en = OriginalLanguage.parse(Files.readAllBytes(
                assets.resolve("fs/tpa/preset/system/language/en.lng")));
        int[] slots = {313, 2232, 2243, 3679, 5119, 5122, 5127, 5128, 5132};
        String[] english = {"Add", "More", "OK", "Notes", "Hide in standby",
                "New note", "Note", "Show in standby", "View"};
        for (int i = 0; i < slots.length; i++)
            check(en.slot(slots[i]).text.equals(english[i]), "Slot " + slots[i]);
        OriginalIcon icon = OriginalIcon.decode(Files.readAllBytes(assets.resolve("bank/60880.icn")));
        check(icon.width == 25 && icon.height == 25, "Original pin bounds");
        System.out.println("PASS wrapping, preview, compressed English slots and pin decode");
        if (args.length > 1) pin(icon, Paths.get(args[1]));
    }
}
