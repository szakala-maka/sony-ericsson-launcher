package dev.k770.nativeui.remote;

import dev.k770.nativeui.SonyUi;
import java.io.IOException;

/** Original K770 Remote control, Bluetooth and shared softkey labels. */
final class RemoteLabels {
    private RemoteLabels() {}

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
            // Desktop, MediaPlayer and Presenter are HID filenames, not language resources.
            case "Remote control": return 3513;
            case "Connect your phone\nto, for example, a\nPC and use your\nphone as a remote\ncontrol device.":
            case "Connect your phone to, for example, a PC and use your phone as a remote control device.":
                return 3512;
            case "Start remote\ncontrol?":
            case "Start remote control?": return 288;
            case "Please select\nthe device you\nwant to control":
            case "Please select the device you want to control": return 226;
            case "Connecting remote control": return 127;
            case "does not support remote control service": return 264;
            case "requesting access to use your phone as a remote control.": return 170;

            case "Bluetooth": return 3511;
            case "My devices": return 189;
            case "New device": return 195;
            case "Select device": return 259;
            case "Computer": return 220;
            case "Input device": return 171;
            case "Connected devices": return 183;
            case "No paired\ndevices added":
            case "No paired devices added": return 204;
            case "Make sure the\nBluetooth\nfunction in the\ncomputer is\nturned on":
            case "Make sure the Bluetooth function in the computer is turned on": return 236;
            case "Searching for\ncomputers":
            case "Searching for computers": return 255;
            case "No computers\nfound":
            case "No computers found": return 205;
            case "Searching": return 257;
            case "Search again?": return 250;
            case "Devices found": return 143;
            case "No Bluetooth devices found.": return 199;
            case "Refresh": return 240;
            case "Allow connection?": return 106;
            case "Allow connection": return 108;
            case "Allow?": return 110;
            case "Connect": return 124;
            case "Connected": return 125;
            case "Connecting": return 128;
            case "Connection error.": return 130;
            case "Bluetooth connection failed": return 131;
            case "Connection lost": return 132;
            case "Bluetooth connection lost": return 133;
            case "Disconn.": return 147;
            case "Disconnect": return 148;
            case "Disconnected": return 149;
            case "Disconnecting": return 151;
            case "Bluetooth currently busy": return 120;
            case "Bluetooth currently off.": return 210;
            case "Bluetooth turned off. Do you want to turn it on?": return 208;
            case "Turn it on?": return 180;
            case "Turn on": return 282;
            case "Bluetooth\nturned off":
            case "Bluetooth turned off": return 283;
            case "Bluetooth\nturned on":
            case "Bluetooth turned on": return 284;
            case "Operation failed": return 158;
            case "Retry?": return 248;

            case "Allow": return 8717;
            case "Back": return 2976;
            case "Cancel": return 2166;
            case "Continue": return 2169;
            case "Done": return 2194;
            case "Exit": return 2201;
            case "Help": return 2204;
            case "Info": return 2209;
            case "More": return 2232;
            case "Next": return 6077;
            case "No": return 2238;
            case "OK": return 2243;
            case "Play": return 6079;
            case "Please wait": return 2250;
            case "Previous": return 6080;
            case "Select": return 2270;
            case "Settings": return 3663;
            case "Start": return 2278;
            case "Stop": return 2279;
            case "Use": return 4770;
            case "View": return 2288;
            case "Yes": return 2291;
            default: return -1;
        }
    }
}
