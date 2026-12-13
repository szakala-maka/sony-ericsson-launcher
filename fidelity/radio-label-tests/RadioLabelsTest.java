package dev.k770.nativeui.media;

import dev.k770.nativeui.OriginalLanguage;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.List;

public final class RadioLabelsTest {
    private static final int[] DIRECT = {
        243, 1077, 2029, 2031, 2034, 2035, 2037, 2045, 2067, 2068, 2072, 2073, 2074,
        2158, 2166, 2193, 2196, 2209, 2232, 2234, 2238, 2243, 2245, 2250, 2264,
        2270, 2291, 2558, 2976, 3104
    };
    private static final List<String> ABSENT = Arrays.asList(
            "Frequency", "Save channel", "Choose", "Android apps");

    private static OriginalLanguage load(String path, String tag) throws IOException {
        return OriginalLanguage.parse(Files.readAllBytes(Paths.get(path, tag + ".lng")));
    }

    private static void check(SonyUi ui, String tag, OriginalLanguage pack, int id, String key)
            throws IOException {
        String expected = pack.slot(id).text;
        boolean blank = tag.equals("az") && id == 243;
        assert expected.trim().isEmpty() == blank : tag + " " + id;
        int[] seen = {-1};
        ui.artwork.language = slot -> {
            seen[0] = slot;
            return pack.slot(slot).text;
        };
        String actual = RadioLabels.text(ui, key);
        assert seen[0] == id : tag + " " + key + " read " + seen[0];
        assert blank ? key == actual : expected.equals(actual) : tag + " " + key;
    }

    public static void main(String[] args) throws IOException {
        SonyUi ui = new SonyUi();
        OriginalLanguage en = load(args[0], "en");
        for (int id = 0; id < en.resourceCount(); id++) {
            assert !ABSENT.contains(en.slot(id).text) : "New exact label at " + id;
        }
        assert en.slot(2083).text.contains("The cord works as a radio antenna.");
        for (String tag : new String[]{"en", "tr", "ru", "ar", "uk", "az"}) {
            OriginalLanguage pack = load(args[0], tag);
            for (int id : DIRECT) check(ui, tag, pack, id, en.slot(id).text);
            check(ui, tag, pack, 2083, "Antenna");
        }

        ui.artwork.language = id -> { throw new AssertionError("Unexpected lookup " + id); };
        for (String key : ABSENT) assert RadioLabels.text(ui, key) == key;
        for (String key : new String[]{null, "", "radio", " Radio ", "101.7", "My station"}) {
            assert RadioLabels.text(ui, key) == key;
        }
        assert "Radio".equals(RadioLabels.text(null, "Radio"));
        for (SonyUi.Language failure : new SonyUi.Language[]{
                null, id -> null, id -> "", id -> " \n",
                id -> { throw new IOException(); }, id -> { throw new IllegalStateException(); }}) {
            ui.artwork.language = failure;
            for (String key : new String[]{"Radio", "Remove", "Antenna"}) {
                assert RadioLabels.text(ui, key) == key;
            }
        }
        System.out.println("PASS " + DIRECT.length + " exact labels and Antenna in six packs,"
                + " four absent labels, blank az Remove and unavailable language fallbacks");
    }
}
