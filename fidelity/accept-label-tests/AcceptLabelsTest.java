package dev.k770.nativeui.phone;

import dev.k770.nativeui.OriginalLanguage;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;

public final class AcceptLabelsTest {
    private static final int[] SLOTS = {
        933, 978, 1872, 1887, 2158, 2166, 2169, 2192, 2193, 2194, 2196, 2204, 2209, 2222,
        2232, 2234, 2238, 2243, 2247, 2250, 2264, 2270, 2283, 2288, 2291, 2379, 2414, 2431,
        2451, 2459, 2469, 2486, 2541, 2542, 2546, 2558, 2592, 2595, 2731, 2756, 2976, 3232,
        3631, 3684, 3699, 3700, 3723, 3724, 4030, 4031, 4781, 5634, 5656, 5744, 5760, 6261,
        6262, 6263, 6264, 6265, 6266, 6267, 6268, 6269, 6270, 7440, 7811, 8715
    };

    private static OriginalLanguage load(String path, String tag) throws IOException {
        return OriginalLanguage.parse(Files.readAllBytes(Paths.get(path, tag + ".lng")));
    }

    private static void check(SonyUi ui, OriginalLanguage pack, String tag, int id, String key)
            throws IOException {
        String expected = pack.slot(id).text;
        boolean blank = tag.equals("az") && (id == 5744 || id == 5760);
        assert expected.trim().isEmpty() == blank : tag + " unexpected content at " + id;
        int[] seen = {-1};
        ui.artwork.language = slot -> {
            seen[0] = slot;
            return pack.slot(slot).text;
        };
        String actual = AcceptLabels.text(ui, key);
        assert seen[0] == id : key + " looked up " + seen[0] + " instead of " + id;
        assert blank ? actual == key : expected.equals(actual) : tag + " " + id + " " + key;
    }

    public static void main(String[] args) throws IOException {
        SonyUi ui = new SonyUi();
        OriginalLanguage en = load(args[0], "en");
        for (String tag : new String[]{"en", "ar", "az", "ru", "tr", "uk"}) {
            OriginalLanguage pack = load(args[0], tag);
            for (int id : SLOTS) {
                String key = en.slot(id).text;
                check(ui, pack, tag, id, key);
                if (key.contains("\n")) check(ui, pack, tag, id, key.replace('\n', ' ').trim());
            }
            check(ui, pack, tag, 4030, "Enter number");
            check(ui, pack, tag, 5760, "Invalid number");
        }

        ui.artwork.language = id -> { throw new AssertionError("Unexpected lookup " + id); };
        for (String key : new String[]{null, "", "accept calls", " New ", "Only from\nlist",
                "Example contact", "+123456789", "Accept calls?"}) {
            assert AcceptLabels.text(ui, key) == key;
        }
        assert "Accept calls".equals(AcceptLabels.text(null, "Accept calls"));
        for (SonyUi.Language failure : new SonyUi.Language[]{
                null, id -> null, id -> "", id -> " \n",
                id -> { throw new IOException(); }, id -> { throw new IllegalStateException(); }}) {
            ui.artwork.language = failure;
            for (String key : new String[]{"Accept calls", "Only calls in list accepted",
                    "Enter number", "Invalid number", "Select"}) {
                assert AcceptLabels.text(ui, key) == key;
            }
        }
        System.out.println("PASS " + SLOTS.length + " original slots, single-line prompts, "
                + "two aliases, six packs and unchanged fallbacks");
    }
}
