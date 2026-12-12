package dev.k770.nativeui.organizer;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import java.util.List;

/** Notes on the original 240 x 320 LCD. The caller owns the underlying screen. */
public final class NotesView {
    private static final int LIST_ROWS = 7, READER_ROWS = 8, HOME_ROWS = 5;
    private static final int BODY_SIZE = 22, PITCH = 26;
    private final SonyUi ui;
    private final Paint pixels = new Paint();
    private final Paint font = new Paint(Paint.ANTI_ALIAS_FLAG);
    private String lastText;
    private List<String> lastLines;

    public NotesView(SonyUi ui) {
        this.ui = ui;
        font.setTypeface(ui.artwork.regular);
        font.setFontFeatureSettings("kern=0,liga=0");
        font.setTextSize(BODY_SIZE);
    }

    private String slot(int id) throws IOException {
        return ui.artwork.language.slot(id);
    }

    public void list(Canvas c, OrganizerData.State state, int selected, int pinnedId) throws IOException {
        int count = state.notes.size() + 1;
        selected = Math.max(0, Math.min(selected, count - 1));
        int first = Math.max(0, selected - LIST_ROWS + 1);
        ui.title(c, ui.label("MENU_NT_NOTES_TXT"));
        int normal = ui.artwork.color("Text");
        int highlight = ui.artwork.color("Highlight_text");
        int focus = 64 + 31 * (selected - first);
        c.drawBitmap(ui.firmwareSized("Highlight_small_image", 200, 33), 15,
                ui.movingPanelY("Notes", focus), null);
        for (int i = first; i < Math.min(first + LIST_ROWS, count); i++) {
            int y = 64 + 31 * (i - first);
            OrganizerData.Note note = i == 0 ? null : state.notes.get(i - 1);
            if (note != null && pinnedId > 0 && note.id == pinnedId) {
                c.drawBitmap(ui.artwork.icon(60880), 4, y + 4, null);
            }
            int x = i == 0 ? 4 : 31;
            String label = i == 0 ? slot(5122) : NotesViewLayout.preview(note.text);
            int clip = c.save();
            c.clipRect(x, y, 231, y + 31);
            ui.text(c, label, x, y + 24, 25, i == selected ? highlight : normal);
            c.restoreToCount(clip);
        }
        if (count < LIST_ROWS) {
            int y = 80 + 31 * count;
            pixels.setColor(normal);
            c.drawRect(57, y, 175, y + 1, pixels);
        } else if (count > LIST_ROWS) {
            int height = Math.max(9, 224 * LIST_ROWS / count);
            int y = 65 + first * (224 - height) / (count - LIST_ROWS);
            pixels.setColor(ui.artwork.color("Scrollbar_slider"));
            c.drawRect(232, y, 239, y + height, pixels);
        }
        ui.softkeys(c, selected == 0 ? ui.text("Add") : slot(5132), selected == 0 ? "" : slot(2232));
    }

    // Both paper panels use the same inset text width. Standby repaints on every
    // wallpaper frame, so keep the most recent line breaks while its text is unchanged.
    private List<String> lines(String text) {
        if (!text.equals(lastText)) {
            lastLines = NotesViewLayout.wrap(text,
                    (start, end) -> font.breakText(text, start, end, true, 218, null));
            lastText = text;
        }
        return lastLines;
    }

    public int maxScroll(String text) {
        return Math.max(0, lines(text).size() - READER_ROWS);
    }

    public void view(Canvas c, String text, int scroll) throws IOException {
        ui.title(c, slot(5127));
        paper(c, 6, 69, 231, 284);
        List<String> lines = lines(text);
        int first = Math.max(0, Math.min(scroll, maxScroll(text)));
        int clip = c.save();
        c.clipRect(7, 70, 230, 283);
        for (int i = first; i < Math.min(first + READER_ROWS, lines.size()); i++) {
            ui.text(c, lines.get(i), 9, 90 + (i - first) * PITCH, BODY_SIZE, Color.BLACK);
        }
        c.restoreToCount(clip);
        ui.softkeys(c, slot(2243), slot(2232));
    }

    public void standby(Canvas c, String text) throws IOException {
        if (text == null || text.isEmpty()) return;
        paper(c, 4, 62, 235, 211);
        List<String> lines = lines(text);
        int count = Math.min(HOME_ROWS, lines.size());
        int top = 142 - (count - 1) * PITCH / 2;
        int clip = c.save();
        c.clipRect(5, 63, 234, 210);
        for (int i = 0; i < count; i++) {
            String line = lines.get(i);
            ui.text(c, line, Math.round(119 - font.measureText(line) / 2),
                    top + i * PITCH, BODY_SIZE, Color.BLACK);
        }
        c.restoreToCount(clip);
    }

    // One-pixel frame and offset shadow. Keep the wallpaper visible through
    // the white paper, with no overlapping translucent fills at the corners.
    private void paper(Canvas c, int left, int top, int right, int bottom) {
        pixels.setColor(0x66000000);
        c.drawRect(right, top + 1, right + 1, bottom + 1, pixels);
        c.drawRect(left + 1, bottom, right, bottom + 1, pixels);
        pixels.setColor(0xb3000000);
        c.drawRect(left, top, right, top + 1, pixels);
        c.drawRect(left, bottom - 1, right, bottom, pixels);
        c.drawRect(left, top + 1, left + 1, bottom - 1, pixels);
        c.drawRect(right - 1, top + 1, right, bottom - 1, pixels);
        pixels.setColor(0xb3ffffff);
        c.drawRect(left + 1, top + 1, right - 1, bottom - 1, pixels);
    }
}
