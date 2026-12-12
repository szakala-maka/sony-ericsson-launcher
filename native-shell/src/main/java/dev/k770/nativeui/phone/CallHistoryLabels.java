package dev.k770.nativeui.phone;

import android.graphics.Canvas;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import java.util.List;

/** Call history LNG slots and the standby Calls information popup. */
final class CallHistoryLabels {
    private final SonyUi ui;

    CallHistoryLabels(SonyUi ui) {
        this.ui = ui;
    }

    private static int slot(String english) {
        switch (english) {
            case "All": return 974;
            case "No answered calls": return 985;
            case "No outgoing calls": return 986;
            case "Call list is empty":
            case "No calls":
            case "Call lists empty": return 987;
            case "No missed calls": return 988;
            case "Answered": return 989;
            case "Missed": return 991;
            case "Dialled": return 992;
            case "Unknown": return 995;
            case "Private number":
            case "Withheld": return 997;
            case "Calls": return 5380;
            case "Call": return 2161;
            case "View": return 2288;
            case "More": return 2232;
            case "Back": return 2976;
            case "Select": return 2270;
            case "OK": return 2243;
            case "Information": return 3067;
            case "Send message": return 2271;
            case "Save number": return 2261;
            case "Edit before call": return 2195;
            case "New contact": return 2542;
            case "Refresh": return 240;
            case "Loading...":
            case "Loading": return 3072;
            case "Missed calls": return 2312;
            case "Rejected": return 4482;
            case "Blocked": return 8231;
            case "Voicemail": return 4088;
            case "Duration": return 357;
            case "Time": return 3785;
            case "Date": return 3784;
            case "Number": return 3232;
            default: return -1;
        }
    }

    String t(String english) {
        if (english == null) return null;
        int id = slot(english);
        if (id < 0) return english;
        try {
            String value = ui.artwork.language.slot(id);
            return value == null || value.isEmpty() ? english : value;
        } catch (IOException unavailable) {
            return english;
        }
    }

    void empty(Canvas c) throws IOException {
        // NativeLauncherView supplies the live standby wallpaper, operator, date and
        // clock. Approximate the original body tint from the RGB565 edge samples
        // in settings-final-01 steps 034 and 035. Leave both bars untouched.
        int tint = ui.artwork.color("Popup_dim");
        int saved = c.save();
        c.clipRect(0, 28, 240, 290);
        c.drawColor(tint == 0xffffffff ? 0x65d8e8d8 : 0x65000000 | (tint & 0x00ffffff));
        c.restoreToCount(saved);
        c.drawBitmap(ui.artwork.themeImage("Popup_image"), 13, 41, null);
        String message = t("Call list is empty");
        List<String> lines = ui.wrap(message, 25, 164);
        int baseline = 167 - (29 * (lines.size() - 1) + 1) / 2;
        c.drawBitmap(ui.artwork.icon(60236), 25, baseline - 23, null);
        int ink = ui.artwork.color("Popup_text");
        for (String line : lines) {
            ui.text(c, line, 53, baseline, 25, ink);
            baseline += 29;
        }
        ui.chrome.drawSoftkeys(c, t("OK"), null, null);
    }
}
