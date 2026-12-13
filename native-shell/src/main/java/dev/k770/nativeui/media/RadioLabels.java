package dev.k770.nativeui.media;

import dev.k770.nativeui.SonyUi;
import java.io.IOException;

/** Original FM radio strings and shared phone actions, in the active language. */
final class RadioLabels {
    private RadioLabels() {}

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
            case "Radio": return 2037;
            case "Channels": return 2029;
            case "[Empty]": return 2035;
            case "Name": return 3104;
            case "Rename": return 2067;
            case "Replace channel?": return 2068;
            case "Delete channel?": return 2034;
            case "Save": return 2264;
            case "Select channel": return 2073;
            case "Select position": return 2074;
            case "Delete": return 2193;
            case "Edit": return 2196;
            case "Add": return 2158;
            case "Select": return 2270;
            case "OK": return 2243;
            case "Yes": return 2291;
            case "No": return 2238;
            case "Cancel": return 2166;
            case "Info": return 2209;
            case "Back": return 2976;
            case "Search": return 2072;
            case "Open": return 2245;
            case "More": return 2232;
            case "Change": return 2234;
            case "Remove": return 243;
            case "Applications": return 1077;
            case "No matches": return 2558;
            case "Currently unavailable": return 2031;
            case "Please wait": return 2250;
            case "MHz": return 2045;
            case "Antenna": return 2083; // Full handsfree reception tip.
            default: return -1;
        }
    }
}
