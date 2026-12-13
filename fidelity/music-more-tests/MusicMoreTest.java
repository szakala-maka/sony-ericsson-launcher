package dev.k770.nativeui.media;

import android.graphics.Canvas;
import dev.k770.nativeui.OriginalIcon;
import dev.k770.nativeui.OriginalLanguage;
import dev.k770.nativeui.OriginalPng;
import dev.k770.nativeui.OriginalTheme;
import dev.k770.nativeui.SonyUi;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.List;

public final class MusicMoreTest {
    private static void check(boolean ok, String detail) {
        if (!ok) throw new AssertionError(detail);
    }

    private static void labels(SonyUi ui, Path assets) throws Exception {
        MusicLabels labels = new MusicLabels(ui);
        String keys = "Music player|Now playing|Artists|Albums|Tracks|Playlists|Artist|Album|Track|All|"
                + "Unknown album|Unknown artist|Settings|File|Minimize|Play mode|Equalizer|Stereo widening|"
                + "Play|Pause|Stop|Open|More|Select|Information|Add media|Add|Mark|Unmark|New playlist|"
                + "Delete playlist|Delete from playlist|Sort by|Rename|Title|Delete|Send|My playlist|"
                + "Add to playlist|Shuffle|Loop|On|Off|Normal|Bass|Voice|Treble boost|Manual|Preset|Done|"
                + "Delete from playlist?|Delete playlist?|OK|Yes|No|Back|Cancel|Ringtones|Sony Ericsson|"
                + "Allow|Refresh|Loading|Info";
        check("Play".equals(labels.t("Play")), "missing pack fallback");
        for (String tag : Arrays.asList("ar", "az", "ru", "tr", "uk", "en")) {
            Path path = assets.resolve("fs/tpa/preset/system/language/" + tag + ".lng");
            ui.pack = OriginalLanguage.parse(Files.readAllBytes(path));
            for (String key : keys.split("[|]")) {
                ui.last = -1;
                String value = labels.t(key);
                check(ui.last >= 0 && !value.isEmpty(), tag + " missing slot " + key);
                if (tag.equals("en")) check(key.equals(value), key + " returned " + value);
                else if (key.equals("Delete from playlist")) {
                    check((value + (tag.equals("ar") ? "\u061f" : "?")).equals(ui.pack.slot(4204).text), tag);
                } else check(ui.pack.slot(ui.last).text.equals(value), tag + " stale label " + key);
            }
            check(labels.t("Music player").equals(ui.pack.slot(3635).text), "menu title");
            check(labels.t("Track").equals(tag.equals("en") ? "Track" : ui.pack.slot(4234).text), tag);
        }
        ui.last = -1;
        check(labels.t(null) == null && "Move up".equals(labels.t("Move up")) && ui.last < 0, "custom");
        System.out.println("PASS live LNG lookup in all six packs and English fallback");
    }

    private static int[] frame(Path captures, int step) throws Exception {
        String file = String.format(java.util.Locale.ROOT, "step-%03d.png", step);
        return OriginalPng.decode(Files.readAllBytes(captures.resolve(file))).copyArgb();
    }

    private static int lcd(int rgb) {
        return 0xff000000 | (rgb >> 19 & 31) * 255 / 31 << 16
                | (rgb >> 10 & 63) * 255 / 63 << 8 | (rgb >> 3 & 31) * 255 / 31;
    }

    private static void panel(SonyUi ui, MusicMoreView view, Canvas canvas, Path captures, int step,
                              int top, int selected, int[] arrows, String... names) throws Exception {
        boolean nested = step == 109;
        int left = nested ? 54 : 28, bottom = nested ? 275 : 290, bar = nested ? 58 : 41;
        int y = top + 6 + selected * 31;
        int start = canvas.calls.size();
        view.draw(canvas, Arrays.asList(names), selected, arrows, nested);
        List<String> calls = canvas.calls.subList(start, canvas.calls.size());
        check(calls.get(0).equals(nested ? "rect 28 188 240 290 68d8e8d8" : "rect 0 28 240 290 68d8e8d8"), "wash");
        check(calls.contains("rect " + left + " " + top + " 240 " + bottom + " ff000000"), "frame");
        check(calls.contains("Morelist_highlight_image 176x33 " + bar + " " + y), "focus");
        for (int i = 0; i < names.length; i++) {
            check(calls.contains(names[i] + " " + (left + 5) + " " + (top + 30 + 31 * i)
                    + " 25 " + (i == selected ? "ffd2d2d2" : "ff400040")), names[i]);
        }
        check(canvas.saves == 0 && calls.get(calls.size()-1).equals("keys Select/"), "softkeys");
        if (step == 108) check(calls.contains("icon 60220 215 198") && calls.contains("icon 60220 215 229"), "arrows");
        if (!Files.isDirectory(captures)) return;
        int[] pixels = frame(captures, step);
        for (int x = left; x < 240; x++) {
            check(pixels[top * 240 + x] == 0xff000000 && pixels[(bottom-1) * 240 + x] == 0xff000000, "border");
        }
        OriginalPng image = OriginalPng.decode(ui.theme.image("Morelist_highlight_image"));
        int[] art = image.copyArgb();
        for (int j = 0; j < 33; j++) {
            // The right end of the bar is clear of text in these six frames.
            check(pixels[(y+j)*240 + bar+175] == lcd(art[j*image.height/33*image.width + 175*image.width/176]),
                    "highlight " + step + " row " + j);
        }
        check(pixels[(top+1)*240 + left+1] == lcd(ui.color("Morelist")), "panel fill");
        if (step == 103) return; // Prior frame already has the menu open.
        int[] before = frame(captures, step-1);
        for (int row = nested ? 188 : 28; row < 290; row++) {
            for (int x = nested ? 28 : 0; x < left; x++) {
                int pos = 240 * row + x;
                for (int shift = 0; shift <= 16; shift += 8) {
                    int old = before[pos] >>> shift & 255;
                    int tint = shift == 8 ? 232 : 216;
                    int expected = (151 * old + 104 * tint) / 255;
                    check(Math.abs((pixels[pos] >>> shift & 255) - expected) <= 8, "RGB565 dim");
                }
            }
        }
    }

    public static void main(String[] args) throws Exception {
        Path assets = Paths.get(args[0]), captures = Paths.get(args[1]);
        SonyUi ui = new SonyUi();
        labels(ui, assets);
        try (InputStream input = Files.newInputStream(assets.resolve("custom/Theme_Sony Ericsson_6024.1.thm"))) {
            ui.theme = OriginalTheme.read(input);
        }
        OriginalIcon arrow = OriginalIcon.decode(Files.readAllBytes(assets.resolve("bank/60220.icn")));
        check(arrow.width == 12 && arrow.height == 25, "arrow bounds");
        if (Files.isDirectory(captures)) {
            int[] frame = frame(captures, 108), icon = arrow.copyArgb();
            int fill = lcd(ui.theme.rgb("Morelist"));
            for (int base : new int[]{198, 229}) {
                for (int y = 0; y < arrow.height; y++) {
                    for (int x = 2; x < 10; x++) {
                        boolean visible = (icon[y * arrow.width + x] >>> 24) != 0;
                        check(visible == (frame[(base+y)*240 + 215+x] != fill), "arrow silhouette");
                    }
                }
            }
        }
        MusicMoreView view = new MusicMoreView(ui);
        Canvas c = new Canvas();
        panel(ui, view, c, captures, 71, 219, 0, null, "Now playing", "Delete");
        panel(ui, view, c, captures, 75, 157, 0, null, "Now playing", "Information", "Send", "Delete");
        panel(ui, view, c, captures, 89, 95, 0, null, "Now playing", "Add media", "Information", "Sort by", "Send", "Delete");
        panel(ui, view, c, captures, 103, 188, 2, null, "Now playing", "Rename", "Delete playlist");
        panel(ui, view, c, captures, 108, 188, 0, new int[]{0, 1}, "Settings", "File", "Minimize");
        panel(ui, view, c, captures, 109, 173, 0, null, "Play mode", "Equalizer", "Stereo widening");
        System.out.println(Files.isDirectory(captures) ? "PASS six original frame checks" : "SKIP private frame checks");
        c.calls.clear();
        view.draw(c, Arrays.asList("a","b","c","d","e","f","g","h"), 7, new int[]{0,7}, false);
        check(c.calls.contains("c 33 125 25 ff400040") && c.calls.contains("h 33 280 25 ffd2d2d2"), "scroll rows");
        check(c.calls.contains("icon 60220 215 260") && !c.calls.contains("icon 60220 215 105"), "absolute arrow indices");
        check(c.calls.contains("rect 232 145 238 288 ff737373"), "scroll thumb");
        System.out.println("PASS menus, nested panel, softkeys, scrolling and arrow placement");
    }
}
