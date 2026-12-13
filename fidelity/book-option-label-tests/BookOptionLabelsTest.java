package dev.k770.nativeui.phone;

import dev.k770.nativeui.OriginalLanguage;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;

public final class BookOptionLabelsTest {
    // Menu row slot, help slot (zero when absent). Keep firmware order within each table.
    private static final int[][] ROWS = {
        {2681,2680}, {2687,2685}, {2529,2526}, {2486,2484}, {2677,0}, {2679,0}, {2352,0},
        {2659,0}, {2418,0}, {2401,0},
        {2468,2467}, {2536,2535}, {2660,0}, {1881,1880},
        {2354,2353}, {2538,2537}, {2363,2362}, {2615,0}, {2361,2360}, {2638,2637},
        {2497,2496}, {2446,2445}, {2594,2593}, {2654,2653}, {2385,2384}, {2540,2539},
        {2662,2661}, {2492,0}, {2494,0}, {2501,0}
    };

    private static final int[] LABELS = {
        2613, 2209, 2158, 2161, 2166, 2193, 2196, 2238, 2243, 2264, 2270, 2288, 2291, 2976,
        2392, 2402, 2527, 2528, 2652, 2470, 2530, 2531, 2532, 2533, 2534, 2376,
        2610, 2514, 2519, 2674, 2598, 2599, 3227, 3226, 2676, 2502, 2503, 2500,
        1887, 2557, 2561, 2563, 2558
    };

    private static OriginalLanguage load(String path, String tag) throws IOException {
        return OriginalLanguage.parse(Files.readAllBytes(Paths.get(path, tag + ".lng")));
    }

    private static void check(SonyUi ui, OriginalLanguage pack, String key, int slot, int help)
            throws IOException {
        ui.artwork.language = id -> {
            assert id == slot : key + " label slot " + id + " expected " + slot;
            return pack.slot(id).text;
        };
        String expected = pack.slot(slot).text;
        assert !expected.trim().isEmpty() : "blank label " + slot;
        assert expected.equals(BookOptionLabels.text(ui, key)) : pack.languageName + " " + key;

        ui.artwork.language = id -> {
            assert help != 0 && id == help : key + " help slot " + id + " expected " + help;
            return pack.slot(id).text;
        };
        String prompt = help == 0 ? "" : pack.slot(help).text;
        assert help == 0 || !prompt.trim().isEmpty() : "blank help " + help;
        assert prompt.equals(BookOptionLabels.info(ui, key)) : pack.languageName + " help " + key;
    }

    public static void main(String[] args) throws IOException {
        SonyUi ui = new SonyUi();
        OriginalLanguage en = load(args[0], "en");
        for (String tag : new String[]{"en", "ar", "az", "ru", "tr", "uk"}) {
            OriginalLanguage pack = load(args[0], tag);
            for (int[] row : ROWS) check(ui, pack, en.slot(row[0]).text, row[0], row[1]);
            for (int id : LABELS) check(ui, pack, en.slot(id).text, id, 0);
            check(ui, pack, "Mine", 2529, 2526);
            check(ui, pack, "Own numbers", 2536, 2535);
            check(ui, pack, "Emergency numbers", 1881, 1880);
            check(ui, pack, "Delete business card?", 2402, 0);
            check(ui, pack, "Business card saved", 2527, 0);
            check(ui, pack, "Business card sent", 2528, 0);
            check(ui, pack, "No contacts", 1887, 0);
            check(ui, pack, "No emergency numbers", 1887, 0);
            check(ui, pack, "No numbers", 2557, 0);
            check(ui, pack, "No service numbers", 2561, 0);
            check(ui, pack, "No service numbers defined by network operator", 2561, 0);
            check(ui, pack, "No SIM contacts", 2563, 0);
        }

        ui.artwork.language = id -> { throw new AssertionError("Unexpected lookup " + id); };
        for (String key : new String[]{null, "", " Sort order", "my numbers", "Example", "+12345"}) {
            assert BookOptionLabels.text(ui, key) == key : key;
            assert BookOptionLabels.info(ui, key).isEmpty() : key;
        }
        for (String key : new String[]{"Mine", "Groups", "Sort order", "Info", "Select"}) {
            assert BookOptionLabels.text(null, key) == key;
            assert BookOptionLabels.info(null, key).isEmpty();
            for (SonyUi.Language failure : new SonyUi.Language[]{
                    null, id -> null, id -> "", id -> " \n\t",
                    id -> { throw new IOException(); }, id -> { throw new IllegalStateException(); }}) {
                ui.artwork.language = failure;
                assert BookOptionLabels.text(ui, key) == key : key;
                assert BookOptionLabels.info(ui, key).isEmpty() : key;
            }
        }
        System.out.println("PASS Contacts Options labels, aliases, Info links and fallbacks in six packs");
    }
}
