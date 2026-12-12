package dev.k770.nativeui.idle;

import dev.k770.nativeui.OriginalGif;
import dev.k770.nativeui.OriginalIcon;
import dev.k770.nativeui.OriginalLanguage;
import java.awt.Font;
import java.awt.font.FontRenderContext;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.util.Arrays;
import javax.imageio.ImageIO;
import static dev.k770.nativeui.idle.IdleStandby.Screen.*;
import static dev.k770.nativeui.idle.IdleLabel.*;

public final class IdleTest {
    private static void check(boolean valid, String context) {
        if (!valid) throw new AssertionError(context);
    }

    private static void standby() {
        IdleStandby idle = new IdleStandby(false);
        check(idle.update(true, 0, 2210, 0) == HOME, "factory");
        check(idle.update(true, 900000, 2210, 0) == HOME, "disabled");
        check(!idle.key(4, true, false) && !idle.key(4, false, false), "ordinary Back");
        check(idle.update(true, 900001, 2210, 18000) == HOME, "new interval");
        check(idle.update(false, 918001, 2210, 18000) == HOME, "background");
        check(idle.update(true, 930000, 2210, 18000) == HOME, "foreground");
        check(idle.update(true, 947999, 2210, 18000) == HOME, "before timeout");
        check(idle.update(true, 948000, 2210, 18000) == SAVER, "saver");
        check(idle.elapsed(948001) == 1, "animation reset");
        for (int code : new int[]{82, 4, 23, 7, 5}) {
            check(idle.key(code, true, false), "wake " + code);
            check(idle.key(code, true, true), "held " + code);
            check(idle.key(code, false, false), "release " + code);
            check(!idle.key(code, true, false) && !idle.key(code, false, false), "next press " + code);
            check(idle.update(true, 950000, 3000, 5000) == HOME, "restart");
            check(idle.update(true, 955000, 3000, 5000) == SAVER, "repeat");
        }
        check(idle.dismiss() && !idle.dismiss(), "touch dismissal");
        check(idle.update(true, 960000, 3000, 5000) == HOME, "touch resets idle");
        check(!idle.key(8, true, false), "normal activity");
        check(idle.update(true, 965000, 3000, 5000) == HOME, "normal key restart");
        check(idle.update(true, 970000, 3000, 5000) == SAVER, "active before pause");
        idle.reset();
        check(idle.update(true, 990000, 3000, 5000) == HOME, "resume");
        IdleStandby greeting = new IdleStandby(true);
        check(greeting.update(false, 0, 2210, 5000) == HOME, "inactive launch");
        check(greeting.update(true, 1, 2210, 5000) == STARTUP, "opt-in greeting");
        check(greeting.update(true, 2210, 2210, 5000) == STARTUP, "last frame");
        check(greeting.update(true, 2211, 2210, 5000) == HOME, "complete");
        check(greeting.update(true, 7211, 2210, 5000) == SAVER, "interval follows greeting");
        greeting.reset();
        check(greeting.update(true, 10000, 2210, 5000) == HOME, "no replay");
    }

    private static byte[] original(Path directory, String name, String expected) throws Exception {
        byte[] file = Files.readAllBytes(directory.resolve(name));
        StringBuilder hash = new StringBuilder();
        for (byte b : MessageDigest.getInstance("SHA-256").digest(file)) hash.append(String.format("%02x", b & 255));
        check(expected.equals(hash.toString()), name);
        return file;
    }

    private static void languages(Path sony) throws Exception {
        Path system = sony.resolve("fs/tpa/preset/system");
        Font regular = Font.createFont(Font.TRUETYPE_FONT, system.resolve("fonts/Sans-Serif_Europe_Reg.ttf").toFile());
        FontRenderContext context = new FontRenderContext(null, true, true);
        for (boolean startup : new boolean[]{true, false}) {
            for (boolean custom : new boolean[]{true, false}) {
                IdleLabel[] rows = pictureChoices(startup, custom);
                check(rows.length == (startup ? 3 : 2) + (custom ? 1 : 0), "choice count");
                check(rows[0] == PICTURE && (!startup || rows[1] == DEFAULT), "picture rows");
                check(rows[startup ? 2 : 1] == NO_PICTURE && (!custom || rows[rows.length-1] == CUSTOM_TEXT), "text rows");
            }
        }
        String[] english = {"Small", "Large", "Picture", "Default", "None", "Text", "Line 1", "Line 2",
                "Camera album", "Pictures", "From file", "Select", "Back", "More", "Edit", "Hide", "Show",
                "Preview", "Preview", "View", "Save", "Cancel", "OK", "Insert text", "Set timeout", "Timeout",
                "sec.", "Please wait", "Saving failed", "Cannot open item", "Cannot open item", "File not found"};
        check(english.length == IdleLabel.values().length, "idle slot coverage");
        for (String tag : Arrays.asList("en", "ar", "az", "ru", "tr", "uk")) {
            OriginalLanguage pack = OriginalLanguage.parse(Files.readAllBytes(system.resolve("language/" + tag + ".lng")));
            String[] labels = new String[english.length];
            for (IdleLabel label : IdleLabel.values()) {
                String value = label.resolve(tag.equals("en"), id -> pack.slot(id).text);
                if (tag.equals("en"))
                    check(pack.slot(label.slot).text.equals(english[label.ordinal()]), "wrong LNG slot " + label);
                if (label == SHOW && tag.equals("az")) {
                    check("Göstər".equals(value), "Azerbaijani Display verb");
                }
                check(!value.trim().isEmpty(), tag + " " + label);
                labels[label.ordinal()] = value;
            }
            for (IdleLabel row : new IdleLabel[]{SMALL, LARGE, PICTURE, DEFAULT, NO_PICTURE, CUSTOM_TEXT, CAMERA_ALBUM, PICTURES})
                width(regular, context, tag, row.toString(), labels[row.ordinal()], 25, 201);
            for (IdleLabel[] pair : new IdleLabel[][]{{SELECT_KEY, PREVIEW_KEY}, {SELECT_KEY, MORE_KEY}, {SELECT_KEY, BACK_KEY},
                    {EDIT_KEY, SHOW}, {EDIT_KEY, HIDE}, {SAVE, CANCEL}, {SELECT_KEY, CANCEL}, {SELECT_KEY, VIEW}})
                width(regular, context, tag, Arrays.toString(pair), labels[pair[0].ordinal()] + labels[pair[1].ordinal()], 24, 236);
            for (int id : new int[]{3585, 3722, 3405, 3626}) {
                String title = pack.slot(id).text;
                check(!title.trim().isEmpty(), tag + " title " + id);
                width(regular, context, tag, "title " + id, title, 22, 240);
            }
            for (IdleLabel item : new IdleLabel[]{SCREEN_TIMEOUT, PREVIEW_ITEM, DELAY, CUSTOM_TEXT})
                width(regular, context, tag, item.toString(), labels[item.ordinal()], 22, 228);
            for (IdleLabel line : new IdleLabel[]{LINE_ONE, LINE_TWO})
                width(regular, context, tag, line.toString(), labels[line.ordinal()], 25, 198);
            System.out.printf("%s: %d widths measured, %d require fallback glyphs%n", tag, measured, skipped);
            measured = skipped = 0;
        }
        System.out.println("PASS six Display packs, softkey slots and choice order");
    }

    private static int measured, skipped;
    // AWT metrics are a warning only. Android can use fallback glyphs and fit shared chrome.
    private static void width(Font regular, FontRenderContext context, String tag, String label, String text, int size, int max) {
        if (regular.canDisplayUpTo(text) >= 0) { skipped++; return; }
        measured++;
        double width = regular.deriveFont((float)size).getStringBounds(text, context).getWidth();
        if (width > max) System.out.printf("Check %s %s %.1f px before fitting (budget %d)%n", tag, label, width, max);
    }

    public static void main(String[] args) throws Exception {
        standby();
        Path sony = Paths.get(args[0]), idle = sony.resolve("idle");
        languages(sony);
        OriginalGif start = OriginalGif.decode(original(idle, "STARTUP_IMAGE_SEMC",
                "3ed491338007a5784d75edafc4735847dce89b3fcba6f19bdacb01a757216f41"));
        check(start.width == 240 && start.height == 320 && start.frameCount() == 17 && start.loopCount == -1, "startup");
        for (int i = 0; i < 17; i++) check(start.frame(i).delayMs == 130 && start.frameIndex(i * 130, 50) == i, "delay");
        OriginalGif globe = OriginalGif.decode(original(idle, "Sony Ericsson.gif",
                "114b6d6b81cd67324a67459fee0a3d056d1d6c74b96791b3b7df8af5505a1672"));
        check(globe.frameCount() == 15 && globe.frameIndex(1950, 50) == 0, "picture loop");
        original(idle, "Call.jpg", "c547e6a44bcb6afb57d5d6fc8d17ab9ac70ec16afc2fd7d21f1bd41f1c0de9f6");
        original(idle, "Contour.jpg", "7f98d447603e21cd06671e249e6b319d7b148161d93951959de7f630d68f6fb6");
        original(idle, "Picture_Sony Ericsson_6023.1.png", "cd4a3ed4ed62b42a1f9df496911431a19ebe246b433331188f2cac8951e2ee8c");
        BufferedImage call = ImageIO.read(idle.resolve("Call.jpg").toFile());
        check(call.getWidth() == 176 && call.getHeight() == 144, "Call native size");
        for (int id : new int[]{58914, 60983, 58928, 58940}) {
            OriginalIcon icon = OriginalIcon.decode(Files.readAllBytes(sony.resolve("bank/" + id + ".icn")));
            check(icon.width == 25 && icon.height == 25, "icon " + id);
        }
        OriginalLanguage en = OriginalLanguage.parse(Files.readAllBytes(sony.resolve("fs/tpa/preset/system/language/en.lng")));
        check("Start-up screen".equals(en.slot(3585).text) && "Edit line names".equals(en.slot(3626).text)
                && "Clock size".equals(en.slot(3405).text) && "Screen saver".equals(en.slot(3722).text), "display labels");
        System.out.println("PASS standby, key sequences, firmware pictures, timing, icon bank and Display labels");
    }
}
