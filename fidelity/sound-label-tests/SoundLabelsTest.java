package dev.k770.nativeui.files;

import dev.k770.nativeui.OriginalLanguage;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.HashSet;
import java.util.Set;

public final class SoundLabelsTest {
    private static final int[] SLOTS = {
        357, 845, 1058, 1094, 1095, 1097, 1189, 1190, 1217, 1219, 1274, 1286, 1306,
        1307, 1348, 1399, 1421, 1426, 2166, 2232, 2242, 2243, 2244, 2249, 2270,
        2976, 3072, 3937, 4110, 4131, 4142, 4143, 4145, 4147, 4157, 4184, 4189,
        4191, 4209, 4210, 4211, 4212, 4213, 4225, 4231, 4240, 6077, 6080, 6601,
        6904, 6978, 6986, 7709, 7776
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
                assert !expected.trim().isEmpty() : tag + " blank slot " + id;
                ui.artwork.language = requested -> {
                    assert requested == id : key + " looked up " + requested + " instead of " + id;
                    return pack.slot(requested).text;
                };
                assert expected.equals(SoundLabels.text(ui, key)) : tag + " slot " + id + " for " + key;
            }
        }

        Set<String> english = new HashSet<>();
        for (int id = 0; id < en.resourceCount(); id++) english.add(en.slot(id).text);
        ui.artwork.language = id -> { throw new AssertionError("Unexpected lookup " + id); };
        for (String key : new String[]{"Play sound", "Rewind", "Fast forward", "Open with",
                "Unsupported file", "Cannot play this sound", "Media file not found"}) {
            assert !english.contains(key) : "Recheck new English resource for " + key;
            assert SoundLabels.text(ui, key) == key : key;
        }
        for (String key : new String[]{null, "", "play", " Play ", "Play.mp3", "Track 01"}) {
            assert SoundLabels.text(ui, key) == key : key;
        }
        for (String key : new String[]{"Sounds", "Play", "Cannot play this file"}) {
            assert SoundLabels.text(null, key) == key;
            for (SonyUi.Language failed : new SonyUi.Language[]{
                    null, id -> null, id -> "", id -> "\t \n",
                    id -> { throw new IOException(); }, id -> { throw new IllegalStateException(); }}) {
                ui.artwork.language = failed;
                assert SoundLabels.text(ui, key) == key : key;
            }
        }
        System.out.println("PASS " + SLOTS.length + " sound labels in six packs, exact keys and fallbacks");
    }
}
