package dev.k770.nativeui.phone;

import android.graphics.Canvas;
import android.graphics.Paint;
import dev.k770.nativeui.SonyEditor;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;

/** Video call screens over the current Sony backdrop. The controller owns all actions. */
final class VideoCallView {
    private static final int VIDEO = 60455; // LIST_MENU_VIDEO_CALL_ICN
    private static final int[] ICONS = {VIDEO, 61031, 60885, 60313};
    private static final int WIDTH = 224;
    private final SonyUi ui;
    private final Paint font = new Paint(Paint.ANTI_ALIAS_FLAG);

    VideoCallView(SonyUi ui) {
        this.ui = ui;
        font.setTypeface(ui.artwork.regular);
        font.setFontFeatureSettings("kern=0,liga=0");
    }

    void menu(Canvas c, String title, String[] rows, int selected, String left, String right)
            throws IOException {
        ui.securityRows(c, title, rows, ICONS, selected, left, right);
    }

    void dial(Canvas c, String title, String number, int cursor, String left, String right)
            throws IOException {
        SonyEditor editor = new SonyEditor(number, true);
        editor.cursor = Math.max(0, Math.min(cursor, editor.text.length()));
        // Use the full 110x80 number-entry illustration from the captured numeric editor.
        ui.smallEditor(c, title, null, editor, left, right, 60185);
    }

    void review(Canvas c, String title, String number, String dialer, String left, String right)
            throws IOException {
        ui.title(c, title);
        c.drawBitmap(ui.artwork.icon(VIDEO), 108, 72, null);
        int ink = ui.artwork.color("Text");
        // Keep the entire international number on one line. Only the app name may elide.
        int size = 27;
        font.setTextSize(size);
        while (size > 14 && font.measureText(number) > WIDTH) font.setTextSize(--size);
        ui.centered(c, number, 126, size, ink);
        ui.centered(c, dialerLabel(dialer), 154, 21, ink);
        font.setColor(ink);
        c.drawRect(57, 170, 175, 171, font);
        ui.centered(c, "Android will open", 197, 20, ink);
        ui.centered(c, "for confirmation.", 220, 20, ink);
        ui.centered(c, "Video availability varies.", 247, 19, ink);
        ui.centered(c, "No call made yet.", 274, 20, ink);
        ui.softkeys(c, left, right);
    }

    private String dialerLabel(String name) {
        if (name == null || name.trim().isEmpty()) return "Android dialer";
        font.setTextSize(21);
        if (font.measureText(name) <= WIDTH) return name;
        String suffix = "\u2026";
        int end = font.breakText(name, true, WIDTH - font.measureText(suffix), null);
        if (end > 0 && Character.isHighSurrogate(name.charAt(end - 1))) end--;
        return name.substring(0, end) + suffix;
    }
}
