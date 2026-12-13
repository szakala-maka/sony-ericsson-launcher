package dev.k770.nativeui.phone;

import android.graphics.Canvas;
import dev.k770.nativeui.SonyEditor;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;

/** Contact inputs over the caller's current theme backdrop. */
final class ContactFieldView {
    private static final String[] TYPES = {"Mobile", "Home", "Work", "Fax", "Other"};
    private static final int[] ICONS = {60268, 60259, 60305, 60258, 60272};
    private final SonyUi ui;
    private final ContactLabels labels;

    ContactFieldView(SonyUi ui) {
        this.ui = ui;
        labels = new ContactLabels(ui);
    }

    void editor(Canvas c, String englishField, SonyEditor editor, String right) throws IOException {
        ui.smallEditor(c, labels.t("Edit"), labels.t(englishField), editor,
                labels.t("OK"), labels.t(right), icon(englishField));
    }

    private static int icon(String field) {
        switch (field) {
            case "Name:": return 60214;
            case "Mobile:":
            case "Fax:":
            case "New number:": return 60185;
            case "Home:": return 60184;
            case "Work:": return 60187;
            case "Other:": return 60186;
            case "Email:": return 60183;
            case "Web address:": return 60208;
            case "Title:": return 60215;
            case "Company:": return 60213;
            case "Street:":
            case "City:":
            case "State:":
            case "Zip code:":
            case "Country:":
            case "Info:": return 60196;
            case "Birthday:": return 60203;
            default: return 0;
        }
    }

    /** Step 974 uses a date control. The controller supplies its formatted value. */
    void birthday(Canvas c, String formatted) throws IOException {
        c.drawBitmap(ui.artwork.themeImage("Input_small_image"), 0, 64, null);
        ui.title(c, labels.t("Birthday"));
        c.drawBitmap(ui.artwork.icon(60203), 10, 80, null);
        int color = ui.artwork.color("Input_text");
        ui.centered(c, formatted, 204, 25, color);
        // The controller supplies its own digit position and hint in DD-MM-YYYY mode.
        if (formatted.length() != 10 || formatted.charAt(5) != '-') {
            ui.centered(c, "( " + labels.t("DD-MMM-YYYY") + " )", 255, 23, color);
        }
        ui.softkeys(c, labels.t("OK"), "");
    }

    void types(Canvas c, int selected) throws IOException {
        types(c, selected, null);
    }

    /** The original heading in steps 796 and 804 is the number just entered. */
    void types(Canvas c, int selected, String number) throws IOException {
        String[] rows = new String[TYPES.length];
        for (int i = 0; i < rows.length; i++) rows[i] = labels.t(TYPES[i]);
        String title = number == null || number.isEmpty() ? labels.t("Number type") : number;
        ui.securityRows(c, title, rows, ICONS, selected, labels.t("Select"), "");
    }
}
