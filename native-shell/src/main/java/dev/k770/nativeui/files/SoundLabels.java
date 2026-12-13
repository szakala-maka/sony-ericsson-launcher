package dev.k770.nativeui.files;

import dev.k770.nativeui.SonyUi;
import java.io.IOException;

/** Resolve fixed sound preview labels in the current phone language. */
final class SoundLabels {
    private SoundLabels() {}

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
            // File manager and sound browser
            case "Sounds": return 6986;
            case "Sound": return 6904;
            case "Music": return 1426;
            case "Music player": return 1219;
            case "Ringtones": return 1348;
            case "Recorded sounds": return 6978;
            case "Sound options": return 6601;
            case "Select sound": return 7776;
            case "Play": return 1307; // Audio. Slot 1308 is the video action.
            case "Play all": return 1306;
            case "Play sounds": return 7709;
            case "Information": return 1190;
            case "Info": return 1189;
            case "Send": return 1399;
            case "Open": return 1286;
            case "File name": return 1094;
            case "File size": return 1095;
            case "File type": return 1097;
            case "Duration": return 357;

            // Playback and mode controls
            case "Loading": return 3072;
            case "Buffering": return 4110;
            case "Now playing": return 4184;
            case "Playing": return 2249;
            case "Pause": return 4189;
            case "Resume": return 1421;
            case "Stop": return 4231;
            case "Next": return 6077;
            case "Previous": return 6080;
            case "Replay": return 4131;
            case "Play again": return 3937;
            case "Play mode": return 4191;
            case "Repeat": return 4213;
            case "Repeat all": return 4211;
            case "Repeat one": return 4212;
            case "Loop": return 4157;
            case "Loop off": return 4209;
            case "Loop on": return 4210;
            case "Shuffle": return 4225;
            case "On": return 2244;
            case "Off": return 2242;

            // Softkeys and failure messages
            case "More": return 2232;
            case "Back": return 2976;
            case "Close": return 845;
            case "Select": return 2270;
            case "OK": return 2243;
            case "Cancel": return 2166;
            case "Cannot play this file": return 1058;
            case "Cannot play\nthis sound": return 1274;
            case "Cannot play this sound in music player": return 1217;
            case "Playback failed": return 4143;
            case "File not found": return 4147;
            case "Media file\nnot found": return 4142;
            case "Unsupported media format": return 4240;
            case "Unknown media": return 4145;
            default: return -1;
        }
    }
}
