package dev.k770.nativeui.mms;

import dev.k770.nativeui.OriginalLanguage;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;

public final class MmsSettingsLabelsTest {
    private static final int[] SLOTS = {
        3663, 3659, 3664, 4928, 4923, 4925, 4922, 4924, 4927, 3951, 4455, 6700, 4709,
        3858, 3853, 3854, 3856, 3852, 3857, 3846, 3908, 3909, 445,
        4883, 4862, 4876, 4874, 4871, 4869, 4870, 4884, 4878,
        3876, 3872, 3878, 3875, 3959, 3953, 3955, 3957, 3928, 3923, 3927, 3978, 3987, 6716,
        2158, 2976, 2166, 2169, 2193, 2194, 2196, 2209, 2222, 2232, 2238, 2243, 2264,
        4781, 7008, 2270, 2279, 2283, 2291
    };

    private static OriginalLanguage load(String path, String tag) throws IOException {
        return OriginalLanguage.parse(Files.readAllBytes(Paths.get(path, tag + ".lng")));
    }

    public static void main(String[] args) throws IOException {
        SonyUi ui = new SonyUi();
        OriginalLanguage en = load(args[0], "en");
        for (String tag : new String[]{"en", "ar", "az", "ru", "tr", "uk"}) {
            OriginalLanguage pack = load(args[0], tag);
            int[] lastId = {-1};
            ui.artwork.language = id -> {
                lastId[0] = id;
                return pack.slot(id).text;
            };
            for (int id : SLOTS) {
                String key = en.slot(id).text;
                String value = pack.slot(id).text;
                assert !value.trim().isEmpty() : tag + " blank " + id;
                assert value.equals(MmsSettingsLabels.text(ui, key)) : tag + " " + key;
                assert lastId[0] == id : key + " looked up " + lastId[0];
            }
        }

        ui.artwork.language = id -> { throw new AssertionError("Unexpected lookup " + id); };
        for (String key : new String[]{null, "", "auto download", "Always ", " Anonymous",
                "12 Hours", "Network max", "Mark all", "Filtered MMS"}) {
            assert MmsSettingsLabels.text(ui, key) == key : key;
        }
        String key = "Accept messages";
        assert MmsSettingsLabels.text(null, key) == key;
        for (SonyUi.Language failure : new SonyUi.Language[]{
                null, id -> null, id -> "", id -> " \n",
                id -> { throw new IOException(); }, id -> { throw new IllegalStateException(); }}) {
            ui.artwork.language = failure;
            assert MmsSettingsLabels.text(ui, key) == key;
        }
        System.out.println("PASS " + SLOTS.length + " exact MMS settings keys across six packs"
                + " and unchanged fallbacks");
    }
}
