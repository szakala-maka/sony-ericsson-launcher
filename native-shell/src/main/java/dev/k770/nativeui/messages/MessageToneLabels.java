package dev.k770.nativeui.messages;

import dev.k770.nativeui.SonyUi;
import java.io.IOException;

/** Original message alert labels. User sound filenames pass through unchanged. */
final class MessageToneLabels {
    private MessageToneLabels() {}

    static String text(SonyUi ui, String english) {
        if (ui == null || english == null) return english;
        int id = slot(english);
        if (id < 0) return english;
        try {
            String value = ui.artwork.language.slot(id);
            return value == null || value.trim().isEmpty() ? english : value;
        } catch (IOException | RuntimeException unavailable) {
            return english;
        }
    }

    private static int slot(String key) {
        switch (key) {
            case "Message alert": return 3636;
            case "Click": return 999;
            // The inventory omits the space before the number shown on the LCD.
            case "Message alert1": case "Message alert 1": return 4284;
            case "Message alert2": case "Message alert 2": return 4285;
            case "Message alert3": case "Message alert 3": return 4286;
            case "Message alert4": case "Message alert 4": return 4287;
            case "Message alert5": case "Message alert 5": return 4288;
            case "Message alert6": case "Message alert 6": return 4289;
            case "Set a sound\nthat alerts you\nwhen a message\nis received.": return 4600;
            case "No sound": return 4601;
            case "User defined": return 4602;
            case "Settings": return 3663;
            case "Silent": return 6356;
            case "Default": return 6380;
            case "Sound": return 4769;
            case "Select": return 2270;
            case "Play": return 4749;
            case "Playing": return 2249;
            case "Stop": return 2279;
            case "Back": return 2976;
            case "On": return 2244;
            case "Off": return 2242;
            case "Save": return 2264;
            case "Cancel": return 2166;
            case "Yes": return 2291;
            case "No": return 2238;
            case "Help": return 2204;
            case "Info": return 2209;
            case "OK": return 2243;
            default: return -1;
        }
    }
}
