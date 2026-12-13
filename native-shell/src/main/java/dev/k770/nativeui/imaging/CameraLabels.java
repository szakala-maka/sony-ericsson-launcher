package dev.k770.nativeui.imaging;

import dev.k770.nativeui.SonyUi;
import java.io.IOException;

/** K770 camera, video and shared softkey text in the current phone language. */
final class CameraLabels {
    private final SonyUi ui;

    CameraLabels(SonyUi ui) {
        this.ui = ui;
    }

    String text(String english) {
        if (english == null || ui == null) return english;
        int id = slot(english);
        if (id < 0) return english;
        try {
            String value = ui.artwork.language.slot(id);
            if (value == null || value.trim().isEmpty()) return english;
            if ("Reset settings?".equals(english)) {
                return value + (Character.getDirectionality(value.charAt(0))
                        == Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC ? "\u061f" : "?");
            }
            // The six packs stop at 9 sec. Its plural also fits 10 in Arabic.
            if ("10 seconds".equals(english)) {
                return value.startsWith("9 ") ? "10" + value.substring(1) : english;
            }
            return value;
        } catch (IOException | RuntimeException unavailable) {
            return english;
        }
    }

    private static int slot(String key) {
        switch (key) {
            case "Camera": return 641;
            case "Video": return 3432;
            case "Switch to video camera": return 732;
            case "Switch to still camera": return 8186;
            case "Switch camera": return 4065;
            case "Self-portrait": return 731;
            case "Settings": return 790;
            case "More": return 2232;
            case "Select": return 2270;
            case "Back": return 2976;
            case "Allow": return 8717;
            case "Retry": return 5523;
            case "Capture":
            case "Take picture": return 1440;
            case "Record": return 8196;
            case "Stop": return 8200;
            case "Pause": return 8193;
            case "Resume": return 8197;
            case "Cancel": return 2166;
            case "Save": return 658;
            case "Open": return 2245;
            case "Send": return 788;
            case "View": return 803;
            case "Play": return 8194;
            case "Use": return 4770;
            case "Delete": return 646;
            case "New": return 6265;
            case "Take new picture": return 796;
            case "Record new": return 8195;
            case "PhotoDJ":
            case "PhotoDJ\u2122": return 3696;
            case "Edit in PhotoDJ\u2122": return 648;
            case "Camera album": return 1099;
            case "Picture size": return 687;
            case "1 MP": return 684;
            case "2 MP": return 685;
            case "3 MP": return 686;
            case "VGA": return 688;
            case "Video size": return 8180;
            case "Small 128x96": return 8178;
            case "Large 176x144": return 8179;
            case "Picture quality": return 692;
            case "Normal": return 691;
            case "Fine": return 689;
            case "Light": return 677;
            case "Turn on light": return 734;
            case "Turn off light": return 733;
            case "Flash": return 670;
            case "Auto": return 752;
            case "On": return 2244;
            case "Off": return 2242;
            case "White balance": return 751;
            case "Daylight": return 754;
            case "Cloudy": return 753;
            case "Fluorescent": return 755;
            case "Incandescent": return 756;
            case "Effects": return 665;
            case "Black & white": return 661;
            case "Negative": return 662;
            case "Sepia": return 663;
            case "Solarize": return 664;
            case "Turn on self-timer": return 747;
            case "Turn off self-timer": return 746;
            case "2 seconds":
            case "2 sec.": return 7980;
            case "10 seconds": return 7987;
            case "Focus": return 674;
            case "Macro": return 673;
            case "Infinite": return 672;
            case "Brightness": return 3403;
            case "Zoom": return 4263;
            case "Microphone": return 6449;
            case "Microphone off": return 4003;
            case "Turn on mic.": return 8184;
            case "Turn off mic.": return 8183;
            case "Reset": return 2256;
            case "Reset settings?":
            case "Reset settings": return 6175;
            case "Yes": return 2291;
            case "No": return 2238;
            case "Please wait": return 774;
            case "Saving": return 785;
            case "Recording": return 6979;
            case "Saved": return 7008; // Camera 782 is a single space in az.
            case "Shortcuts": return 7342;
            case "Help": return 2204;
            case "Close": return 845;
            case "OK": return 2243;
            case "Press 0 for help": return 651;
            case "Camera quick keys": return 7326;
            case "Use the camera button to capture an image.": return 7325;
            case "Shift between picture and video mode with navigation keys up/down (in horizontal position).":
                return 7341;
            case "Adjust brightness with navigation keys left/right.": return 7324;
            case "Zoom in and out with the volume buttons.": return 7353;
            case "Select a large or small video clip size. Use key 1 as a shortcut.": return 8172;
            default: return -1;
        }
    }
}
