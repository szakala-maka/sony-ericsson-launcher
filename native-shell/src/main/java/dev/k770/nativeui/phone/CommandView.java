package dev.k770.nativeui.phone;

import android.graphics.Canvas;
import android.graphics.Paint;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import java.util.List;

/** Voice command LCD over the current Sony theme. The controller owns the recording clock. */
final class CommandView {
    private static final int COMMAND = 58733, LISTENING = 60458, SPEECH = 62174;
    private static final int WIDTH = 224, LIMIT_MS = 4000;
    private final SonyUi ui;
    private final Paint paint = new Paint();

    CommandView(SonyUi ui) {
        this.ui = ui;
        paint.setTypeface(ui.artwork.regular);
        paint.setAntiAlias(true);
        paint.setFontFeatureSettings("kern=0,liga=0");
    }

    void prompt(Canvas c, String title, String subject, String instruction, int elapsedMs, int peak,
                String left, String right) throws IOException {
        int saved = c.save();
        try {
            c.clipRect(0, 28, 240, 290);
            ui.title(c, title);
            c.drawBitmap(ui.artwork.icon(SPEECH), 22, 62, null);
            int ink = ui.artwork.color("Text");
            boolean active = elapsedMs >= 0;
            if (subject != null && !subject.isEmpty()) {
                int size = 27;
                paint.setTextSize(size);
                while (size > 14 && paint.measureText(subject) > WIDTH) paint.setTextSize(--size);
                ui.centered(c, subject, active ? 179 : 188, size, ink);
            }
            caption(c, instruction, active ? 220 : 234, ink);
            if (active) {
                c.drawBitmap(ui.artwork.icon(LISTENING), 9, 247, null);
                // Square-root compression keeps quiet syllables visible.
                int lit = (int) Math.round(21 * Math.sqrt(Math.min(32768, Math.max(0, peak)) / 32768d));
                int on = ui.artwork.color("Progress_bar_slider");
                int off = ui.artwork.color("Progress_bar_fill");
                for (int i = 0; i < 21; i++) {
                    int x = 40 + i * 9;
                    paint.setColor(i < lit ? on : off);
                    c.drawRect(x, 259 - i / 2, x + 7, 265, paint);
                }
                ui.transferBar(c, Math.min(elapsedMs, LIMIT_MS), LIMIT_MS);
            }
        } finally {
            c.restoreToCount(saved);
        }
        ui.softkeys(c, left, right);
    }

    private void caption(Canvas c, String instruction, int middle, int ink) {
        if (instruction == null || instruction.isEmpty()) return;
        int size = 21;
        List<String> lines = ui.wrap(instruction, size, WIDTH);
        if (lines.size() > 2) {
            size = 18;
            lines = ui.wrap(instruction, size, WIDTH);
        }
        int count = Math.min(3, lines.size());
        for (int i = 0; i < count; i++) {
            String line = lines.get(i);
            if (i == 2 && lines.size() > count) {
                paint.setTextSize(size);
                while (!line.isEmpty() && paint.measureText(line + "...") > WIDTH)
                    line = line.substring(0, line.offsetByCodePoints(line.length(), -1));
                line += "...";
            }
            ui.centered(c, line, middle + (2 * i + 1 - count) * 11, size, ink);
        }
    }

    void menu(Canvas c, String title, String[] rows, int selected, String left, String right)
            throws IOException {
        // The captured Settings > Voice control list has no row icons, including Magic word.
        int[] icons = new int[rows.length];
        // Some packs use the same word for Off and the separate Deactivate action.
        if (rows.length == 2 && matches(rows[0], "On") && matches(rows[1], "Off")) {
            for (int i = 0; i < 2; i++) icons[i] = i == selected ? 58914 : 60983;
        } else if (rows.length > 0 && !matches(rows[0], "Voice dialling")) {
            int first = Math.max(0, selected - 6);
            for (int i = first; i < rows.length && i < first + 7; i++) icons[i] = icon(rows[i]);
        }
        ui.securityRows(c, title, rows, icons, selected, left, right);
    }

    private int icon(String row) {
        if (row == null || row.isEmpty()) return 0;
        if (row.charAt(0) == '+' || Character.isDigit(row.charAt(0))) return COMMAND;
        if (row.equals("Start") || row.equals("Test") || row.startsWith("Android voice")) return LISTENING;
        if (row.startsWith("Volume +")) return 61024;
        if (matches(row, "Contacts")) return 60269;
        if (matches(row, "Enter number")) return 60268;
        if (matches(row, "Edit names")) return 60115;
        if (matches(row, "Info")) return 60239;
        if (matches(row, "Activate")) return 61081;
        if (matches(row, "Deactivate")) return 61009;
        int detail = row.indexOf("  ");
        if (detail > 0) row = row.substring(0, detail);
        if (matches(row, "Answer") || matches(row, "Busy") || matches(row, "Magic word")) return COMMAND;
        if (matches(row, "Record") || matches(row, "Record new") || matches(row, "New voice")
                || row.equals("New voice command")) return 60118;
        if (matches(row, "Delete") || matches(row, "Delete voice")) return 61009;
        if (matches(row, "Play") || matches(row, "Play voice")) return 61024;
        return 0;
    }

    private boolean matches(String label, String key) {
        return key.equals(label) || CommandLabels.text(ui, key).equals(label);
    }
}
