package dev.k770.nativeui.phone;

import dev.k770.nativeui.SonyUi;
import java.io.IOException;

/** Original K770 MultimediaTelephony, contact picker and shared softkey labels. */
final class VideoCallLabels {
    private VideoCallLabels() {}

    static String text(SonyUi ui, String english) {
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
            // MENU_MMT_TXT is the Organizer title. Slot 2216 is an abbreviated softkey.
            case "Video call": return 3642;
            case "Make video call": return 4036;
            case "Enter a number or select a contact to call.": return 4035;
            case "Enter number":
            case "Enter phone no.": return 4030;
            case "Contacts": return 4025;
            case "Call...": return 4012;
            case "Calls": return 4013;
            case "Call": return 4018;
            case "Delete": return 4019;
            case "Deleted": return 4020;
            case "Delete?": return 4021;
            case "Edit before call": return 4022;
            case "Operation failed": return 4031;
            case "No name": return 4041;
            case "Currently unavailable": return 4042;
            case "Save": return 4052;
            case "Settings": return 4054;
            case "Unknown": return 4082;
            case "Withheld": return 4087;
            case "Voicemail": return 4088;

            case "Video call\ndiverted":
            case "Video call diverted": return 8155;
            case "Try voice call?": return 8156;
            case "3G network\ncurrently not\navailable":
            case "3G network currently not available": return 8157;
            case "Video call failed": return 8158;
            case "Retry video call": return 941;
            case "Not available": return 933;
            case "Calling": return 617;
            case "Call contact": return 975;
            case "Call lists empty": return 987;
            case "Call list": return 3522;

            case "Contacts look-up": return 4835;
            case "Cannot select contact. Contact empty.": return 2431;
            case "Find": return 2451;
            case "You must enter a number": return 2459;
            case "Number not\nallowed":
            case "Number not allowed": return 2469;
            case "New contact": return 2542;
            case "No matches": return 2558;
            case "Number too long": return 2592;
            case "Phone number": return 2731;
            case "Loading...":
            case "Loading": return 3072;
            case "Number": return 3232;
            case "Invalid number.":
            case "Invalid number.\n": return 5760;
            case "Copy all": return 1928;
            case "Paste": return 1968;
            case "Copy number": return 2174;
            case "Save number": return 2261;

            case "Advanced": return 3991;
            case "Camera": return 3997;
            case "Camera off": return 3998;
            case "Camera on": return 3999;
            case "Audio options": return 4005;
            case "Brightness": return 4008;
            case "Layout": return 4034;
            case "Mirror image": return 4038;
            case "Night mode": return 4040;
            case "Normal": return 4044;
            case "Sharp": return 4045;
            case "Smooth": return 4046;
            case "Sound": return 4058;
            case "Start calls with": return 4059;
            case "Start camera": return 4061;
            case "Stop camera": return 4063;
            case "Switch camera": return 4065;
            case "Switch pictures": return 4067;
            case "Switch to voice": return 4069;
            case "Mute mic.": return 4073;
            case "Turn off speaker": return 4075;
            case "Unmute mic.": return 4079;
            case "Turn on speaker": return 4081;
            case "Video quality": return 4085;
            case "Video": return 4086;

            case "Refresh": return 240;
            case "Remove": return 243;
            case "Add": return 2158;
            case "Cancel": return 2166;
            case "Continue": return 2169;
            case "Done": return 2194;
            case "Edit": return 2196;
            case "End call": return 2198;
            case "Exit": return 2201;
            case "Help": return 2204;
            case "Info": return 2209;
            case "More": return 2232;
            case "No": return 2238;
            case "Off": return 2242;
            case "OK": return 2243;
            case "On": return 2244;
            case "Open": return 2245;
            case "Look up": return 2247;
            case "Please wait": return 2250;
            case "Select": return 2270;
            case "Send message": return 2271;
            case "View": return 2288;
            case "Yes": return 2291;
            case "Back": return 2976;
            case "Options": return 3684;
            case "Retry": return 5523;
            case "Clear": return 8362;
            default: return -1;
        }
    }
}
