package dev.k770.nativeui.imaging;

import dev.k770.nativeui.OriginalLanguage;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;

public final class CameraLabelsTest {
    // Read the English keys from the handset assets, including long tips and the trademark.
    private static final int[] DIRECT = {
        641, 646, 648, 651, 658, 661, 662, 663, 664, 665, 670, 672, 673, 674, 677,
        684, 685, 686, 687, 688, 689, 691, 692, 731, 732, 733, 734, 746, 747, 751,
        752, 753, 754, 755, 756, 774, 785, 788, 790, 796, 803, 845, 1099, 1440,
        2166, 2204, 2232, 2238, 2242, 2243, 2244, 2245, 2256, 2270, 2291, 2976,
        3403, 3432, 3696, 4003, 4065, 4263, 4770, 5523, 6175, 6265, 6449, 6979, 7008, 7324,
        7325, 7326, 7341, 7342, 7353, 7980, 8172, 8178, 8179, 8180, 8183, 8184,
        8186, 8193, 8194, 8195, 8196, 8197, 8200, 8717
    };

    private static OriginalLanguage load(String path, String tag) throws IOException {
        return OriginalLanguage.parse(Files.readAllBytes(Paths.get(path, tag + ".lng")));
    }

    public static void main(String[] args) throws IOException {
        SonyUi ui = new SonyUi();
        CameraLabels labels = new CameraLabels(ui);
        OriginalLanguage en = load(args[0], "en");
        String[] tags = {"en", "tr", "ru", "ar", "uk", "az"};
        String[] ten = {"10 sec.", "10 san.", "10 сек", "10 ثوان", "10 сек.", "10 san."};
        for (int i = 0; i < tags.length; i++) {
            String tag = tags[i];
            OriginalLanguage pack = load(args[0], tag);
            int[] lastId = {-1};
            ui.artwork.language = id -> {
                lastId[0] = id;
                return pack.slot(id).text;
            };
            for (int expected : DIRECT) {
                String key = en.slot(expected).text;
                String value = pack.slot(expected).text;
                assert !value.trim().isEmpty() : tag + " blank " + expected;
                assert value.equals(labels.text(key)) : tag + " " + key;
                assert lastId[0] == expected : key + " looked up " + lastId[0];
            }
            assert pack.slot(1440).text.equals(labels.text("Capture"));
            assert pack.slot(3696).text.equals(labels.text("PhotoDJ"));
            assert pack.slot(7980).text.equals(labels.text("2 seconds"));
            assert ten[i].equals(labels.text("10 seconds")) : tag;
            String reset = pack.slot(6175).text + (tag.equals("ar") ? "؟" : "?");
            assert reset.equals(labels.text("Reset settings?")) : tag;
        }

        ui.artwork.language = id -> { throw new AssertionError("Unexpected lookup " + id); };
        for (String key : new String[]{null, "", "Grid", "Front camera", "Main camera",
                "Video camera", "Self-timer", "Shade", "Twilight", "Warm fluorescent",
                "Posterize", "Aqua", "Camera unavailable (3)", "camera", " Camera "}) {
            assert key == labels.text(key) : key;
        }
        assert "Camera".equals(new CameraLabels(null).text("Camera"));
        for (SonyUi.Language failure : new SonyUi.Language[]{
                null, id -> null, id -> "", id -> " \n",
                id -> { throw new IOException(); }, id -> { throw new IllegalStateException(); }}) {
            ui.artwork.language = failure;
            for (String key : new String[]{"Camera", "PhotoDJ", "10 seconds", "Reset settings?"}) {
                assert key == labels.text(key) : key;
            }
        }
        ui.artwork.language = id -> "unexpected duration";
        assert "10 seconds".equals(labels.text("10 seconds"));
        System.out.println("PASS " + DIRECT.length + " direct keys, 3 aliases, 2 composed labels"
                + " across six live packs and unchanged fallbacks");
    }
}
