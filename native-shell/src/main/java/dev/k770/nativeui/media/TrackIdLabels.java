package dev.k770.nativeui.media;

import dev.k770.nativeui.SonyUi;
import java.io.IOException;

/** K770 TrackID prompts and shared labels for local music matching. */
final class TrackIdLabels {
    private TrackIdLabels() {}

    static String text(SonyUi ui, String english) {
        if (english == null || ui == null) return english;
        int id = slot(english);
        if (id < 0) return english;
        try {
            String value = ui.artwork.language.slot(id);
            // Arabic 7227 says a clip is being sent. Use the recorder status locally.
            if (id == 7227 && value != null && value.startsWith("يجري ارسال")) {
                value = ui.artwork.language.slot(6979);
            }
            return value == null || value.trim().isEmpty() ? english : value;
        } catch (IOException | RuntimeException unavailable) {
            return english;
        }
    }

    private static int slot(String key) {
        switch (key) {
            case "TrackID™": return 3770; // MENU_TID_TRACKID_TXT
            case "Currently unavailable": return 7220;
            case "Press Info to find out how.": return 7221;
            case "Hear a song you want to know more about?": return 7222;
            case "Press Start to identify music": return 7223;
            case "Sampling music. Please wait.": return 7227;
            case "Start": return 7230;
            case "Identify":
            case "Identify music": return 2051;
            case "Record": return 939;
            case "Recording": return 6979;
            case "Stop": return 2279;
            case "Cancel": return 2166;
            case "Search": return 2072;
            case "Searching": return 257;
            case "Select": return 2270;
            case "Back": return 2976;
            case "OK": return 2243;
            case "Info": return 2209;
            case "More": return 2232;
            case "Open": return 4185;
            case "Play": return 4194;
            case "Delete": return 2193;
            case "Delete all": return 2192;
            case "Delete all?": return 978;
            case "Yes": return 2291;
            case "No": return 2238;
            case "History": return 7594;
            case "History list empty":
            case "History list\nempty": return 7593;
            case "Delete all history": return 7516;
            case "History deleted": return 7592;
            case "Music": return 3670;
            case "Tracks": return 4234;
            case "Clear": return 8362;
            case "Done": return 2194;
            case "Artist": return 4101;
            case "Title": return 4232;
            case "Album": return 4096;
            case "Unknown artist": return 4237;
            case "Unknown album": return 4236;
            case "No tracks found": return 4182;
            case "No items": return 4105;
            case "No match":
            case "No matches": return 2558;
            case "Try again": return 5952;
            case "Microphone": return 6449;
            case "Allow": return 8717;
            case "Please wait": return 2250;
            default: return -1;
        }
    }
}
