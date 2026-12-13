package dev.k770.nativeui.media;

import dev.k770.nativeui.OriginalLanguage;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;

public final class TrackSearchLabelsTest {
    private static final int[] SLOTS = {
        530, 1065, 2072, 2166, 2194, 2196, 2232, 2243, 2250, 2270, 2558,
        2976, 3635, 4096, 4099, 4101, 4154, 4194, 4234, 6863, 8362
    };

    private static OriginalLanguage load(String path, String tag) throws IOException {
        return OriginalLanguage.parse(Files.readAllBytes(Paths.get(path, tag + ".lng")));
    }

    public static void main(String[] args) throws IOException {
        SonyUi ui = new SonyUi();
        OriginalLanguage en = load(args[0], "en");
        for (int id = 0; id < en.resourceCount(); id++) {
            String label = en.slot(id).text.trim().replaceAll("\\s+", " ");
            assert !"Search tracks".equalsIgnoreCase(label) : id;
            assert !"Search results".equalsIgnoreCase(label) : id;
        }

        for (String tag : new String[]{"en", "ar", "az", "ru", "tr", "uk"}) {
            OriginalLanguage pack = load(args[0], tag);
            int[] seen = {-1};
            ui.artwork.language = id -> {
                seen[0] = id;
                return pack.slot(id).text;
            };
            for (int id : SLOTS) {
                String key = en.slot(id).text;
                String expected = pack.slot(id).text;
                boolean blank = tag.equals("az") && id == 1065;
                assert expected.trim().isEmpty() == blank : tag + " " + key;
                seen[0] = -1;
                String actual = TrackSearchLabels.text(ui, key);
                assert seen[0] == id : tag + " " + key + " read slot " + seen[0];
                assert (blank ? key : expected).equals(actual) : tag + " " + key;
            }
            if (tag.equals("uk")) {
                assert "Відсутні\nрезультати\nпошуку".equals(TrackSearchLabels.text(ui, "No matches"));
            }
        }
        System.out.println("PASS 21 exact slots across six K770 packs including blank az 1065");

        ui.artwork.language = id -> { throw new AssertionError("Unexpected lookup " + id); };
        for (String key : new String[]{"Search tracks", "Search results", "find", "", null}) {
            assert TrackSearchLabels.text(ui, key) == key;
        }
        assert "Find".equals(TrackSearchLabels.text(null, "Find"));
        for (String value : new String[]{null, "", " \t\n"}) {
            ui.artwork.language = id -> value;
            assert "Find".equals(TrackSearchLabels.text(ui, "Find"));
        }
        ui.artwork.language = id -> { throw new IOException(); };
        assert "Search".equals(TrackSearchLabels.text(ui, "Search"));
        ui.artwork.language = id -> { throw new IllegalStateException(); };
        assert "Search".equals(TrackSearchLabels.text(ui, "Search"));
        System.out.println("PASS unsupported labels, missing values and language read failures");
    }
}
