package dev.k770.nativeui.mms;

import dev.k770.nativeui.OriginalLanguage;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;

public final class VoiceLabelsTest {
    private static final int[] DIRECT = {
        243, 811, 939, 1341, 2166, 2204, 2211, 2232, 2238, 2243, 2245, 2249, 2250,
        2270, 2291, 2976, 3645, 3864, 4143, 4144, 4595, 4714, 4760, 4770, 4788,
        4806, 4834, 4835, 4837, 4890, 5860, 6449, 6493, 6526, 6533, 6578, 6579,
        6596, 6597, 6601, 6602, 6625, 6745, 6975, 6976, 6977, 6978, 6979, 6980,
        6981, 6982, 6983, 6984, 6985, 6986, 6987, 6988, 7008, 8717
    };

    private static OriginalLanguage load(String path, String tag) throws IOException {
        return OriginalLanguage.parse(Files.readAllBytes(Paths.get(path, tag + ".lng")));
    }

    private final SonyUi ui = new SonyUi();
    private final VoiceLabels labels = new VoiceLabels(ui);

    private void check(String tag, OriginalLanguage pack, int id, String... keys) throws IOException {
        String expected = pack.slot(id).text;
        boolean blank = tag.equals("az") && (id == 243 || id == 3864 || id == 5860);
        assert expected.trim().isEmpty() == blank : tag + " " + id;
        for (String key : keys) {
            int[] seen = {-1};
            ui.artwork.language = slot -> {
                seen[0] = slot;
                return pack.slot(slot).text;
            };
            String result = labels.text(key);
            assert seen[0] == id : key + " looked up " + seen[0];
            assert blank ? key == result : expected.equals(result) : tag + " " + key;
        }
    }

    private void run(String path) throws IOException {
        OriginalLanguage en = load(path, "en");
        for (String tag : new String[]{"en", "tr", "ru", "ar", "uk", "az"}) {
            OriginalLanguage pack = load(path, tag);
            for (int id : DIRECT) check(tag, pack, id, en.slot(id).text);
            check(tag, pack, 6976, "Listen");
            check(tag, pack, 6977, "New recording", "Record again", "New sound");
            check(tag, pack, 6983, "Seconds remaining:");
            check(tag, pack, 6533, "Discard recording?");
            check(tag, pack, 5860, "Ready");
            check(tag, pack, 1341, "Time left");
            check(tag, pack, 4144, "Recording failed");
            check(tag, pack, 7008, "Recording saved");
            check(tag, pack, 4714, "Recording cancelled");
            check(tag, pack, 4143, "Playback unavailable");
        }
        ui.artwork.language = id -> { throw new AssertionError("Unexpected lookup " + id); };
        for (String key : new String[]{null, "", "voice message", " Play ", "Take 1.amr"}) {
            assert labels.text(key) == key;
        }
        assert "Record".equals(new VoiceLabels(null).text("Record"));
        for (SonyUi.Language failure : new SonyUi.Language[]{
                null, id -> null, id -> "", id -> " \n",
                id -> { throw new IOException(); }, id -> { throw new IllegalStateException(); }}) {
            ui.artwork.language = failure;
            for (String key : new String[]{"Voice message", "Record again", "Discard recording?"}) {
                assert labels.text(key) == key;
            }
        }
        System.out.println("PASS " + DIRECT.length + " original keys, 12 aliases, six live packs"
                + " and unchanged fallbacks");
    }

    public static void main(String[] args) throws IOException {
        new VoiceLabelsTest().run(args[0]);
    }
}
