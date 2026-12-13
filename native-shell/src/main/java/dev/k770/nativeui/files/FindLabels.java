package dev.k770.nativeui.files;

import dev.k770.nativeui.SonyUi;
import java.io.IOException;

/** Fixed Find and Information labels only. Keep names, paths and queries separate. */
final class FindLabels {
    private FindLabels() {}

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
            // Search and storage. No exact "Find files", "Files" or "Folder" in en.lng.
            case "Find": return 530;
            case "File manager": return 1126;
            case "Search": return 2072; // The file browser's 1390 is blank in Azerbaijani.
            case "Searching": return 257;
            case "Results": return 6863;
            case "No matches": return 2558;
            case "No files": return 1259;
            case "All files": return 1069;
            case "In phone": return 1188;
            case "On Memory Stick": return 1285;
            case "Phone memory": return 1203;
            case "Memory Stick": return 1202;

            // Preserve punctuation and distinguish folder counts from file metadata.
            case "Information": return 1190;
            case "Details": return 1139;
            case "Name": return 3104;
            case "Name:": return 1256;
            case "Folder:": return 5176;
            case "Folders:": return 1110;
            case "Files:": return 1111;
            case "File name": return 1094;
            case "File size": return 1095;
            case "File size:": return 1416;
            case "Size:": return 5182;
            case "Created:": return 1125;
            case "Date:": return 1053;
            case "Type:": return 4412;
            case "File type:": return 1158;
            case "Location:": return 1223;
            case "Picture size:": return 1301;
            case "Video size:": return 1486;
            case "Audio codec:": return 1107;
            case "Length:": return 1199;
            case "Distribution:": return 1140;
            case "Unlimited": return 1464;
            case "Unknown": return 1463;

            // Commands and softkeys
            case "Open": return 1286;
            case "Show": return 6192;
            case "Select": return 2270;
            case "Back": return 2976;
            case "OK": return 2243;
            case "Cancel": return 2166;
            case "Please wait": return 2250;
            case "More": return 2232;
            case "Go to": return 2202;
            case "Edit": return 1143;
            case "Start": return 2278;
            case "Stop": return 2279;
            default: return -1;
        }
    }
}
