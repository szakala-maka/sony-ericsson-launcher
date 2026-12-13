package dev.k770.nativeui.phone;

import dev.k770.nativeui.OriginalLanguage;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;

public final class VCardLabelsTest {
    private static final int[] SLOTS = {
        1126, 2158, 2166, 2169, 2194, 2196, 2218, 2222, 2232, 2238, 2243, 2245, 2264, 2268,
        2270, 2273, 2283, 2286, 2288, 2291, 2348, 2349, 2350, 2352, 2364, 2365, 2371, 2372,
        2374, 2379, 2380, 2401, 2415, 2416, 2418, 2425, 2454, 2455, 2486, 2487, 2490, 2491,
        2504, 2507, 2524, 2525, 2527, 2529, 2541, 2542, 2559, 2597, 2602, 2603, 2612, 2616,
        2617, 2652, 2654, 2655, 2659, 2677, 2679, 2681, 2682, 2683, 2690, 2692, 2693, 2694,
        2695, 2696, 2697, 2698, 2699, 2700, 2713, 2716, 2717, 2718, 2976, 3061, 3122, 3224,
        3228, 3229, 3230, 3231, 3232, 3233, 3236, 4399, 5313, 5314, 5315, 5317
    };

    private static OriginalLanguage load(String path, String tag) throws IOException {
        return OriginalLanguage.parse(Files.readAllBytes(Paths.get(path, tag + ".lng")));
    }

    public static void main(String[] args) throws IOException {
        SonyUi ui = new SonyUi();
        OriginalLanguage en = load(args[0], "en");
        for (String tag : new String[]{"en", "ar", "az", "ru", "tr", "uk"}) {
            OriginalLanguage pack = load(args[0], tag);
            for (int id : SLOTS) {
                String key = en.slot(id).text;
                String expected = pack.slot(id).text;
                assert !expected.trim().isEmpty() : tag + " empty slot " + id;
                int[] seen = {-1};
                ui.artwork.language = slot -> {
                    seen[0] = slot;
                    return pack.slot(slot).text;
                };
                String actual = VCardLabels.text(ui, key);
                assert seen[0] == id : key + " requested " + seen[0] + " instead of " + id;
                assert expected.equals(actual) : tag + " slot " + id + " for " + key;
            }
        }

        ui.artwork.language = id -> { throw new AssertionError("Unexpected lookup " + id); };
        for (String key : new String[]{null, "", "send contact", " Select ", "Save to file",
                "Send as text", "Share vCard", "Contact.vcf", "Example contact", "+123456789"}) {
            assert VCardLabels.text(ui, key) == key : key;
        }
        for (String key : new String[]{"Send contact", "Name:", "Name", "Business card", "Import"}) {
            assert VCardLabels.text(null, key) == key;
            for (SonyUi.Language failure : new SonyUi.Language[]{
                    null, id -> null, id -> "", id -> " \n\t",
                    id -> { throw new IOException(); }, id -> { throw new IllegalStateException(); }}) {
                ui.artwork.language = failure;
                assert VCardLabels.text(ui, key) == key : key;
            }
        }
        System.out.println("PASS " + SLOTS.length + " vCard labels across six packs and unchanged fallbacks");
    }
}
