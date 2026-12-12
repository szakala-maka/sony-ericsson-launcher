package dev.k770.nativeui.phone;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.provider.CallLog.Calls;
import dev.k770.nativeui.MenuMotion;
import dev.k770.nativeui.NativeChrome;
import dev.k770.nativeui.SonyUi;
import dev.k770.nativeui.settings.SonyClock;
import java.io.IOException;
import java.util.List;

/** The controller supplies filtered records and owns all actions, including the global empty popup. */
final class CallHistoryView {
    // CL_*_CALLS_TXT and CALLS_*_TAB_ICN. Each inactive variant follows its active icon.
    private static final int[] TITLES = {974, 991, 992, 989};
    private static final int[] TABS = {58860, 58869, 58873, 58863};
    private static final int TAB_WIDTH = 48, TOP = 96, RIGHT = 231, LABEL = 31;
    // Estimated from Contacts and Display. No populated call-list capture is available.
    private static final int ROW = 31, EXPANDED = 58, VISIBLE = 5;

    private final SonyUi ui;
    private final Paint pixels = new Paint();
    private final Paint font = new Paint(Paint.ANTI_ALIAS_FLAG);

    CallHistoryView(SonyUi ui) {
        this.ui = ui;
        font.setTypeface(ui.artwork.regular);
        font.setFontFeatureSettings("kern=0,liga=0");
        font.setTextSize(25);
    }

    static int tabAt(float x, float y) {
        if (y < NativeChrome.STATUS_HEIGHT || y >= 61 || x < 0 || x >= TABS.length * TAB_WIDTH) return -1;
        return (int) x / TAB_WIDTH;
    }

    private static int first(int selected) {
        return Math.max(0, selected - VISIBLE + 1);
    }

    private static int top(int index, int selected) {
        return TOP + ROW * (index - first(selected)) + (index > selected ? EXPANDED - ROW : 0);
    }

    static int rowAt(float y, int selected, int count) {
        if (y < TOP || y >= NativeChrome.SOFTKEY_TOP || selected < 0 || selected >= count) return -1;
        int start = first(selected);
        for (int i = start; i < Math.min(start + VISIBLE, count); i++) {
            if (y < top(i, selected) + (i == selected ? EXPANDED : ROW)) return i;
        }
        return -1;
    }

    void draw(Canvas c, int tab, List<PhoneData.Recent> rows, int selected,
              String empty, String left, String right) throws IOException {
        int count = rows.size();
        selected = Math.max(0, Math.min(selected, count - 1));
        int start = first(selected), visible = Math.min(VISIBLE, count - start);
        int focus = top(selected, selected);
        MenuMotion.Rows fx = ui.callHistoryMotion(tab, focus, Math.max(1, visible));
        tabs(c, tab, fx);

        int body = c.save();
        try {
            c.clipRect(0, TOP, RIGHT, NativeChrome.SOFTKEY_TOP);
            if (fx != null) c.translate(fx.slide, 0);
            if (visible == 0) {
                emptyMessage(c, empty, fx);
            } else {
                pixels.setAlpha(fx == null ? 255 : fx.alpha(selected - start));
                c.drawBitmap(ui.firmwareSized("Highlight_small_image", 194, EXPANDED),
                        18, fx == null ? focus : fx.y, pixels);
                pixels.setAlpha(255);
                for (int i = start; i < start + visible; i++) {
                    row(c, rows.get(i), i, selected, fx);
                }
            }
        } finally {
            c.restoreToCount(body);
        }
        if (count > VISIBLE) {
            int height = NativeChrome.SOFTKEY_TOP - TOP - 1;
            int thumb = Math.max(10, height * VISIBLE / count);
            int y = TOP + 1 + (height - thumb) * start / (count - VISIBLE);
            pixels.setColor(ui.artwork.color("Scrollbar_background"));
            c.drawRect(RIGHT, TOP + 1, 240, NativeChrome.SOFTKEY_TOP, pixels);
            pixels.setColor(ui.artwork.color("Scrollbar_slider"));
            c.drawRect(232, y, 239, y + thumb, pixels);
        }
        ui.softkeys(c, left, right);
    }

    private void tabs(Canvas c, int tab, MenuMotion.Rows fx) throws IOException {
        c.drawBitmap(ui.firmwareSized("Tab_image", 234, 68), 0, NativeChrome.STATUS_HEIGHT, null);
        // Paint the active tab last so its shoulders cover the adjacent inactive tabs.
        for (int pass = 0; pass <= TABS.length; pass++) {
            if (pass == tab) continue;
            boolean active = pass == TABS.length;
            int i = active ? tab : pass;
            int x = Math.max(0, i * TAB_WIDTH - (active ? 11 : 0));
            pixels.setAlpha(active || fx == null ? 255 : fx.tabAlpha(Math.abs(i - tab)));
            Bitmap bg = ui.artwork.themeImage(active ? "Tab_selected_image" : "Tab_unselected_image");
            Bitmap icon = ui.artwork.icon(TABS[i] + (active ? 0 : 1));
            c.drawBitmap(bg, x, NativeChrome.STATUS_HEIGHT, pixels);
            c.drawBitmap(icon, x + (bg.getWidth() - icon.getWidth()) / 2, 30, pixels);
        }
        String title = ui.artwork.language.slot(TITLES[tab]);
        int save = c.save();
        c.translate(0, 32);
        ui.chrome.drawTabTitle(c, title);
        c.restoreToCount(save);
    }

    private static int icon(int type) {
        switch (type) {
            case Calls.INCOMING_TYPE: return 58862;
            case Calls.OUTGOING_TYPE: return 58872;
            case Calls.MISSED_TYPE: return 58866;
            default: return 58856; // Plain phone for other provider types, without a direction arrow.
        }
    }

    private void row(Canvas c, PhoneData.Recent item, int index, int selected, MenuMotion.Rows fx)
            throws IOException {
        int row = index - first(selected);
        int alpha = fx == null ? 255 : fx.alpha(row);
        if (alpha == 0) return;
        boolean active = index == selected;
        int y = top(index, selected) - (fx == null ? 0 : fx.rise(row));
        int bottom = y + (active ? EXPANDED : ROW);
        int save = alpha == 255 ? c.save() : c.saveLayerAlpha(0, y, RIGHT, bottom, alpha);
        try {
            c.drawBitmap(ui.artwork.icon(icon(item.type)), 4, y + 4, null);
            int edge=active?209:RIGHT;
            c.clipRect(LABEL, y, edge, bottom);
            String label = item.label();
            if(item.name.isEmpty()&&item.number.isEmpty())
                label=ui.artwork.language.slot(item.presentation==Calls.PRESENTATION_RESTRICTED?997:995);
            int pan = active && fx != null ? fx.pan(index, label, font.measureText(label) - (edge - LABEL)) : 0;
            int ink = ui.artwork.color(active ? "Highlight_text" : "Text");
            ui.text(c, label, LABEL - pan, y + 24, 25, ink);
            if (active) {
                String stamp = SonyClock.date(ui.activity, item.date) + "  " + SonyClock.time(ui.activity, item.date, true);
                font.setTextSize(20);
                int size = Math.min(20, (int) (20 * (edge - LABEL) / font.measureText(stamp)));
                font.setTextSize(25);
                ui.text(c, stamp, LABEL, y + 49, size, ink);
            }
        } finally {
            c.restoreToCount(save);
        }
    }

    private void emptyMessage(Canvas c, String text, MenuMotion.Rows fx) throws IOException {
        List<String> lines = ui.wrap(text, 22, 222);
        int y = 201 - (lines.size() - 1) * 13;
        int ink = ui.artwork.color("Text");
        int save = fx == null ? c.save() : c.saveLayerAlpha(0, TOP, RIGHT, NativeChrome.SOFTKEY_TOP, fx.alpha(0));
        for (String line : lines) {
            ui.centered(c, line, y, 22, ink);
            y += 26;
        }
        c.restoreToCount(save);
    }
}
