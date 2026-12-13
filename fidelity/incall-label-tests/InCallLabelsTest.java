package dev.k770.nativeui.phone;

import dev.k770.nativeui.OriginalLanguage;
import dev.k770.nativeui.SonyUi;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Objects;

public final class InCallLabelsTest {
    private static int checks;

    private static void equal(Object expected, Object actual, String context) {
        if (!Objects.equals(expected, actual)) {
            throw new AssertionError(context + " expected " + expected + ", got " + actual);
        }
        checks++;
    }

    private static void check(SonyUi ui, InCallLabels labels, String tag, int id,
                              String original, String... aliases) throws Exception {
        String expected = ui.pack.slot(id).text;
        if (tag.equals("en")) equal(original, expected, "English slot " + id);
        if (tag.equals("az") && id == 5818) {
            equal(" ", expected, "Azerbaijani placeholder");
            expected = original;
        }
        equal(false, expected.trim().isEmpty(), tag + " missing " + original);
        equal(expected, labels.t(original), tag + " " + original);
        equal(id, ui.last, original);
        for (String alias : aliases) {
            ui.last = -1;
            equal(expected, labels.t(alias), tag + " " + alias);
            equal(id, ui.last, alias);
        }
    }

    public static void main(String[] args) throws Exception {
        SonyUi ui = new SonyUi();
        InCallLabels labels = new InCallLabels(ui);
        for (String tag : new String[]{"en", "ar", "az", "ru", "tr", "uk"}) {
            ui.pack = OriginalLanguage.parse(Files.readAllBytes(Paths.get(args[0], tag + ".lng")));
            if (tag.equals("en")) {
                equal(true, ui.pack.slot(7333).text.contains("press and hold C until the mute icon appears"), "mute");
                equal(true, ui.pack.slot(7335).text.contains("one of the volume buttons or the # key"), "silence");
                equal(true, ui.pack.slot(7339).text.contains("quickly press a volume button twice"), "reject");
                equal(true, ui.pack.slot(7348).text.contains("Turn on mic. from the More list, or press and hold C again"), "resume");
            }
            check(ui, labels, tag, 177, "Incoming call");
            check(ui, labels, tag, 617, "Calling");
            check(ui, labels, tag, 848, "Answer");
            check(ui, labels, tag, 850, "Busy");
            check(ui, labels, tag, 852, "Call options");
            check(ui, labels, tag, 857, "User busy");
            check(ui, labels, tag, 859, "No answer");
            check(ui, labels, tag, 888, "Call disconnected");
            check(ui, labels, tag, 891, "Call rejected");
            check(ui, labels, tag, 901, "Hold call");
            check(ui, labels, tag, 902, "Holding call", "On hold");
            check(ui, labels, tag, 921, "Turn off speaker", "Speaker off");
            check(ui, labels, tag, 922, "Speaker");
            check(ui, labels, tag, 923, "Turn on speaker", "Speaker on");
            check(ui, labels, tag, 925, "Turn off mic.", "Mute");
            check(ui, labels, tag, 926, "Turn on mic.", "Unmute");
            check(ui, labels, tag, 931, "Add call");
            check(ui, labels, tag, 944, "Retrieve call", "Resume held call");
            check(ui, labels, tag, 949, "Switch calls");
            check(ui, labels, tag, 995, "Unknown");
            check(ui, labels, tag, 997, "Withheld", "Private number");
            check(ui, labels, tag, 1737, "Connecting");
            check(ui, labels, tag, 2161, "Call");
            check(ui, labels, tag, 2163, "Hold");
            check(ui, labels, tag, 2165, "Switch", "Swap");
            check(ui, labels, tag, 2166, "Cancel");
            check(ui, labels, tag, 2198, "End call");
            check(ui, labels, tag, 2232, "More");
            check(ui, labels, tag, 2238, "No");
            check(ui, labels, tag, 2243, "OK");
            check(ui, labels, tag, 2254, "Reject");
            check(ui, labels, tag, 2259, "Retrieve");
            check(ui, labels, tag, 2270, "Select");
            check(ui, labels, tag, 2291, "Yes");
            check(ui, labels, tag, 2976, "Back");
            check(ui, labels, tag, 3296, "Join calls");
            check(ui, labels, tag, 3525, "Call waiting");
            check(ui, labels, tag, 3680, "Ongoing call");
            check(ui, labels, tag, 4970, "Muted");
            check(ui, labels, tag, 5472, "Ending call");
            check(ui, labels, tag, 5818, "Call ended");
            check(ui, labels, tag, 6156, "Replace active call");
            check(ui, labels, tag, 6182, "Retrieve call?");
            check(ui, labels, tag, 7320, "Transfer call");
        }

        ui.last = -1;
        equal(null, labels.t(null), "null input");
        equal("", labels.t(""), "empty input");
        equal("Calling account", labels.t("Calling account"), "Android-only action");
        equal(-1, ui.last, "no lookup for unmapped input");
        ui.pack = null;
        equal("Mute", labels.t("Mute"), "null resource");
        ui.fail = true;
        equal("Swap", labels.t("Swap"), "I/O failure");
        System.out.println("PASS " + checks + " in-call label checks across six original packs");
    }
}
