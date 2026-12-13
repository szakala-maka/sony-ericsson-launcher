package dev.k770.nativeui.mms;

import dev.k770.nativeui.SonyUi;
import java.io.IOException;

/** K770 recorder, picture-message sound options and shared softkeys. */
final class VoiceLabels {
    private final SonyUi ui;

    VoiceLabels(SonyUi ui) {
        this.ui = ui;
    }

    String text(String english) {
        if (english == null || ui == null) return english;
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
            // The recorder title is longer than the Write new choice (4968).
            case "Voice message": return 6988;
            case "Record": return 939;
            case "Record sound": return 6602;
            case "Delete": return 6975;
            case "Listen":
            case "Play": return 6976;
            case "New sound":
            case "New recording":
            case "Record again":
            case "Record new": return 6977;
            case "Recorded sounds": return 6978;
            case "Recording": return 6979;
            case "Rename": return 6980;
            case "Save": return 6981;
            case "Saved in": return 6982;
            case "Seconds remaining:":
            case "Seconds\nremaining:": return 6983;
            case "Send": return 6984;
            case "Sound recorder": return 6985;
            case "Sounds": return 6986;
            case "Stop": return 6987;

            case "Sound": return 4890;
            case "My sounds": return 6745;
            case "Add sound": return 6493;
            case "Continue": return 6526;
            case "Discard recording?":
            case "Delete sound?": return 6533;
            case "Replace sound": return 6578;
            case "Replace": return 6579;
            case "Remove": return 243;
            case "From file": return 6596;
            case "From recorder": return 6597;
            case "Sound options": return 6601;
            case "Save sound": return 4760;
            case "Use": return 4770;
            case "Save message": return 4788;
            case "Drafts": return 3645;
            case "Select recipient": return 4806;
            case "Enter phone no.": return 4834;
            case "Contacts look-up": return 4835;
            case "Send to": return 4837;
            case "Cannot add sound. Message will be too large.": return 6625;
            case "Could not create voice message during active call": return 3864;

            // The packs have short status strings for several longer host keys.
            case "Ready":
            case "ready to use": return 5860;
            case "Time left":
            case "Remaining:": return 1341;
            case "Recording failed":
            case "Failed": return 4144;
            case "Recording saved":
            case "Saved": return 7008;
            case "Recording cancelled":
            case "Cancelled": return 4714;
            case "Playback unavailable":
            case "Playback failed": return 4143;
            case "Playing": return 2249;
            case "Memory full": return 4595;
            case "Microphone": return 6449;
            case "Allow": return 8717;
            case "Please wait": return 2250;
            case "Discard": return 811;
            case "Cancel": return 2166;
            case "Help": return 2204;
            case "Insert": return 2211;
            case "More": return 2232;
            case "No": return 2238;
            case "OK": return 2243;
            case "Open": return 2245;
            case "Select": return 2270;
            case "Yes": return 2291;
            case "Back": return 2976;
            default: return -1;
        }
    }
}
