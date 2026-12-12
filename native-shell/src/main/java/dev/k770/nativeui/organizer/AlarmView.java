package dev.k770.nativeui.organizer;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import dev.k770.nativeui.MenuMotion;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Alarm slots and two-page editor on the 240 x 320 LCD. Caller supplies the backdrop. */
public final class AlarmView {
    private static final String[] DAYS = {"Mo", "Tu", "We", "Th", "Fr", "Sa", "Su"};
    private final SonyUi ui;
    private final Paint pixels = new Paint();
    private final Paint font = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int firstVisible;

    public AlarmView(SonyUi ui) {
        this.ui = ui;
        font.setTypeface(ui.artwork.regular);
        font.setFontFeatureSettings("kern=0,liga=0");
        font.setTextSize(22);
    }

    private String slot(int id) throws IOException {
        return ui.artwork.language.slot(id);
    }

    private String name(OrganizerData.Alarm alarm, int index) throws IOException {
        if (alarm != null && !alarm.label.isEmpty()) return alarm.label;
        return index < 5 ? slot(7269 + index) : slot(7268) + " " + (index + 1);
    }

    private String time(OrganizerData.Alarm alarm) throws IOException {
        return alarm == null || alarm.hour < 0 ? slot(7244)
                : OrganizerData.clock(alarm.hour * 60 + alarm.minute);
    }

    private Bitmap bell(OrganizerData.Alarm alarm) throws IOException {
        return ui.artwork.icon(alarm != null && alarm.enabled ? 62214 : 62212);
    }

    private void focus(Canvas c, MenuMotion.Rows fx, int row, int y) throws IOException {
        pixels.setAlpha(fx == null ? 255 : fx.alpha(row));
        c.drawBitmap(ui.firmwareSized("Highlight_small_image", 194, 58), 18,
                fx == null ? y : fx.y, pixels);
        pixels.setAlpha(255);
    }

    private int beginRow(Canvas c, MenuMotion.Rows fx, int row, int y, int height) {
        int alpha = fx == null ? 255 : fx.alpha(row);
        // Tall rows rise by roughly half a row during entry (steps 032, 159 and 169).
        int rise = fx == null ? 0 : 3 * fx.rise(row);
        int save = alpha == 255 ? c.save() : c.saveLayerAlpha(0, y - rise, 231, y + height, alpha);
        c.translate(0, -rise);
        c.clipRect(0, y, 231, y + height);
        return save;
    }

    private void value(Canvas c, MenuMotion.Rows fx, int index, String text,
                       int x, int baseline, int right, int color) {
        int pan = fx == null ? 0 : fx.pan(index, text, font.measureText(text) - (right - x));
        int save = c.save();
        c.clipRect(x, baseline - 22, right, baseline + 6);
        ui.text(c, text, x - pan, baseline, 22, color);
        c.restoreToCount(save);
    }

    public void list(Canvas c, OrganizerData.State state, int selected, int count) throws IOException {
        selected = Math.max(0, Math.min(count - 1, selected));
        OrganizerData.Alarm current = state.alarmAt(selected);
        ui.title(c, ui.label("MENU_TR_ALARMS_TXT"));
        c.drawBitmap(bell(current), 4, 34, null);
        // Keep three complete rows in view. Row four is partially visible until the last page.
        // Moving back up from 5 to 4 keeps 3 at the top (158). Reopening the list resets it (162).
        int first = Math.max(selected - 2, Math.min(firstVisible, Math.min(selected, count - 3)));
        firstVisible = first;
        int rows = Math.min(4, count - first);
        int yFocus = 64 + 57 * (selected - first);
        MenuMotion.Rows fx = ui.alarmMotion(-1, yFocus, rows);
        int save = c.save();
        c.clipRect(0, 64, 231, 290);
        focus(c, fx, selected - first, yFocus);
        for (int row = 0; row < rows; row++) {
            int index = first + row, y = 64 + 57 * row;
            int layer = beginRow(c, fx, row, y, 57);
            OrganizerData.Alarm alarm = state.alarmAt(index);
            int color = ui.artwork.color(index == selected ? "Highlight_text" : "Text");
            c.drawBitmap(bell(alarm), 4, y + 4, null);
            if (alarm != null && alarm.weekdays != 0)
                c.drawBitmap(ui.artwork.icon(58846), 202, y + 4, null);
            ui.text(c, time(alarm), 32, y + 24, 25, color);
            value(c, index == selected ? fx : null, index, name(alarm, index), 32, y + 49, 230, color);
            c.restoreToCount(layer);
        }
        if (rows == 3) {
            pixels.setColor(ui.artwork.color("Text"));
            c.drawRect(57, 264, 175, 265, pixels);
        }
        c.restoreToCount(save);
        int height = Math.max(9, 224 * 7 / (2 * count));
        int top = 65 + Math.min(224 - height, (224 * first + count / 2) / count);
        // The track lets the wallpaper show through. The seven-pixel thumb has a one-pixel bevel.
        pixels.setColor(ui.artwork.color("Scrollbar_background"));
        pixels.setAlpha(128);
        c.drawRect(231, 64, 240, 290, pixels);
        pixels.setColor(ui.artwork.color("Scrollbar_slider"));
        c.drawRect(232, top, 239, top + height, pixels);
        pixels.setColor(0x80ffffff);
        c.drawRect(232, top, 238, top + 1, pixels);
        c.drawRect(232, top + 1, 233, top + height - 1, pixels);
        pixels.setColor(0x4d000000);
        c.drawRect(238, top, 239, top + height, pixels);
        c.drawRect(232, top + height - 1, 238, top + height, pixels);
        pixels.setAlpha(255);
        ui.softkeys(c, ui.text("Edit"), current == null ? ui.text("Info") : slot(current.enabled ? 7315 : 7316));
    }

    private String recurrence(int mask) throws IOException {
        if (mask == 0) return slot(7296);
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < DAYS.length; i++) {
            if ((mask & (1 << i)) == 0) continue;
            if (text.length() != 0) text.append(' ');
            text.append(ui.text(DAYS[i]));
        }
        return text.toString();
    }

    private static String stem(String file) {
        int dot = file.lastIndexOf('.');
        return dot > 0 ? file.substring(0, dot) : file;
    }

    private void tabs(Canvas c, int tab, String title, MenuMotion.Rows fx) throws IOException {
        c.drawBitmap(ui.firmwareSized("Tab_image", 234, 68), 0, 28, null);
        // The selected 69px tab covers the inside edge of its 48px neighbour.
        for (int pass = 0; pass < 2; pass++) {
            boolean active = pass == 1;
            int index = active ? tab : 1 - tab;
            int x = index == 0 ? 0 : active ? 37 : 48;
            pixels.setAlpha(active || fx == null ? 255 : fx.tabAlpha(1));
            c.drawBitmap(ui.artwork.themeImage(active ? "Tab_selected_image" : "Tab_unselected_image"),
                    x, 28, pixels);
            int icon = (index == 0 ? 62210 : 62216) + (active ? 0 : 1);
            c.drawBitmap(ui.artwork.icon(icon), x + 2, 30, pixels);
        }
        int save = c.save();
        c.translate(0, 32);
        ui.chrome.drawTabTitle(c, title);
        c.restoreToCount(save);
    }

    public void form(Canvas c, OrganizerData.Alarm draft, int tab, int selected, Bitmap picture)
            throws IOException {
        firstVisible = 0;
        int yFocus = 96 + 64 * selected;
        MenuMotion.Rows fx = ui.alarmMotion(tab, yFocus, 3);
        String title = name(draft, Math.max(0, draft.slot));
        tabs(c, tab, title, fx);
        int save = c.save();
        c.clipRect(0, 96, 234, 290);
        if (fx != null) c.translate(fx.slide, 0);
        focus(c, fx, selected, yFocus);
        for (int row = 0; row < 3; row++) {
            int y = 96 + 64 * row, layer = beginRow(c, fx, row, y, 64);
            int color = ui.artwork.color(row == selected ? "Highlight_text" : "Text");
            int label, x = 4, right = 230;
            String text;
            if (tab == 0 && row == 0) {
                label = 7266;
                text = time(draft);
            } else if (tab == 0 && row == 1) {
                label = 7248;
                text = recurrence(draft.weekdays);
            } else if (tab == 0) {
                label = 7259;
                text = draft.signal.isEmpty() ? ui.text("Default") : stem(draft.signal);
                if (!draft.signal.isEmpty()) {
                    String file = draft.signal.toLowerCase(Locale.ROOT);
                    int icon = file.endsWith(".mid") || file.endsWith(".midi") ? 59932 : 59930;
                    int clip = c.save();
                    c.clipRect(4, y + 29, 54, y + (row == selected ? 51 : 52));
                    c.drawBitmap(ui.artwork.icon(59952), 4, y + 29, null);
                    c.drawBitmap(ui.artwork.icon(icon), 29, y + 29, null);
                    c.restoreToCount(clip);
                    x = 56;
                }
            } else if (row == 0) {
                label = 7265;
                text = title;
            } else if (row == 1) {
                label = 7247;
                text = draft.picture.isEmpty() ? slot(7241) :
                        dev.k770.nativeui.idle.AlarmPictures.custom(draft.picture) ? ui.text("Picture") : stem(draft.picture);
                if (picture != null && !draft.picture.isEmpty()) {
                    float scale = Math.min(45f / picture.getWidth(), 45f / picture.getHeight());
                    int w = Math.max(1, (int) (scale * picture.getWidth()));
                    int h = Math.max(1, (int) (scale * picture.getHeight()));
                    int left = 174 + (45 - w) / 2, top = y + 7 + (45 - h) / 2;
                    c.drawBitmap(picture, null, new Rect(left, top, left + w, top + h), pixels);
                    right = 173;
                }
            } else {
                label = 7240;
                text = slot(draft.soundInSilent ? 7263 : 7295);
            }
            ui.text(c, slot(label), 4, y + 24, 25, color);
            value(c, selected == row ? fx : null, row, text, x, y + 46, right, color);
            c.restoreToCount(layer);
        }
        c.restoreToCount(save);
        ui.softkeys(c, ui.text("Edit"), ui.text("Save"));
    }

    public void popup(Canvas c, String message, int icon, String left, String right) throws IOException {
        int save = c.save();
        c.clipRect(0, 28, 240, 290);
        // Approximate the backdrop tint sampled outside the panel in steps 044 and 045.
        c.drawColor(0x63dce9dc);
        c.drawBitmap(ui.artwork.themeImage("Popup_image"), 13, 41, null);
        c.clipRect(22, 46, 217, 271);
        int color = ui.artwork.color("Popup_text");
        boolean info = icon == 60239;
        boolean large = icon > 0 && !info;
        List<String> lines;
        if (info) {
            // Inline information symbol occupies only the first line.
            String first = ui.wrap(message, 25, 163).get(0);
            lines = new ArrayList<>();
            lines.add(first);
            String rest = message.substring(first.length()).trim();
            if (!rest.isEmpty()) lines.addAll(ui.wrap(rest, 25, 195));
        } else {
            lines = ui.wrap(message, 25, 195);
        }
        int size = 25;
        // Android permission notices can run longer than the original alarm messages.
        if (icon == 0 && lines.size() > 7) {
            size = 20;
            lines = ui.wrap(message, size, 195);
        }
        int pitch = size + 4;
        int span = pitch * (lines.size() - 1);
        int baseline = large ? 257 - span : (info ? 167 : 166) - (span + 1) / 2;
        if (icon > 0) {
            Bitmap art = ui.artwork.icon(icon);
            // The one-line turned-off confirmation lowers the image 15px (step 118).
            c.drawBitmap(art, info ? 22 : (240 - art.getWidth()) / 2,
                    large ? 95 - (span + 1) / 2 : baseline - 23, null);
        }
        for (int i = 0; i < lines.size(); i++) {
            if (info) ui.text(c, lines.get(i), i == 0 ? 54 : 22, baseline, 25, color);
            else ui.centered(c, lines.get(i), baseline, size, color);
            baseline += pitch;
        }
        c.restoreToCount(save);
        ui.softkeys(c, left, right);
    }
}
