package dev.k770.nativeui.phone;

import dev.k770.nativeui.OriginalLanguage;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;

public final class VideoCallLabelsTest {
    private static final int[] SLOTS = {
        240, 243, 617, 933, 941, 975, 987, 1928, 1968, 2158, 2166, 2169, 2174, 2194,
        2196, 2198, 2201, 2204, 2209, 2232, 2238, 2242, 2243, 2244, 2245, 2247, 2250, 2261,
        2270, 2271, 2288, 2291, 2431, 2451, 2459, 2469, 2542, 2558, 2592, 2731, 2976, 3072,
        3232, 3522, 3642, 3684, 3991, 3997, 3998, 3999, 4005, 4008, 4012, 4013, 4018, 4019,
        4020, 4021, 4022, 4025, 4030, 4031, 4034, 4035, 4036, 4038, 4040, 4041, 4042, 4044,
        4045, 4046, 4052, 4054, 4058, 4059, 4061, 4063, 4065, 4067, 4069, 4073, 4075, 4079,
        4081, 4082, 4085, 4086, 4087, 4088, 4835, 5523, 5760, 8155, 8156, 8157, 8158, 8362
    };

    private static OriginalLanguage load(String path, String tag) throws IOException {
        return OriginalLanguage.parse(Files.readAllBytes(Paths.get(path, tag + ".lng")));
    }

    private static void check(SonyUi ui, OriginalLanguage pack, String tag, int id, String key)
            throws IOException {
        String expected = pack.slot(id).text;
        boolean blank = tag.equals("az") && (id == 243 || id == 5760);
        assert expected.trim().isEmpty() == blank : tag + " blank slot " + id;
        int[] seen = {-1};
        ui.artwork.language = slot -> {
            seen[0] = slot;
            return pack.slot(slot).text;
        };
        String actual = VideoCallLabels.text(ui, key);
        assert seen[0] == id : key + " looked up " + seen[0] + " instead of " + id;
        assert blank ? actual == key : expected.equals(actual) : tag + " " + id + " " + key;
    }

    public static void main(String[] args) throws IOException {
        SonyUi ui = new SonyUi();
        OriginalLanguage en = load(args[0], "en");
        for (String tag : new String[]{"en", "ar", "az", "ru", "tr", "uk"}) {
            OriginalLanguage pack = load(args[0], tag);
            assert pack.slot(4024).text.equals(pack.slot(4035).text) : tag + " entry help";
            for (int id : SLOTS) check(ui, pack, tag, id, en.slot(id).text);
            check(ui, pack, tag, 4030, "Enter number");
            check(ui, pack, tag, 3072, "Loading...");
            check(ui, pack, tag, 2469, "Number not allowed");
            check(ui, pack, tag, 5760, "Invalid number.");
            check(ui, pack, tag, 8155, "Video call diverted");
            check(ui, pack, tag, 8157, "3G network currently not available");
        }

        ui.artwork.language = id -> { throw new AssertionError("Unexpected lookup " + id); };
        for (String key : new String[]{null, "", "video call", " Select ", "Video apps", "Video account enabled",
                "No video account", "+123456789", "Example contact"}) {
            assert VideoCallLabels.text(ui, key) == key;
        }
        assert "Video call".equals(VideoCallLabels.text(null, "Video call"));
        for (SonyUi.Language failure : new SonyUi.Language[]{
                null, id -> null, id -> "", id -> " \n",
                id -> { throw new IOException(); }, id -> { throw new IllegalStateException(); }}) {
            ui.artwork.language = failure;
            for (String key : new String[]{"Video call", "Enter number", "Contacts look-up", "Call"}) {
                assert VideoCallLabels.text(ui, key) == key;
            }
        }
        System.out.println("PASS " + SLOTS.length + " original slots, six aliases, six packs, "
                + "entry help and unchanged fallbacks");
    }
}
