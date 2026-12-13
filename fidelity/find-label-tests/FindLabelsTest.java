package dev.k770.nativeui.files;

import dev.k770.nativeui.OriginalLanguage;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.HashSet;
import java.util.Set;

public final class FindLabelsTest {
    private static final String[] KEYS = {
        "Find", "File manager", "Search", "Results", "No matches", "Name", "Name:", "Folder:",
        "File size", "Size:", "Date:", "Type:", "Location:", "Information", "Open", "Show",
        "Select", "Back", "OK", "Cancel", "Please wait", "More", "Go to", "Edit", "Details",
        "Start", "Searching", "All files", "Stop",
        "No files", "In phone", "On Memory Stick", "Phone memory", "Memory Stick",
        "Folders:", "Files:", "File name", "File size:", "Created:", "File type:",
        "Picture size:", "Video size:", "Audio codec:", "Length:", "Distribution:",
        "Unlimited", "Unknown"
    };
    private static final int[] SLOTS = {
        530, 1126, 2072, 6863, 2558, 3104, 1256, 5176,
        1095, 5182, 1053, 4412, 1223, 1190, 1286, 6192,
        2270, 2976, 2243, 2166, 2250, 2232, 2202, 1143, 1139,
        2278, 257, 1069, 2279,
        1259, 1188, 1285, 1203, 1202,
        1110, 1111, 1094, 1416, 1125, 1158,
        1301, 1486, 1107, 1199, 1140,
        1464, 1463
    };

    private static OriginalLanguage load(String path, String tag) throws IOException {
        return OriginalLanguage.parse(Files.readAllBytes(Paths.get(path, tag + ".lng")));
    }

    public static void main(String[] args) throws IOException {
        SonyUi ui = new SonyUi();
        OriginalLanguage en = load(args[0], "en");
        assert KEYS.length == SLOTS.length;
        for (String tag : new String[]{"en", "ar", "az", "ru", "tr", "uk"}) {
            OriginalLanguage pack = load(args[0], tag);
            for (int i = 0; i < KEYS.length; i++) {
                String key = KEYS[i];
                int id = SLOTS[i];
                assert key.equals(en.slot(id).text) : key + " at " + id;
                String expected = pack.slot(id).text;
                if (tag.equals("az") && (id == 5176 || id == 6192)) {
                    assert expected.equals(" ") : "Recheck Azerbaijani slot " + id;
                    expected = key;
                } else {
                    assert !expected.trim().isEmpty() : tag + " blank slot " + id;
                }
                ui.artwork.language = requested -> {
                    assert requested == id : key + " used " + requested + " instead of " + id;
                    return pack.slot(requested).text;
                };
                assert expected.equals(FindLabels.text(ui, key)) : tag + " " + key;
            }
        }

        Set<String> english = new HashSet<>();
        for (int id = 0; id < en.resourceCount(); id++) english.add(en.slot(id).text);
        ui.artwork.language = id -> { throw new AssertionError("Unexpected lookup " + id); };
        for (String key : new String[]{"Find files", "Files", "Folder"}) {
            assert !english.contains(key) : "Check new resource for " + key;
            assert FindLabels.text(ui, key) == key : key;
        }
        for (String key : new String[]{null, "", "find", " Name:", "Folder: ", "Find.txt", "a/b"}) {
            assert FindLabels.text(ui, key) == key : key;
        }
        for (String key : new String[]{"Find", "Search", "Name:", "Information"}) {
            assert FindLabels.text(null, key) == key;
            for (SonyUi.Language failed : new SonyUi.Language[]{
                    null, id -> null, id -> "", id -> "\t \n",
                    id -> { throw new IOException(); }, id -> { throw new IllegalStateException(); }}) {
                ui.artwork.language = failed;
                assert FindLabels.text(ui, key) == key : key;
            }
        }
        System.out.println("PASS " + KEYS.length + " labels in six packs, exact keys and fallbacks");
    }
}
