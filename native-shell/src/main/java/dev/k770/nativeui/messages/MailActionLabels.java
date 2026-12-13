package dev.k770.nativeui.messages;

import dev.k770.nativeui.SonyUi;
import java.io.IOException;

/** Exact static message actions only. Keep addresses, queries and message bodies separate. */
final class MailActionLabels {
    private MailActionLabels() {}

    static String text(SonyUi ui, String english) {
        if (ui == null || english == null) return english;
        int id = slot(english);
        if (id < 0) return english;
        try {
            String value = ui.artwork.language.slot(id);
            return value == null || value.trim().isEmpty() ? english : value;
        } catch (IOException | RuntimeException unavailable) {
            return english;
        }
    }

    private static int slot(String key) {
        switch (key) {
            case "Find": return 530;
            case "Search": return 5458;
            case "No matches": return 2558;
            case "Results": return 6863;
            case "Open": return 2245;
            case "Select": return 2270;
            case "More": return 2232;
            case "Back": return 2976;
            case "OK": return 2243;
            case "Cancel": return 2166;
            case "Clear": return 8362;
            case "Done": return 2194;
            case "Call": return 2161;
            case "Call number": return 7477;
            case "Save number": return 4758;
            case "Numbers": return 2519;
            case "Number": return 4898;
            case "Message": return 4967;
            case "Send message": return 2271;
            case "New contact": return 2542;
            case "Save to Contacts": return 2652;
            case "Copy": return 2200;
            case "Details": return 4953;
            case "From": return 4556;
            case "To": return 4910;
            case "Inbox": return 3655;
            case "Drafts": return 3645;
            case "Outbox": return 3660;
            case "Sent messages": return 3662;
            case "Saved messages": return 3661;
            case "Edit": return 2196;
            case "Reply": return 4723;
            case "Forward": return 4550;
            case "Delete": return 2193;
            default: return -1;
        }
    }
}
