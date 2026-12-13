package dev.k770.nativeui.phone;

import android.graphics.Canvas;
import dev.k770.nativeui.OriginalIcon;
import dev.k770.nativeui.OriginalLanguage;
import dev.k770.nativeui.OriginalPng;
import dev.k770.nativeui.OriginalSymbolTable;
import dev.k770.nativeui.SonyUi;
import java.awt.Font;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;

public final class VideoCallViewTest {
    private static final int[] ICONS = {60455, 61031, 60885, 60313};
    private static final String FULL = "+01234567890123456789";

    private static void resources(Path root, Path frames) throws Exception {
        OriginalSymbolTable text = new OriginalSymbolTable(Files.readAllBytes(root.resolve("linked/text.tbl")), "text");
        OriginalSymbolTable icons = new OriginalSymbolTable(Files.readAllBytes(root.resolve("linked/icons.tbl")), "icons");
        assert text.primaryId("MENU_MMT_TXT") == 3642;
        String[] symbols = {"LIST_MENU_VIDEO_CALL_ICN", "RN_SHORTCUT_LIST_PHONEBOOK_ICN",
                "ORGANIZER_MENU_APPLICATIONS_ICN", "INFORMATION_ICN"};
        for (int i = 0; i < ICONS.length; i++) {
            assert icons.primaryId(symbols[i]) == ICONS[i];
            OriginalIcon art = OriginalIcon.decode(Files.readAllBytes(root.resolve("bank/" + ICONS[i] + ".icn")));
            assert art.width == (i == 3 ? 26 : 25) && art.height == (i == 3 ? 24 : 25);
        }
        assert icons.primaryId("RN_SHORTCUT_LIST_VT_ICN") == 61038;
        byte[] video = Files.readAllBytes(root.resolve("bank/60455.icn"));
        assert Arrays.equals(video, Files.readAllBytes(root.resolve("bank/61038.icn")));
        System.out.println("PASS Video call title, four menu icons and identical VT shortcut");
        Path organizer = frames.resolve("native-offline-apps/apps-interactive");
        for (String file : new String[]{"34-organizer-list.png", "35-organizer-second.png"}) {
            compare(root, organizer.resolve(file), 60455, 4, 99);
        }
        Path editor = frames.resolve("native-offline-exhaustive/pim-followup-01/step-794.png");
        compare(root, editor, 60185, 10, 80);
        compare(root, editor, 60314, 128, 76);
    }

    private static void compare(Path root, Path file, int id, int x, int y) throws Exception {
        OriginalIcon art = OriginalIcon.decode(Files.readAllBytes(root.resolve("bank/" + id + ".icn")));
        if (!Files.isDirectory(file.getParent())) {
            System.out.println("SKIP private LCD absent " + file.getFileName());
            return;
        }
        OriginalPng lcd = OriginalPng.decode(Files.readAllBytes(file));
        assert lcd.width == 240 && lcd.height == 320;
        int[] screen = lcd.copyArgb(), pixels = art.copyArgb();
        int count = 0;
        for (int i = 0; i < pixels.length; i++) {
            int p = pixels[i];
            if ((p >>> 24) != 255) continue;
            // NativeArtwork's icon channel order, then the LCD capture's RGB565 expansion.
            int rgb = 0xff000000 | (p >>> 3 & 31) * 255 / 31 << 16
                    | (p >>> 10 & 63) * 255 / 63 << 8 | (p >>> 19 & 31) * 255 / 31;
            assert screen[(y + i / art.width) * 240 + x + i % art.width] == rgb : file + " pixel " + i;
            count++;
        }
        assert id == 60455 ? count == 294 : count > 100;
        System.out.println("PASS " + file.getFileName() + " icon " + id + " opaque pixels " + count);
    }

    public static void main(String[] args) throws Exception {
        Path root = Paths.get(args[0]);
        resources(root, Paths.get(args[1]));
        Path system = root.resolve("fs/tpa/preset/system");
        SonyUi ui = new SonyUi(Font.createFont(Font.TRUETYPE_FONT,
                system.resolve("fonts/Sans-Serif_Europe_Reg.ttf").toFile()));
        VideoCallView view = new VideoCallView(ui);
        Canvas c = new Canvas();
        for (String tag : new String[]{"en", "ar", "az", "ru", "tr", "uk"}) {
            OriginalLanguage lang = OriginalLanguage.parse(Files.readAllBytes(system.resolve("language/" + tag + ".lng")));
            String title = lang.slot(3642).text, back = lang.slot(2976).text;
            if (tag.equals("en")) assert title.equals("Video call");
            String[] rows = {lang.slot(4030).text, lang.slot(4025).text, "Video apps", lang.slot(2209).text};
            for (int i = 0; i < rows.length; i++) {
                view.menu(c, title, rows, i, lang.slot(2270).text, back);
                assert ui.selected == i && Arrays.equals(ui.icons, ICONS) && Arrays.equals(ui.rows, rows);
                assert ui.title.equals(title) && ui.left.equals(lang.slot(2270).text) && ui.right.equals(back);
            }
            for (int length = 0; length <= FULL.length(); length++) {
                String number = FULL.substring(0, length);
                for (int cursor = -1; cursor <= length + 1; cursor++) {
                    view.dial(c, title, number, cursor, lang.slot(2169).text, back);
                    assert ui.editor.numeric && ui.editor.text.equals(number);
                    assert ui.editor.cursor == Math.max(0, Math.min(cursor, length));
                    assert ui.title.equals(title) && ui.left.equals(lang.slot(2169).text) && ui.right.equals(back);
                }
            }
            String longName = "A very long Android dialer name across many words";
            for (String number : new String[]{"012", "99999999999999999999", FULL}) {
                for (String name : new String[]{"Phone", longName, ""}) {
                    view.review(c, title, number, name, lang.slot(2245).text, lang.slot(2196).text);
                    assert ui.title.equals(title) && ui.left.equals(lang.slot(2245).text) && ui.right.equals(lang.slot(2196).text);
                    assert c.icon == 60455 && ui.lines.get(0).equals(number);
                    String shown = ui.lines.get(1);
                    if (name.equals(longName)) assert shown.endsWith("\u2026") && longName.startsWith(shown.substring(0, shown.length() - 1));
                    else assert shown.equals(name.isEmpty() ? "Android dialer" : name);
                    assert String.join(" ", ui.lines.subList(2, ui.lines.size())).equals(
                            "Android will open for confirmation. Video availability varies. No call made yet.");
                }
            }
        }
        System.out.println("PASS six LNG packs, menu selections, number cursors and review bounds");
    }
}
