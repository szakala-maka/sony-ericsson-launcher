package dev.k770.nativeui.phone;

import dev.k770.nativeui.SonyUi;
import java.io.IOException;

/** Contact fields, menu items and softkeys from the current K770 language pack. */
final class ContactLabels {
    private final SonyUi ui;

    ContactLabels(SonyUi ui) {
        this.ui = ui;
    }

    String t(String key) {
        if (key == null) return null;
        int id = slot(key);
        if (id < 0) return key;
        try {
            String text = ui.artwork.language.slot(id);
            if (text == null || text.trim().isEmpty()) return key;
            // The original picker titles itself with the entered number. There is
            // no "Number type" slot, so use the localized Type prompt elsewhere.
            if (id == 4412 && "Type:".equals(text)) return key;
            return text;
        } catch (IOException unavailable) {
            return key;
        }
    }

    private static int slot(String key) {
        switch (key) {
            // Form labels include the pack's own punctuation.
            case "Name:": return 2541;
            case "Mobile:": return 2525;
            case "Home:": return 2491;
            case "Work:": return 2717;
            case "Fax:": return 2455;
            case "Other:": return 2603;
            case "New number:": return 2551;
            case "Email:": return 2425;
            case "Web address:": return 2692;
            case "Title:": return 2690;
            case "Company:": return 2372;
            case "Street:": return 2683;
            case "City:": return 2371;
            case "State:": return 2682;
            case "Zip code:": return 2718;
            case "Country:": return 2380;
            case "Info:": return 2504;
            case "Birthday:": return 2365;

            case "Mobile": return 2524;
            case "Home": return 2490;
            case "Work": return 2716;
            case "Fax": return 2454;
            case "Other": return 2602;
            case "Number type": return 4412;
            case "Birthday": return 2364;
            case "DD-MMM-YYYY": return 2184;
            case "Contacts": return 2379;
            case "New contact": return 2542;
            case "Contact saved": return 2374;
            case "Save changes?": return 4781;
            case "Changes have\nbeen made": return 2647;
            case "Save before exit?": return 916;
            case "Send to": return 2213;
            case "not recorded": return 2706;
            case "Delete?": return 2392;
            case "Picture": return 2619;
            case "Ringtone": return 2608;
            case "Voice command": return 2708;
            case "Open": return 2596;
            case "Open contact": return 2597;
            case "Edit contact": return 2416;
            case "Send contact": return 2655;
            case "Default number": return 2461;
            case "Delete contact": return 2391;
            case "Options": return 2612;
            case "Speed dial": return 2681;
            case "Groups": return 2486;

            case "Add": return 2158;
            case "Edit": return 2196;
            case "Save": return 2264;
            case "More": return 2232;
            case "OK": return 2243;
            case "Yes": return 2291;
            case "No": return 2238;
            case "Back": return 2976;
            case "Select": return 2270;
            case "Cancel": return 2166;
            case "Delete": return 2193;
            case "Call": return 2161;
            case "Send message": return 2271;
            default: return -1;
        }
    }
}
