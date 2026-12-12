package dev.k770.nativeui.phone;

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

public final class CallHistoryLabelTest {
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private static int lcd(int color) {
        return 0xff000000 | (color >>> 19 & 31) * 255 / 31 << 16
                | (color >>> 10 & 63) * 255 / 63 << 8 | (color >>> 3 & 31) * 255 / 31;
    }

    private static void verifyLabels(SonyUi ui, CallHistoryLabels labels) {
        String keys = "Calls|Call|View|More|Back|Select|OK|Information|Send message|Save number|"
                + "Edit before call|New contact|Refresh|Unknown|Answered|Dialled|Missed calls|"
                + "Rejected|Blocked|Voicemail|Duration|Time|Date|Number|All|Missed|No answered calls|"
                + "No outgoing calls|No missed calls|Call lists empty|Withheld|Loading";
        for (String key : keys.split("[|]")) {
            ui.last = -1;
            check(key.equals(labels.t(key)) && ui.last >= 0, "missing original slot for " + key);
        }
        check("Call lists empty".equals(labels.t("Call list is empty")) && ui.last == 987, "empty");
        check("Call lists empty".equals(labels.t("No calls")) && ui.last == 987, "no calls");
        check("Withheld".equals(labels.t("Private number")) && ui.last == 997, "restricted");
        check("Loading".equals(labels.t("Loading...")) && ui.last == 3072, "progress");
        ui.last = -1;
        check("Unmapped".equals(labels.t("Unmapped")) && ui.last == -1, "unknown key");
        ui.fail = true;
        check("Private number".equals(labels.t("Private number")), "I/O fallback");
        ui.fail = false;
        ui.override = "localized";
        check("localized".equals(labels.t("OK")), "stale translation");
        ui.override = null;
    }

    private static void verifyArt(Path assets, Path captures, int wash) throws Exception {
        OriginalIcon info = OriginalIcon.decode(Files.readAllBytes(assets.resolve("bank/60236.icn")));
        check(info.width == 25 && info.height == 25, "information icon size");
        OriginalTheme theme;
        try (InputStream input = Files.newInputStream(assets.resolve("custom/Theme_Sony Ericsson_6024.1.thm"))) {
            theme = OriginalTheme.read(input);
        }
        OriginalPng panel = OriginalPng.decode(theme.image("Popup_image"));
        check(panel.width == 214 && panel.height == 234, "original popup dimensions");
        check(theme.rgb("Popup_text") == 0xff400040, "popup ink");
        if (!Files.isRegularFile(captures.resolve("step-035.png"))) {
            System.out.println("Private reference absent, skipping frame comparisons");
            return;
        }
        int[] frame = OriginalPng.decode(Files.readAllBytes(captures.resolve("step-035.png"))).copyArgb();
        int[] art = info.copyArgb();
        int opaque = 0;
        for (int i = 0; i < art.length; i++) {
            int p = art[i];
            if ((p >>> 24) != 255) continue;
            // NativeArtwork.icon uses the firmware oracle's red/blue channel order.
            int swapped = (p & 0x00ff00) | ((p & 255) << 16) | (p >>> 16 & 255);
            check(lcd(swapped) == frame[(144 + i / 25) * 240 + 25 + i % 25], "icon pixel " + i);
            opaque++;
        }
        check(opaque == 252, "information icon opaque area");
        int[] fill = panel.copyArgb();
        for (int y = 52; y < 264; y++) {
            if (y >= 140 && y <= 177) continue;
            for (int x = 25; x < 216; x++) {
                check(lcd(fill[(y - 41) * panel.width + x - 13]) == frame[240 * y + x], "panel fill");
            }
        }
        System.out.println("Matched " + opaque + " icon pixels and 33234 panel pixels against step 035");
        if (!Files.isRegularFile(captures.resolve("step-034.png"))) return;
        int[] home = OriginalPng.decode(Files.readAllBytes(captures.resolve("step-034.png"))).copyArgb();
        int alpha = wash >>> 24;
        // The animated background can move between frames. Compare the quiet left edge.
        for (int y = 28; y < 290; y++) {
            for (int x = 1; x < 13; x++) {
                int offset = 240 * y + x;
                for (int shift = 0; shift <= 16; shift += 8) {
                    int bits = shift == 8 ? 2 : 3;
                    int src = ((wash >>> shift & 255) * alpha + 127) / 255;
                    int dst = (home[offset] >>> shift & 255) * (256 - alpha) >> 8;
                    int target = (frame[offset] >>> shift & 255) >> bits;
                    check(Math.abs(((src + dst) >> bits) - target) <= 1, "edge tint " + offset);
                }
            }
        }
        System.out.println("3144 left-edge samples within one RGB565 step per channel");
    }

    public static void main(String[] args) throws Exception {
        Path assets = Paths.get(args[0]);
        SonyUi ui = new SonyUi(OriginalLanguage.parse(Files.readAllBytes(
                assets.resolve("fs/tpa/preset/system/language/en.lng"))));
        CallHistoryLabels labels = new CallHistoryLabels(ui);
        verifyLabels(ui, labels);
        Canvas canvas = new Canvas();
        labels.empty(canvas);
        check(canvas.calls.equals(Arrays.asList("clip:0,28,240,290", "dim:65d8e8d8", "restore:1",
                "Popup_image@13.0,41.0", "60236@25.0,144.0",
                "Call lists empty@53.0,167.0/25/ff400040", "keys:OK,null,null")), canvas.calls.toString());
        verifyArt(assets, Paths.get(args[1]), Integer.parseUnsignedInt(canvas.calls.get(1).substring(4), 16));
        System.out.println("Call history label checks passed");
    }
}
