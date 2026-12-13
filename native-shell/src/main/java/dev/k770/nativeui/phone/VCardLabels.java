package dev.k770.nativeui.phone;

import dev.k770.nativeui.SonyUi;
import java.io.IOException;

/** Original K770 labels for contact exchange. Call only with UI keys, never contact data. */
final class VCardLabels {
    private VCardLabels() {}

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
            // Phonebook menus and business cards
            case "Contacts": return 2379;
            case "New contact": return 2542;
            case "Open contact": return 2597;
            case "Edit contact": return 2416;
            case "Send contact": return 2655;
            case "Send all contacts": return 2654;
            case "Options": return 2612;
            case "Speed dial": return 2681;
            case "My business card": return 2529;
            case "Groups": return 2486;
            case "SIM contacts": return 2677;
            case "Special numbers": return 2679;
            case "Advanced": return 2352;
            case "Business card": return 4399;
            case "Edit my card": return 2418;
            case "Send my card": return 2659;
            case "Delete my card": return 2401;
            case "Business card\nsaved": return 2527;

            // Transfer methods and the phonebook picture warning
            case "As email": return 5313;
            case "As picture msg": return 5314;
            case "As text message": return 5315;
            case "Via Bluetooth": return 5317;
            case "Added picture excluded when sending as text message": return 2616;
            case "Send anyway?": return 2617;

            // Incoming contacts
            case "Incoming contacts": return 2349;
            case "Add to Contacts?": return 2348;
            case "Add all to Contacts?": return 2350;
            case "Save to Contacts": return 2652;
            case "Contact added": return 2693;
            case "Cannot add contact": return 2694;
            case "Contact not added": return 2695;
            case "Contact received": return 2696;
            case "Contacts added": return 2697;
            case "Cannot add contacts": return 2698;
            case "Contacts not added": return 2699;
            case "Contacts received": return 2700;
            case "Duplicate contact?": return 2415;
            case "Contact saved": return 2374;
            case "Opening contact information": return 2507;
            case "No name": return 2559;

            // Field names and the separate form labels, including their original punctuation
            case "Name": return 3228;
            case "Name:": return 2541;
            case "Mobile": return 2524;
            case "Mobile:": return 2525;
            case "Work": return 2716;
            case "Work:": return 2717;
            case "Home": return 2490;
            case "Home:": return 2491;
            case "Fax": return 2454;
            case "Fax:": return 2455;
            case "Other": return 2602;
            case "Other:": return 2603;
            case "Email": return 3224;
            case "Email:": return 2425;
            case "Web address": return 3236;
            case "Web address:": return 2692;
            case "Company": return 3230;
            case "Company:": return 2372;
            case "Title": return 3233;
            case "Title:": return 2690;
            case "Home address": return 2487;
            case "Work address": return 2713;
            case "Street:": return 2683;
            case "City:": return 2371;
            case "State:": return 2682;
            case "Zip code:": return 2718;
            case "Country:": return 2380;
            case "Birthday": return 2364;
            case "Birthday:": return 2365;
            case "Info": return 3229;
            case "Info:": return 2504;
            case "Picture": return 3231;
            case "Number": return 3232;

            // Exact generic wording also present in the feed reader
            case "Import": return 3061;
            case "Send as text message": return 3122;

            // File manager and shared controls
            case "File manager": return 1126;
            case "Add": return 2158;
            case "Cancel": return 2166;
            case "Continue": return 2169;
            case "Done": return 2194;
            case "Edit": return 2196;
            case "Mark all": return 2218;
            case "Mark": return 2222;
            case "More": return 2232;
            case "No": return 2238;
            case "OK": return 2243;
            case "Open": return 2245;
            case "Save": return 2264;
            case "Saving failed": return 2268;
            case "Select": return 2270;
            case "Send": return 2273;
            case "Unmark": return 2283;
            case "Unmark all": return 2286;
            case "View": return 2288;
            case "Yes": return 2291;
            case "Back": return 2976;

            // "Save to file" and "Send as text" have no exact K770 string.
            default: return -1;
        }
    }
}
