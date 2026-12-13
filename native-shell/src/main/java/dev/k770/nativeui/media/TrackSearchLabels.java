package dev.k770.nativeui.media;

import dev.k770.nativeui.SonyUi;
import java.io.IOException;

/** Original K770 wording for the launcher's local track finder. */
final class TrackSearchLabels {
    private TrackSearchLabels() {}

    static String text(SonyUi ui, String english) {
        if (english == null || ui == null) return english;
        int id = slot(english);
        if (id < 0) return english;
        try {
            String value = ui.artwork.language.slot(id);
            // The Azerbaijani Add to playlist slot contains a single space.
            return value == null || value.trim().isEmpty() ? english : value;
        } catch (IOException | RuntimeException unavailable) {
            return english;
        }
    }

    private static int slot(String key) {
        switch (key) {
            case "Find": return 530;
            case "Search": return 2072;
            case "Tracks": return 4234;
            case "Music player": return 3635;
            case "No matches": return 2558;
            case "Play": return 4194;
            case "More": return 2232;
            case "Back": return 2976;
            case "OK": return 2243;
            case "Cancel": return 2166;
            case "Please wait": return 2250;
            case "Artist": return 4101;
            case "Album": return 4096;
            case "Information": return 4154;
            case "Select": return 2270;
            case "Edit": return 2196;
            case "Add to playlist": return 1065;
            case "All": return 4099;
            case "Clear": return 8362;
            case "Done": return 2194;
            case "Results": return 6863;
            default: return -1;
        }
    }
}
