package dev.k770.nativeui.phone;

import dev.k770.nativeui.SonyUi;
import java.io.IOException;

/** Contacts > Options UI keys only. Keep names and numbers out of this lookup. */
final class BookOptionLabels {
    private BookOptionLabels() {}

    static String text(SonyUi ui, String english) {
        if (ui == null || english == null) return english;
        int id = label(english);
        if (id < 0) return VCardLabels.text(ui, english);
        return lookup(ui, id, english);
    }

    private static int label(String key) {
        switch (key) {
            // The menu title and short help key differ from the More row and vCard field.
            case "Options": return 2613;
            case "Info": return 2209;
            case "Call": return 2161;
            case "Delete": return 2193;
            case "Delete?": return 2392;
            case "Mine": return 2529;
            case "Delete business card?":
            case "Delete business\ncard?": return 2402;
            case "Business card saved": return 2527;
            case "Business card sent":
            case "Business card\nsent": return 2528;

            // Special numbers
            case "Fixed dialling": return 2468;
            case "Fixed numbers": return 2470;
            case "Own numbers":
            case "My numbers": return 2536;
            case "My data": return 2530;
            case "My fax": return 2531;
            case "My mobile": return 2532;
            case "My mobile1": return 2533;
            case "My mobile2": return 2534;
            case "Service numbers": return 2660;
            case "Emergency numbers":
            case "Emergency nos.": return 1881;

            // Advanced, settings and memory usage
            case "Ask to save": return 2354;
            case "Default contacts": return 2538;
            case "Phone contacts": return 2376;
            case "Auto save on SIM": return 2363;
            case "Memory status": return 2615;
            case "Phone memory": return 2610;
            case "Contacts": return 2514;
            case "Numbers": return 2519;
            case "SIM card memory": return 2674;
            case "Back up to M.S.": return 2361;
            case "Restore from M.S.": return 2638;
            case "SIM number types": return 2594;
            case "Categories": return 2662;
            case "Delete all contacts": return 2385;
            case "Sort order": return 2540;
            case "By first name": return 2598;
            case "By last name": return 2599;
            case "First name": return 3227;
            case "Last name": return 3226;
            case "Sync. contacts": return 2687;

            // Copy submenu labels here are from the import (SIM to phone) list.
            case "SIM": return 2676;
            case "Copy to SIM": return 2446;
            case "Copy from SIM": return 2497;
            case "Copy all": return 2492;
            case "Copy a contact": return 2494;
            case "Copy a number": return 2501;
            case "Copy completed": return 2502;
            case "Copying from SIM card": return 2503;
            case "Copy now?": return 2500;

            case "No contacts":
            case "No emergency numbers":
            case "List empty": return 1887;
            case "No numbers":
            case "No info available": return 2557;
            case "No service numbers":
            case "No service numbers defined by network operator":
            case "No service\nnumbers defined\nby network\noperator": return 2561;
            case "No SIM contacts":
            case "No SIM contacts exist": return 2563;
            case "No matches": return 2558;
            default: return -1;
        }
    }

    /** Only entries carrying a help reference in the phonebook menu tables have Info. */
    static String info(SonyUi ui, String englishOptionName) {
        if (ui == null || englishOptionName == null) return "";
        int id;
        switch (englishOptionName) {
            case "Speed dial": id = 2680; break;
            case "Sync. contacts": id = 2685; break;
            case "Mine":
            case "My business card": id = 2526; break;
            case "Groups": id = 2484; break;
            case "Fixed dialling": id = 2467; break;
            case "Own numbers":
            case "My numbers": id = 2535; break;
            case "Emergency numbers":
            case "Emergency nos.": id = 1880; break;
            case "Ask to save": id = 2353; break;
            case "Default contacts": id = 2537; break;
            case "Auto save on SIM": id = 2362; break;
            case "Back up to M.S.": id = 2360; break;
            case "Restore from M.S.": id = 2637; break;
            case "Copy from SIM": id = 2496; break;
            case "Copy to SIM": id = 2445; break;
            case "SIM number types": id = 2593; break;
            case "Categories": id = 2661; break;
            case "Send all contacts": id = 2653; break;
            case "Delete all contacts": id = 2384; break;
            case "Sort order": id = 2539; break;
            default: return "";
        }
        return lookup(ui, id, "");
    }

    private static String lookup(SonyUi ui, int id, String fallback) {
        try {
            String value = ui.artwork.language.slot(id);
            return value == null || value.trim().isEmpty() ? fallback : value;
        } catch (IOException | RuntimeException unavailable) {
            return fallback;
        }
    }
}
