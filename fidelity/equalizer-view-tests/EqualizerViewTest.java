package dev.k770.nativeui.media;

import dev.k770.nativeui.OriginalIcon;
import dev.k770.nativeui.OriginalLanguage;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import javax.imageio.ImageIO;

/** Host evidence checks. No Android graphics calls or device connection. */
public final class EqualizerViewTest {
    private static Path assets, frames;
    private static int[] panel, well, fill;
    private static int panels;

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private static int[] icon(int id, int width, int height) throws IOException {
        OriginalIcon icon = OriginalIcon.decode(Files.readAllBytes(assets.resolve("bank/" + id + ".icn")));
        check(icon.width == width && icon.height == height, "Bank dimensions " + id);
        int[] pixels = icon.copyArgb();
        for (int i = 0; i < pixels.length; i++) {
            // Same BGR channel order as NativeArtwork, then the original LCD's RGB565 expansion.
            int p = pixels[i];
            int r = ((p >>> 3) & 31) * 255 / 31;
            int g = ((p >>> 10) & 63) * 255 / 63;
            int b = ((p >>> 19) & 31) * 255 / 31;
            pixels[i] = (p & 0xff000000) | (r << 16) | (g << 8) | b;
        }
        return pixels;
    }

    private static BufferedImage lcd(int step) throws IOException {
        String run = step >= 174 ? "files-final-b" : "files-recovery-a";
        BufferedImage frame = ImageIO.read(frames.resolve(run + "/step-" + step + ".png").toFile());
        check(frame.getWidth() == 240 && frame.getHeight() == 320, "LCD size " + step);
        return frame;
    }

    private static void equalizer(int step, int selection, int[] levels, int focus) throws IOException {
        BufferedImage frame = lcd(step);
        int[] expected = panel.clone();
        for (int i = 0; i < 5; i++) {
            int left = 48 + 30 * i;
            for (int y = 0; y < 113; y++)
                System.arraycopy(well, y * 24, expected, (9 + y) * 240 + left, 24);
            for (int segment = 0; segment < levels[i]; segment++) {
                for (int y = 105 - 7 * segment; y < 111 - 7 * segment; y++)
                    System.arraycopy(fill, y * 22, expected, (10 + y) * 240 + left + 1, 22);
            }
            if (i == focus) {
                for (int y = 8; y <= 122; y++) for (int x = left - 1; x <= left + 24; x++)
                    if (y == 8 || y == 122 || x == left - 1 || x == left + 24)
                        expected[y * 240 + x] = 0xffff0000;
            }
        }
        for (int i = 0; i < expected.length; i++) {
            int x = i % 240, y = 64 + i / 240;
            if (frame.getRGB(x, y) != expected[i])
                throw new AssertionError("Panel mismatch at step " + step + " x=" + x + " y=" + y);
        }
        int top = selection >= 2 ? 220 : 196;
        for (int y = 0; y < 69; y++) for (int x = 0; x < 7; x++) {
            int color = x == 6 || y == 68 ? 0xff949594 : x == 0 || y == 0 ? 0xffeeeeee : 0xffd5d6d5;
            check(frame.getRGB(232 + x, top + y) == color, "Slider " + step);
        }
        if (selection == 3) divider(frame, 273);
        panels++;
    }

    private static void divider(BufferedImage frame, int y) {
        for (int x = 0; x < 240; x++)
            check((frame.getRGB(x, y) == 0xffffffff) == (x >= 57 && x < 175), "Divider " + y);
    }

    private static void toggled(int from, int to, int top) throws IOException {
        BufferedImage a = lcd(from), b = lcd(to);
        int changed = 0;
        for (int y = 28; y < 320; y++) for (int x = 0; x < 240; x++) {
            if (a.getRGB(x, y) == b.getRGB(x, y)) continue;
            check(x >= 20 && x <= 33 && y >= top && y < top + 15, "Toggle region " + to);
            changed++;
        }
        check(changed == 86, "On/Off mask " + to);
        divider(b, to < 120 ? 207 : 150);
    }

    public static void main(String[] args) throws IOException {
        Path root = Paths.get(args[0]);
        assets = root.resolve("android-launcher/native-shell/src/main/assets/sony");
        frames = root.resolve("artifacts/native-offline-exhaustive");
        panel = icon(60465, 240, 131);
        well = icon(60466, 24, 113);
        fill = icon(60467, 22, 111);
        check(EqualizerView.MAX == 16, "Segment count");
        for (int i = 0; i < fill.length; i++)
            check((fill[i] >>> 24) == (i / 22 % 7 == 6 ? 0 : 255), "Strip alpha");
        int[] samples = {121, 125, 175, 126};
        for (int i = 0; i < samples.length; i++) {
            int[] levels = EqualizerView.preset(i);
            check(levels.length == 5, "Band count");
            equalizer(samples[i], i, levels, -1);
            levels[0] = 0;
            check(EqualizerView.preset(i)[0] != 0, "Preset alias " + i);
        }
        equalizer(177, 2, EqualizerView.preset(2), -1);
        equalizer(178, 3, EqualizerView.preset(3), -1);
        equalizer(127, 3, EqualizerView.preset(0), 0);
        int[] manual = {9, 7, 8, 8, 8};
        equalizer(128, 3, manual, 1);
        equalizer(132, 0, manual, 0);
        equalizer(133, 0, EqualizerView.preset(0), -1);
        toggled(110, 111, 98);
        toggled(111, 116, 155);
        toggled(137, 138, 98);
        toggled(142, 143, 98);

        OriginalLanguage en = OriginalLanguage.parse(Files.readAllBytes(
                assets.resolve("fs/tpa/preset/system/language/en.lng")));
        int[] ids = {4138, 4183, 4107, 4269, 4235, 4201, 4159, 4191, 4225, 4157, 4230};
        String[] names = {"Equalizer", "Normal", "Bass", "Voice", "Treble boost", "Preset",
                "Manual", "Play mode", "Shuffle", "Loop", "Stereo widening"};
        for (int i = 0; i < ids.length; i++)
            check(names[i].equals(en.slot(ids[i]).text), "Original label " + ids[i]);
        System.out.println("PASS " + panels + " original LCD panels (" + panels * panel.length
                + " pixels), slider and divider masks, four toggles, preset isolation and " + ids.length + " LNG slots");
    }
}
