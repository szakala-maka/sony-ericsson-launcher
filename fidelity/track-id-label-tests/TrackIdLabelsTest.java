package dev.k770.nativeui.media;

import dev.k770.nativeui.OriginalLanguage;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;

public final class TrackIdLabelsTest {
    private static final int[] DIRECT = {
        257, 939, 978, 2051, 2072, 2166, 2192, 2193, 2194, 2209, 2232, 2238, 2243,
        2250, 2270, 2279, 2291, 2558, 2976, 3670, 3770, 4096, 4101, 4105, 4182,
        4185, 4194, 4232, 4234, 4236, 4237, 5952, 6449, 6979, 7220, 7221, 7222,
        7223, 7227, 7230, 7516, 7592, 7593, 7594, 8362, 8717
    };

    private static OriginalLanguage load(String path, String tag) throws IOException {
        return OriginalLanguage.parse(Files.readAllBytes(Paths.get(path, tag + ".lng")));
    }

    private final SonyUi ui = new SonyUi();

    private void check(String tag, OriginalLanguage pack, int id, String key) throws IOException {
        int expectedId = id == 7227 && tag.equals("ar") ? 6979 : id;
        String expected = pack.slot(expectedId).text;
        boolean blank = tag.equals("az") && id == 5952;
        assert expected.trim().isEmpty() == blank : tag + " " + id;
        int[] seen = {-1};
        ui.artwork.language = slot -> {
            assert slot == id || slot == expectedId : key + " unexpected slot " + slot;
            seen[0] = slot;
            return pack.slot(slot).text;
        };
        String actual = TrackIdLabels.text(ui, key);
        assert seen[0] == expectedId : tag + " " + key + " read " + seen[0];
        assert blank ? key == actual : expected.equals(actual) : tag + " " + key;
    }

    private void run(String path) throws IOException {
        OriginalLanguage en = load(path, "en");
        assert "TrackID™".equals(en.slot(3770).text);
        assert "Press Info to find out how.".equals(en.slot(7221).text);
        assert "Hear a song you want to know more about?".equals(en.slot(7222).text);
        assert "Press Start to identify music".equals(en.slot(7223).text);
        assert "Sampling music. Please wait.".equals(en.slot(7227).text);
        assert "Start".equals(en.slot(7230).text);
        for (String tag : new String[]{"en", "tr", "ru", "ar", "uk", "az"}) {
            OriginalLanguage pack = load(path, tag);
            for (int id : DIRECT) check(tag, pack, id, en.slot(id).text);
            check(tag, pack, 2051, "Identify");
            check(tag, pack, 2558, "No match");
            check(tag, pack, 7593, "History list empty");
        }

        ui.artwork.language = id -> { throw new AssertionError("Unexpected lookup " + id); };
        for (String key : new String[]{null, "", "start", " Start ", "Local matches only", "Down: Local options",
                "Android microphone permission", "song.mp3", "Waiting for response"}) {
            assert TrackIdLabels.text(ui, key) == key;
        }
        assert "Start".equals(TrackIdLabels.text(null, "Start"));
        for (SonyUi.Language failure : new SonyUi.Language[]{
                null, id -> null, id -> "", id -> " \n",
                id -> { throw new IOException(); }, id -> { throw new IllegalStateException(); }}) {
            ui.artwork.language = failure;
            for (String key : new String[]{"Start", "Identify", "No match", "Sampling music. Please wait."}) {
                assert TrackIdLabels.text(ui, key) == key;
            }
        }
        System.out.println("PASS " + DIRECT.length + " original keys, 3 aliases, six live packs"
                + ", local sampling status and unchanged fallbacks");
    }

    public static void main(String[] args) throws IOException {
        new TrackIdLabelsTest().run(args[0]);
    }
}
