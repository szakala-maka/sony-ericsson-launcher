package dev.k770.nativeui.phone;

import dev.k770.nativeui.OriginalLanguage;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.LinkedHashMap;
import java.util.Map;

public final class CommandLabelsTest {
    private static final int[] SHARED = {
        617, 2158, 2161, 2166, 2169, 2193, 2194, 2196, 2204, 2209, 2222, 2232, 2238,
        2242, 2243, 2244, 2250, 2253, 2264, 2270, 2279, 2283, 2288, 2291, 2379, 2381,
        2392, 2451, 2542, 2558, 2706, 2707, 2708, 2709, 2710, 2731, 2976, 3684, 3805,
        3806, 4031, 5634, 5952, 6977
    };

    private static OriginalLanguage load(String path, String tag) throws IOException {
        return OriginalLanguage.parse(Files.readAllBytes(Paths.get(path, tag + ".lng")));
    }

    private static void check(SonyUi ui, OriginalLanguage pack, String tag, int id, String key)
            throws IOException {
        String expected = pack.slot(id).text;
        int[] seen = {-1};
        ui.artwork.language = slot -> {
            seen[0] = slot;
            return pack.slot(slot).text;
        };
        String actual = CommandLabels.text(ui, key);
        assert seen[0] == id : key + " looked up " + seen[0] + " instead of " + id;
        boolean blank = tag.equals("az") && (id == 2709 || id == 5952);
        assert expected.trim().isEmpty() == blank : tag + " unexpected content at " + id;
        assert blank ? actual == key : expected.equals(actual) : tag + " " + id + " " + key;
    }

    public static void main(String[] args) throws IOException {
        SonyUi ui = new SonyUi();
        OriginalLanguage en = load(args[0], "en");
        Map<String, Integer> keys = new LinkedHashMap<>();
        for (int id : SHARED) keys.put(en.slot(id).text, id);
        // Five English prompts occur twice. The resolver selects the first occurrence.
        for (int id = 7897; id <= 7978; id++) keys.putIfAbsent(en.slot(id).text, id);
        assert keys.size() == SHARED.length + 77;
        for (String tag : new String[]{"en", "ar", "az", "ru", "tr", "uk"}) {
            OriginalLanguage pack = load(args[0], tag);
            for (Map.Entry<String, Integer> entry : keys.entrySet()) {
                String key = entry.getKey();
                check(ui, pack, tag, entry.getValue(), key);
                if (key.contains("\n")) check(ui, pack, tag, entry.getValue(), key.replace('\n', ' '));
            }
            check(ui, pack, tag, 7967, "Voice answering");
            check(ui, pack, tag, 7905, "Erase all");
            check(ui, pack, tag, 6977, "Record again");
            check(ui, pack, tag, 7945, "Speak now");
            check(ui, pack, tag, 2381, "Number must be added before voice command can be recorded");
        }

        ui.artwork.language = id -> { throw new AssertionError("Unexpected lookup " + id); };
        for (String key : new String[]{null, "", "voice control", " Select ", "Voice\nanswer",
                "Recorded", "Answer call?", "+123456789", "Example contact"}) {
            assert CommandLabels.text(ui, key) == key;
        }
        assert "Voice control".equals(CommandLabels.text(null, "Voice control"));
        for (SonyUi.Language failure : new SonyUi.Language[]{
                null, id -> null, id -> "", id -> " \n",
                id -> { throw new IOException(); }, id -> { throw new IllegalStateException(); }}) {
            ui.artwork.language = failure;
            for (String key : new String[]{"Voice control", "Erase all", "Speak now", "Save"}) {
                assert CommandLabels.text(ui, key) == key;
            }
        }
        System.out.println("PASS " + keys.size() + " original slots, single-line prompts, "
                + "five aliases, six packs and unchanged fallbacks");
    }
}
