package dev.k770.nativeui.files;

import android.graphics.Canvas;
import dev.k770.nativeui.OriginalIcon;
import dev.k770.nativeui.OriginalLanguage;
import dev.k770.nativeui.OriginalPng;
import dev.k770.nativeui.OriginalTheme;
import dev.k770.nativeui.SonyUi;
import java.awt.Font;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

public final class FileOptionsTest {
    private static final List<String> MODES = Arrays.asList(
            "5 x 5 thumbnails", "3 x 3 thumbnails", "Thumbnail list", "List");
    private static final List<String> PICTURE = Arrays.asList("Send", "Edit in PhotoDJ\u2122",
            "Use as", "Manage file", "New folder", "Delete", "Mark", "View mode", "Sort by",
            "Memory status", "Information");
    private static final List<String> OTHER = Arrays.asList("Send", "New folder", "View mode",
            "Memory status", "Information");
    private static final int[] ARROWS = {0, 2, 3, 6, 7, 8};

    private static void check(boolean ok, String detail) {
        if (!ok) throw new AssertionError(detail);
    }

    private static void expect(Canvas c, String call) {
        check(c.calls.contains(call), "Missing " + call + " in " + c.calls);
    }

    private static void labels(SonyUi ui, Path assets) throws Exception {
        FileOptionsLabels labels = new FileOptionsLabels(ui);
        check("Select".equals(labels.t("Select")), "missing pack");
        String[] keys = ("5 x 5 thumbnails|3 x 3 thumbnails|Thumbnail list|List|View mode|Mark|"
                + "Mark several|Mark all|Unmark all|Unmark|No files marked|Send|Manage file|Manage files|"
                + "Copy|Move|Paste|Rename|New folder|Sort by|File name|Date|File type|File size|Search|"
                + "Refresh|Memory status|Information|Details|Delete|Edit|Edit in PhotoDJ\u2122|VideoDJ\u2122|"
                + "Use as|Wallpaper|Screen saver|Start-up screen|Contact picture|Slide show|Portrait|"
                + "Landscape|Select|More|View|Play|Open|Done|Cancel|Info|Back|OK|Yes|No|Save|Add|"
                + "File manager|All files|In phone|On Memory Stick|Phone memory|Memory Stick|Camera album|"
                + "Videos|Pictures|Music|Games|Applications|Themes|Web pages|Other").split("[|]");
        for (String tag : Arrays.asList("tr", "ru", "ar", "az", "uk", "en")) {
            Path pack = assets.resolve("fs/tpa/preset/system/language/" + tag + ".lng");
            ui.pack = OriginalLanguage.parse(Files.readAllBytes(pack));
            for (String key : keys) {
                ui.last = -1;
                String value = labels.t(key);
                check(ui.last >= 0 && !value.isEmpty() && ui.pack.slot(ui.last).text.equals(value),
                        tag + " missing or stale " + key);
                if (tag.equals("en")) check(key.equals(value), key + " returned " + value);
            }
            Canvas c = new Canvas();
            new FileOptionsView(ui).draw(c, Arrays.asList(labels.t("Mark")), 0, null, false);
            expect(c, "keys " + labels.t("Select") + "/" + labels.t("Info"));
        }
        ui.last = -1;
        check(labels.t(null) == null && "Open with".equals(labels.t("Open with")) && ui.last < 0,
                "unknown key fallback");
        System.out.println("PASS " + keys.length + " live LNG labels in six language packs and fallback");
    }

    private static int[] frame(Path captures, int step) throws Exception {
        String file = String.format(Locale.ROOT, "step-%03d.png", step);
        return OriginalPng.decode(Files.readAllBytes(captures.resolve(file))).copyArgb();
    }

    private static int lcd(int rgb) {
        return 0xff000000 | (rgb >> 19 & 31) * 255 / 31 << 16
                | (rgb >> 10 & 63) * 255 / 63 << 8 | (rgb >> 3 & 31) * 255 / 31;
    }

    private static void reference(SonyUi ui, Path captures, int step, int top, int focus)
            throws Exception {
        int[] pixels = frame(captures, step);
        int panel = lcd(ui.theme.rgb("Morelist"));
        int border = lcd(ui.theme.rgb("Morelist_frame"));
        OriginalPng bar = OriginalPng.decode(ui.theme.image("Morelist_highlight_image"));
        int[] artwork = bar.copyArgb();
        // Compare both frame edges, interior and complete focus gradient outside the glyphs.
        for (int y = top; y < top + 133; y++) {
            for (int x = 51; x < 240; x++) {
                int expected = panel;
                if (x == 51 || x >= 238 || y == top || y >= top + 131) expected = border;
                else {
                    int line = y - top - 6;
                    if (line >= 0 && line % 31 >= 7 && line % 31 < 24 && x >= 56 && x <= 232) continue;
                    if (x >= 57 && x <= 232 && y >= focus && y < focus + 33) {
                        expected = lcd(artwork[(y - focus) * bar.height / 33 * bar.width
                                + (x - 57) * bar.width / 176]);
                    }
                }
                check(pixels[y * 240 + x] == expected, step + " at " + x + "," + y);
            }
        }
        int parent = step >= 112 ? 126 : 95;
        check(pixels[parent * 240 + 28] == 0xff5a5d5a, "washed parent " + step);
        check(pixels[(parent + 1) * 240 + 29] == 0xffd5dade, "washed fill " + step);
        check(pixels[(step >= 112 ? 194 : 132) * 240 + 41] == 0xffb4b6bd, "parent focus " + step);
    }

    private static void modes(SonyUi ui, Path captures) throws Exception {
        FileOptionsView view = new FileOptionsView(ui);
        int[] steps = {58,60,62,64,92,94,96,98,112,114,116,118};
        int[] selected = {1,0,2,3,1,0,2,3,3,0,1,2};
        for (int i = 0; i < steps.length; i++) {
            boolean folder = steps[i] >= 112;
            int top = folder ? 142 : 148;
            int focus = top + 6 + selected[i] * 31;
            Canvas c = new Canvas();
            if (folder) view.draw(c, OTHER, 2, new int[]{0,2}, false);
            else view.draw(c, PICTURE, 7, ARROWS, false);
            expect(c, "rect 0 28 240 290 68d8e8d8");
            expect(c, "Morelist_highlight_image 176x33 41 " + (folder ? 194 : 132));
            c.calls.clear();
            view.draw(c, MODES, selected[i], null, true);
            check(c.calls.get(0).equals("rect 28 " + (folder ? 126 : 95) + " 240 290 68d8e8d8"), "wash");
            expect(c, "rect 51 " + top + " 240 " + (top + 133) + " ff000000");
            expect(c, "clip 52 " + (top + 1) + " 238 " + (top + 131));
            expect(c, "Morelist_highlight_image 176x33 57 " + focus);
            for (int j = 0; j < MODES.size(); j++) {
                expect(c, MODES.get(j) + " 56 " + (top + 30 + 31 * j) + " 25 "
                        + (j == selected[i] ? "ffd2d2d2" : "ff400040"));
            }
            check(c.saves == 0 && c.calls.get(c.calls.size()-1).equals("keys Select/"), "softkeys");
            if (Files.isDirectory(captures)) reference(ui, captures, steps[i], top, focus);
        }
        System.out.println(Files.isDirectory(captures) ? "PASS 12 View mode reference panels"
                : "PASS View mode draw calls, SKIP private reference panels");
    }

    private static void parent(SonyUi ui, Path assets, Path captures) throws Exception {
        FileOptionsView view = new FileOptionsView(ui);
        Canvas c = new Canvas();
        view.draw(c, PICTURE, 0, ARROWS, false);
        expect(c, "rect 28 95 240 290 ff000000");
        expect(c, "rect 229 96 238 288 80929ad1");
        expect(c, "rect 231 98 236 198 ff737373");
        expect(c, "icon 60220 215 105");
        expect(c, "keys Select/");
        if (Files.isDirectory(captures)) {
            int[] frame = frame(captures, 6);
            OriginalIcon arrow = OriginalIcon.decode(Files.readAllBytes(assets.resolve("bank/60220.icn")));
            int[] icon = arrow.copyArgb();
            for (int y = 0; y < arrow.height; y++) {
                for (int x = 2; x < 10; x++) {
                    boolean visible = (icon[y * arrow.width + x] >>> 24) != 0;
                    check(visible == (frame[(105 + y) * 240 + 215 + x] != lcd(ui.theme.rgb("Morelist"))),
                            "arrow silhouette");
                }
            }
            for (int y = 98; y < 198; y++) {
                check(frame[y * 240 + 231] == lcd(ui.theme.rgb("Morelist_scrollbar_slider")), "slider");
            }
            int bg = ui.theme.rgb("Morelist"), track = ui.theme.rgb("Morelist_scrollbar_background");
            int blend = (bg & track) + ((bg ^ track) >>> 1 & 0x7f7f7f);
            for (int y = 96; y < 288; y++) {
                check(frame[y * 240 + 229] == lcd(blend), "blended scrollbar track");
            }
            int[] scrolled = frame(captures, 29);
            check(scrolled[132 * 240 + 231] == lcd(ui.theme.rgb("Morelist_scrollbar_slider")),
                    "scrolled slider");
            check(scrolled[225 * 240 + 41] == frame[101 * 240 + 41], "Mark focus");
        }
        c.calls.clear();
        view.draw(c, PICTURE, 6, ARROWS, false);
        expect(c, "Mark 33 249 25 ffd2d2d2");
        expect(c, "icon 60220 215 229");
        expect(c, "rect 231 132 236 232 ff737373");
        expect(c, "keys Select/Info");
        view.draw(c, Arrays.asList("Mark several", "Mark all"), 0, null, true);
        expect(c, "rect 93 201 240 272 ff000000");
        // Reopening at the top resets the scroll window.
        view.draw(c, PICTURE, 0, ARROWS, false);
        view.draw(c, PICTURE, 3, ARROWS, false);
        view.draw(c, Arrays.asList("Copy", "Move", "Rename"), 0, null, true);
        expect(c, "rect 130 139 240 241 ff000000");
        view.draw(c, PICTURE, 10, ARROWS, false);
        expect(c, "rect 79 272 180 273 ff400040");
        view.draw(c, PICTURE, 8, ARROWS, false);
        view.draw(c, Arrays.asList("File name", "Date", "File type", "File size"), 0, null, true);
        expect(c, "rect 125 142 240 275 ff000000");
        // The adapted browse list can have more commands below View mode.
        List<String> extended = Arrays.asList("Send", "Manage file", "New folder", "Delete",
                "Details", "Mark", "View mode", "Open with", "New file", "Refresh",
                "Choose folder", "Storage locations", "All files access", "Sort by", "Search");
        c.calls.clear();
        view.draw(c, extended, 6, new int[]{1,5,6,13}, false);
        expect(c, "Mark 33 125 25 ff400040");
        expect(c, "View mode 33 156 25 ffd2d2d2");
        expect(c, "icon 60220 215 136");
        view.draw(c, MODES, 1, null, true);
        expect(c, "rect 51 148 240 281 ff000000");
        c.calls.clear();
        view.draw(c, extended, 0, new int[]{1,5,6,13}, false);
        expect(c, "Send 33 125 25 ffd2d2d2");
        check(c.saves == 0, "leaked canvas state");
        System.out.println("PASS More, scrolling, arrows, softkeys, Mark, Manage file and Sort by");
    }

    public static void main(String[] args) throws Exception {
        Path assets = Paths.get(args[0]), captures = Paths.get(args[1]);
        SonyUi ui = new SonyUi();
        ui.regular = Font.createFont(Font.TRUETYPE_FONT,
                assets.resolve("fs/tpa/preset/system/fonts/Sans-Serif_Europe_Reg.ttf").toFile());
        try (InputStream input = Files.newInputStream(assets.resolve("custom/Theme_Sony Ericsson_6024.1.thm"))) {
            ui.theme = OriginalTheme.read(input);
        }
        labels(ui, assets);
        modes(ui, captures);
        parent(ui, assets, captures);
    }
}
