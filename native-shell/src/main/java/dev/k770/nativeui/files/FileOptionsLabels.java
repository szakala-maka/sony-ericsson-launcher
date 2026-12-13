package dev.k770.nativeui.files;

import dev.k770.nativeui.SonyUi;
import java.io.IOException;

/** Original file browser actions and softkeys, resolved in the live phone language. */
final class FileOptionsLabels {
    private final SonyUi ui;

    FileOptionsLabels(SonyUi ui) {
        this.ui = ui;
    }

    String t(String english) {
        if (english == null) return null;
        int id = slot(english);
        if (id < 0) return english;
        try {
            String text = ui.artwork.language.slot(id);
            return text == null || text.isEmpty() ? english : text;
        } catch (IOException missing) {
            return english;
        }
    }

    // Prefer the file browser's LNG block where multiple entries share English text.
    private static int slot(String key) {
        switch (key) {
            case "5 x 5 thumbnails": return 1164;
            case "3 x 3 thumbnails": return 1454;
            case "Thumbnail list": return 1455;
            case "List": return 1201;
            case "View mode": return 1494;
            case "Mark": return 1211;
            case "Mark several": return 1210;
            case "Mark all": return 1206;
            case "Unmark all": return 1465;
            case "Unmark": return 1466;
            case "No files marked": return 1260;
            case "Send": return 1399;
            case "Manage file": return 1204;
            case "Manage files": return 1082;
            case "Copy": return 1119;
            case "Move": return 1241;
            case "Paste": return 1292;
            case "Rename": return 1332;
            case "New folder": return 1257;
            case "Sort by": return 1423;
            case "File name": return 1094;
            case "Date": return 1093;
            case "File type": return 1097;
            case "File size": return 1095;
            case "Search": return 1390;
            case "Refresh": return 240;
            case "Memory status": return 1224;
            case "Information": return 1190;
            case "Details": return 1139;
            case "Delete": return 1135;
            case "Edit": return 1143;
            case "Edit in PhotoDJ\u2122": return 648;
            case "VideoDJ\u2122": return 1487;
            case "Use as": return 1475;
            case "Wallpaper": return 1410;
            case "Screen saver": return 1408;
            case "Start-up screen": return 1437;
            case "Contact picture": return 1062;
            case "Slide show": return 1418;
            case "Portrait": return 1484;
            case "Landscape": return 1184;
            case "Select": return 2270;
            case "More": return 2232;
            case "View": return 1495;
            case "Play": return 1307;
            case "Open": return 1286;
            case "Done": return 2194;
            case "Cancel": return 2166;
            case "Info": return 1189;
            case "Back": return 2976;
            case "OK": return 2243;
            case "Yes": return 2291;
            case "No": return 2238;
            case "Save": return 1354;
            case "Add": return 1061;
            case "File manager": return 1126;
            case "All files": return 1069;
            case "In phone": return 1188;
            case "On Memory Stick": return 1285;
            case "Phone memory": return 1203;
            case "Memory Stick": return 1202;
            case "Camera album": return 1098;
            case "Videos": return 1490;
            case "Pictures": return 1304;
            case "Music": return 1426;
            case "Games": return 1179;
            case "Applications": return 1076;
            case "Themes": return 1451;
            case "Web pages": return 1479;
            case "Other": return 1290;
            default: return -1;
        }
    }
}
