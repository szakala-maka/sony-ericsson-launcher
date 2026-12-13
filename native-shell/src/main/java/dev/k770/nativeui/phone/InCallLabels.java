package dev.k770.nativeui.phone;

import dev.k770.nativeui.SonyUi;
import java.io.IOException;

/** Voice call states, softkeys and More menu actions from the original K770 language bank. */
final class InCallLabels {
    private final SonyUi ui;

    InCallLabels(SonyUi ui) {
        this.ui = ui;
    }

    String t(String english) {
        if (english == null) return null;
        int id = slot(english);
        if (id < 0) return english;
        try {
            String value = ui.artwork.language.slot(id);
            // Some packs use a single space for unavailable text (az.lng 5818).
            return value == null || value.trim().isEmpty() ? english : value;
        } catch (IOException unavailable) {
            return english;
        }
    }

    private static int slot(String english) {
        switch (english) {
            case "Calling": return 617;
            case "Connecting": return 1737;
            case "Incoming call": return 177;
            case "Ongoing call": return 3680;
            case "Call waiting": return 3525;
            case "On hold":
            case "Holding call": return 902;
            case "Ending call": return 5472;
            case "Call ended": return 5818;
            case "Call disconnected": return 888;
            case "Call rejected": return 891;
            case "User busy": return 857;
            case "No answer": return 859;
            case "Unknown": return 995;
            case "Private number":
            case "Withheld": return 997;

            case "Call": return 2161;
            case "Answer": return 848;
            case "Busy": return 850;
            case "Reject": return 2254;
            case "End call": return 2198;
            case "More": return 2232;
            case "Select": return 2270;
            case "Back": return 2976;
            case "Cancel": return 2166;
            case "Yes": return 2291;
            case "No": return 2238;
            case "OK": return 2243;

            case "Call options": return 852;
            case "Mute":
            case "Turn off mic.": return 925;
            case "Unmute":
            case "Turn on mic.": return 926;
            case "Muted": return 4970;
            case "Speaker": return 922;
            case "Speaker on":
            case "Turn on speaker": return 923;
            case "Speaker off":
            case "Turn off speaker": return 921;
            case "Hold": return 2163;
            case "Hold call": return 901;
            case "Retrieve": return 2259;
            case "Resume held call":
            case "Retrieve call": return 944;
            case "Retrieve call?": return 6182;
            case "Swap":
            case "Switch": return 2165;
            case "Switch calls": return 949;
            case "Replace active call": return 6156;
            case "Add call": return 931;
            case "Join calls": return 3296;
            case "Transfer call": return 7320;
            default: return -1;
        }
    }
}
