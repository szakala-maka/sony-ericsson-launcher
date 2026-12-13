package dev.k770.nativeui.messages;

import dev.k770.nativeui.OriginalLanguage;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.HashSet;
import java.util.Set;

public final class MailActionLabelsTest {
    private static final String[] KEYS = {
        "Find", "Search", "No matches", "Results", "Open", "Select", "More", "Back", "OK",
        "Cancel", "Clear", "Done", "Call", "Call number", "Save number", "Numbers", "Number",
        "Message", "Send message", "New contact", "Save to Contacts", "Copy", "Details", "From",
        "To", "Inbox", "Drafts", "Outbox", "Sent messages", "Saved messages", "Edit", "Reply",
        "Forward", "Delete"
    };
    private static final int[] SLOTS = {
        530, 5458, 2558, 6863, 2245, 2270, 2232, 2976, 2243,
        2166, 8362, 2194, 2161, 7477, 4758, 2519, 4898,
        4967, 2271, 2542, 2652, 2200, 4953, 4556,
        4910, 3655, 3645, 3660, 3662, 3661, 2196, 4723,
        4550, 2193
    };
    private static final String[] ABSENT = {
        "Search messages", "Call sender", "Use number", "Sender", "Recipient",
        "Send text message", "Add to Contacts", "Find next"
    };

    private static OriginalLanguage load(String path, String tag) throws IOException {
        return OriginalLanguage.parse(Files.readAllBytes(Paths.get(path, tag + ".lng")));
    }

    public static void main(String[] args) throws IOException {
        SonyUi ui = new SonyUi();
        OriginalLanguage en = load(args[0], "en");
        assert en.resourceCount() == 8898;
        Set<String> inventory = new HashSet<>();
        for (int i = 0; i < en.resourceCount(); i++) inventory.add(en.slot(i).text);
        ui.artwork.language = id -> { throw new AssertionError("Unexpected lookup " + id); };
        for (String key : ABSENT) {
            assert !inventory.contains(key) : key;
            assert MailActionLabels.text(ui, key) == key : key;
        }
        for (String key : new String[]{null, "", "more", " Find", "Find ", "From:", "To:",
                "Send text msg", "Add to Contacts?", "12345", "Message body"}) {
            assert MailActionLabels.text(ui, key) == key : key;
        }

        assert KEYS.length == SLOTS.length;
        for (String tag : new String[]{"en", "ar", "az", "ru", "tr", "uk"}) {
            OriginalLanguage pack = load(args[0], tag);
            for (int i = 0; i < KEYS.length; i++) {
                String key = KEYS[i];
                int id = SLOTS[i];
                assert en.slot(id).text.equals(key) : key;
                String expected = pack.slot(id).text;
                assert !expected.trim().isEmpty() : tag + " " + key;
                int[] lookups = {0};
                ui.artwork.language = requested -> {
                    assert requested == id : key + " looked up " + requested;
                    lookups[0]++;
                    return pack.slot(requested).text;
                };
                assert expected.equals(MailActionLabels.text(ui, key)) : tag + " " + key;
                assert lookups[0] == 1 : key;
            }
        }
        for (String key : KEYS) {
            assert MailActionLabels.text(null, key) == key;
            for (SonyUi.Language failure : new SonyUi.Language[]{
                    null, id -> null, id -> "", id -> " \n",
                    id -> { throw new IOException(); }, id -> { throw new IllegalStateException(); }}) {
                ui.artwork.language = failure;
                assert MailActionLabels.text(ui, key) == key : key;
            }
        }
        System.out.println("PASS " + KEYS.length + " exact labels in six packs, " + ABSENT.length
                + " absent keys, unknown labels and lookup failures");
    }
}
