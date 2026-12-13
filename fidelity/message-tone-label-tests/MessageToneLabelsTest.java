package dev.k770.nativeui.messages;

import dev.k770.nativeui.OriginalLanguage;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;

public final class MessageToneLabelsTest {
    private static final int[] SLOTS = {
        3636, 999, 4284, 4285, 4286, 4287, 4288, 4289, 4600, 4601, 4602, 3663, 6356, 6380, 4769,
        2270, 4749, 2249, 2279, 2976, 2244, 2242, 2264, 2166, 2291, 2238, 2204, 2209, 2243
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
                String value = pack.slot(id).text;
                assert value.trim().isEmpty() == ("az".equals(tag) && id == 4602) : tag + " " + id;
                int[] lookups = {0};
                ui.artwork.language = requested -> {
                    assert requested == id : key + " looked up " + requested;
                    lookups[0]++;
                    return pack.slot(requested).text;
                };
                String expected = value.trim().isEmpty() ? key : value;
                assert expected.equals(MessageToneLabels.text(ui, key)) : tag + " " + key;
                assert lookups[0] == 1 : key;
                if (id >= 4284 && id <= 4289) {
                    int number = id - 4283;
                    assert key.equals("Message alert " + number) : key;
                    assert expected.equals(MessageToneLabels.text(ui, "Message alert" + number)) : tag + " " + id;
                    assert lookups[0] == 2 : number;
                }
            }
        }

        ui.artwork.language = id -> { throw new AssertionError("Unexpected slot " + id); };
        for (String key : new String[]{null, "", "click", " Message alert", "Message alert0",
                "Message alert7", "Message alert 01", "Message alert 1 ", "Drops message",
                "messageclick.3gp", "messagealert1.3gp"}) {
            assert MessageToneLabels.text(ui, key) == key : key;
        }
        for (String key : new String[]{"Click", "Message alert1", "Message alert 1", "Play"}) {
            assert MessageToneLabels.text(null, key) == key;
            for (SonyUi.Language failure : new SonyUi.Language[]{
                    null, id -> null, id -> "", id -> " \n",
                    id -> { throw new IOException(); }, id -> { throw new IllegalStateException(); }}) {
                ui.artwork.language = failure;
                assert MessageToneLabels.text(ui, key) == key : key;
            }
        }
        System.out.println("PASS " + SLOTS.length + " message tone slots, six compact aliases,"
                + " six packs and English fallbacks");
    }
}
