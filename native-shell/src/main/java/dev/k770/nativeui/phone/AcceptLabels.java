package dev.k770.nativeui.phone;

import dev.k770.nativeui.SonyUi;
import java.io.IOException;

/** Original K770 Accept calls settings, accepted list and shared softkeys. */
final class AcceptLabels {
    private AcceptLabels() {}

    static String text(SonyUi ui, String english) {
        if (english == null || ui == null) return english;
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
            // Manage calls uses MENU_SCREENING_TXT. Profiles has its own title at 3493.
            case "Select to reject\ncalls from specific,\nor all, callers.":
            case "Select to reject calls from specific, or all, callers.": return 3723;
            case "Accept calls": return 3724;
            case "All callers": return 6261;
            case "Delete?": return 6262;
            case "Accepted calls list empty": return 6263;
            case "Accepted calls list full": return 6264;
            case "New": return 6265;
            case "Accepted list": return 6266;
            case "No calls accepted": return 6267;
            case "None": return 6268;
            case "Only calls in list\naccepted":
            case "Only calls in list accepted": return 6269;
            case "Only from list": return 6270;

            // Shared actions, prompts and Contacts picker.
            case "Not available": return 933;
            case "Delete all?": return 978;
            case "Edit list": return 1872;
            case "List empty": return 1887;
            case "Add": return 2158;
            case "Cancel": return 2166;
            case "Continue": return 2169;
            case "Delete all": return 2192;
            case "Delete": return 2193;
            case "Done": return 2194;
            case "Edit": return 2196;
            case "Help": return 2204;
            case "Info": return 2209;
            case "Mark": return 2222;
            case "More": return 2232;
            case "Change": return 2234;
            case "No": return 2238;
            case "OK": return 2243;
            case "Look up": return 2247;
            case "Please wait": return 2250;
            case "Save": return 2264;
            case "Select": return 2270;
            case "Unmark": return 2283;
            case "View": return 2288;
            case "Yes": return 2291;
            case "Contacts": return 2379;
            case "Already saved": return 2414;
            case "Cannot select contact. Contact empty.": return 2431;
            case "Find": return 2451;
            case "You must enter a number": return 2459;
            case "Number not\nallowed":
            case "Number not allowed": return 2469;
            case "Groups": return 2486;
            case "Name:": return 2541;
            case "New contact": return 2542;
            case "New number": return 2546;
            case "No matches": return 2558;
            case "Number too long": return 2592;
            case "Number:": return 2595;
            case "Phone number": return 2731;
            case "Phone number:": return 2756;
            case "Back": return 2976;
            case "Number": return 3232;
            case "Manage calls": return 3631;
            case "Options": return 3684;
            case "Deactivate": return 3699;
            case "Activate": return 3700;
            case "Enter number":
            case "Enter phone no.": return 4030;
            case "Operation failed": return 4031;
            case "Save changes?": return 4781;
            case "Confirm": return 5634;
            case "Allowed callers:": return 5656;
            case "Enter number:": return 5744;
            case "Invalid number":
            case "Invalid number.\n":
            case "Invalid number.": return 5760;
            case "Add contact": return 7440;
            case "List full": return 7811;
            case "Contact already in list": return 8715;
            default: return -1;
        }
    }
}
