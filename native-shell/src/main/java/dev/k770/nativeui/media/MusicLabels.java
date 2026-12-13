package dev.k770.nativeui.media;

import dev.k770.nativeui.SonyUi;
import java.io.IOException;

/** Resolve against the live phone language, including after a language change. */
final class MusicLabels {
    private final SonyUi ui;

    MusicLabels(SonyUi ui) {
        this.ui = ui;
    }

    // Prefer the player and softkey slots where English has duplicate translations.
    private static int slot(String key) {
        switch (key) {
            case "Music player": return 3635; // MENU_MEDIAPLAYER_TXT
            case "Sony Ericsson": return 2332;
            case "Now playing": return 4184;
            case "Artists": return 4102;
            case "Albums": return 4097;
            case "Track": // No standalone singular in the original pack.
            case "Tracks": return 4234;
            case "Playlists": return 4200;
            case "Artist": return 4101;
            case "Album": return 4096;
            case "All": return 4099;
            case "Unknown album": return 4236;
            case "Unknown artist": return 4237;
            case "Unknown": return 4238;
            case "Settings": return 4221;
            case "File": return 4148;
            case "Minimize": return 4164;
            case "Play mode": return 4191;
            case "Equalizer": return 4138;
            case "Stereo widening": return 4230;
            case "Shuffle": return 4225;
            case "Loop": return 4157;
            case "Repeat": return 4213;
            case "Repeat all": return 4211;
            case "Repeat one": return 4212;
            case "On": return 2244;
            case "Off": return 2242;
            case "Normal": return 4183;
            case "Bass": return 4107;
            case "Voice": return 4269;
            case "Treble boost": return 4235;
            case "Manual": return 4159;
            case "Preset": return 4201;
            case "Play": return 4194;
            case "Pause": return 4189;
            case "Stop": return 4231;
            case "Open": return 4185;
            case "Allow": return 8717;
            case "Refresh": return 240;
            case "Loading": return 3072;
            case "More": return 2232;
            case "Select": return 2270;
            case "Information": return 4154;
            case "Info": return 2209;
            case "Add media": return 4093;
            case "Add": return 4095;
            case "Mark": return 2222;
            case "Unmark": return 2283;
            case "Mark all": return 2218;
            case "Unmark all": return 2286;
            case "New playlist": return 4175;
            case "My playlist": return 4197;
            case "Add to playlist": return 1065;
            case "Delete playlist": return 4119;
            case "Delete playlist?": return 4118;
            case "Delete from playlist":
            case "Delete from playlist?": return 4204;
            case "Delete": return 4121;
            case "Sort by": return 4228;
            case "Rename": return 4207;
            case "Title": return 4232;
            case "Send": return 4218;
            case "Done": return 2194;
            case "Back": return 2976;
            case "Cancel": return 2166;
            case "OK": return 2243;
            case "Yes": return 2291;
            case "No": return 2238;
            case "Save": return 2264;
            case "Ringtones": return 1348;
            case "No items": return 4105;
            case "No albums found": return 4179;
            case "No artists found": return 4180;
            case "No tracks found": return 4182;
            case "File type": return 4126;
            case "File size": return 4128;
            case "Duration": return 357;
            default: return -1;
        }
    }

    String t(String key) {
        if (key == null) return null;
        int id = slot(key);
        if (id < 0) return key;
        try {
            String text = ui.artwork.language.slot(id);
            if (text == null || text.isEmpty()) return key;
            if ("Track".equals(key) && "Tracks".equals(text)) return key;
            if ("Delete from playlist".equals(key) && (text.endsWith("?") || text.endsWith("\u061f"))) {
                return text.substring(0, text.length() - 1);
            }
            return text;
        } catch (IOException unavailable) {
            return key;
        }
    }
}
