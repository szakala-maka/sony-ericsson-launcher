package dev.k770.nativeui.remote;

import dev.k770.nativeui.OriginalLanguage;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;

public final class RemoteLabelsTest {
    private static final int[] SLOTS = {
        106, 108, 110, 120, 124, 125, 127, 128, 130, 131, 132, 133, 143, 147, 148, 149,
        151, 158, 170, 171, 180, 183, 189, 195, 199, 204, 205, 208, 210, 220, 226, 236,
        240, 248, 250, 255, 257, 259, 264, 282, 283, 284, 288, 2166, 2169, 2194, 2201,
        2204, 2209, 2232, 2238, 2243, 2250, 2270, 2278, 2279, 2288, 2291, 2976, 3511,
        3512, 3513, 3663, 4770, 6077, 6079, 6080, 8717
    };

    private static OriginalLanguage load(String path, String tag) throws IOException {
        return OriginalLanguage.parse(Files.readAllBytes(Paths.get(path, tag + ".lng")));
    }

    public static void main(String[] args) throws IOException {
        SonyUi ui = new SonyUi();
        OriginalLanguage en = load(args[0], "en");
        int aliases = 0;
        for (String tag : new String[]{"en", "ar", "az", "ru", "tr", "uk"}) {
            OriginalLanguage pack = load(args[0], tag);
            assert pack.slot(241).text.equals(pack.slot(3513).text) : tag + " title";
            for (int id : SLOTS) {
                String english = en.slot(id).text;
                String expected = pack.slot(id).text;
                boolean blank = tag.equals("az") && (id == 106 || id == 148 || id == 171
                        || id == 208 || id == 220 || id == 264);
                assert expected.trim().isEmpty() == blank : tag + " blank slot " + id;
                int[] seen = {-1};
                ui.artwork.language = slot -> {
                    seen[0] = slot;
                    return pack.slot(slot).text;
                };
                String value = RemoteLabels.text(ui, english);
                assert seen[0] == id : english + " looked up " + seen[0];
                assert blank ? value == english : expected.equals(value) : tag + " " + id;
                if (english.contains("\n")) {
                    if (tag.equals("en")) aliases++;
                    String single = english.replace('\n', ' ');
                    seen[0] = -1;
                    value = RemoteLabels.text(ui, single);
                    assert seen[0] == id : single + " looked up " + seen[0];
                    assert blank ? value == single : expected.equals(value) : tag + " " + single;
                }
            }
        }

        ui.artwork.language = slot -> { throw new AssertionError("Unexpected lookup " + slot); };
        for (String key : new String[]{null, "", "Desktop", "MediaPlayer", "Media player",
                "Presenter", " Select ", "remote control", "Unknown host"}) {
            assert RemoteLabels.text(ui, key) == key;
        }
        assert "Select".equals(RemoteLabels.text(null, "Select"));
        for (SonyUi.Language failure : new SonyUi.Language[]{
                null, id -> null, id -> "", id -> " \n",
                id -> { throw new IOException(); }, id -> { throw new IllegalStateException(); }}) {
            ui.artwork.language = failure;
            for (String key : new String[]{"Remote control", "Start remote control?", "Connect"}) {
                assert RemoteLabels.text(ui, key) == key;
            }
        }
        System.out.println("PASS " + SLOTS.length + " original slots, " + aliases
                + " single-line aliases, six packs, literal profile names and English fallbacks");
    }
}
