package dev.k770.nativeui.phone;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import dev.k770.nativeui.NativeChrome;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import java.util.List;

/** Settled contact screens over the shell background. The controller supplies localized rows. */
final class ContactCardView {
    // Each active icon is followed by its smaller inactive counterpart.
    private static final int[] TABS = {60270, 60256, 60276, 60247, 60260};
    private static final int MEDIA = 2, ADDRESS = 3;
    private static final int TOP = 96, BOTTOM = NativeChrome.SOFTKEY_TOP;
    private final SonyUi ui;
    private final Paint pixels = new Paint();

    ContactCardView(SonyUi ui) {
        this.ui = ui;
    }

    private void tabs(Canvas c, String title, int tab) throws IOException {
        c.drawBitmap(ui.firmwareSized("Tab_image", 234, 68), 0, NativeChrome.STATUS_HEIGHT, null);
        // The 69px selected shoulder overlaps both neighbours. Clamp the outer tabs.
        for (int i = 0; i < TABS.length; i++) {
            if (i == tab) continue;
            c.drawBitmap(ui.artwork.themeImage("Tab_unselected_image"), i * 48, 28, null);
            c.drawBitmap(ui.artwork.icon(TABS[i] + 1), i * 48 + 2, 30, null);
        }
        int x = Math.max(0, Math.min(170, tab * 48 - 11));
        c.drawBitmap(ui.artwork.themeImage("Tab_selected_image"), x, 28, null);
        c.drawBitmap(ui.artwork.icon(TABS[tab]), x + 2, 30, null);
        int save = c.save();
        try {
            c.translate(0, 33);
            ui.chrome.drawTabTitle(c, title);
        } finally {
            c.restoreToCount(save);
        }
    }

    void form(Canvas c, String title, int tab, List<String> labels, List<String> values,
              int[] icons, int selected, String left, String right) throws IOException {
        tabs(c, title, tab);
        int count = labels.size();
        selected = Math.max(0, Math.min(selected, count - 1));
        int first = count <= 3 ? 0 : Math.max(0, selected - 1);
        boolean media = tab == MEDIA, address = tab == ADDRESS;
        int pitch = media ? 64 : 57;
        for (int i = first; i < Math.min(count, first + 3); i++) {
            int y = TOP + (i - first) * pitch;
            if (i == selected) focus(c, true, y);
            int color = ui.artwork.color(i == selected ? "Highlight_text" : "Text");
            int save = c.save();
            try {
                // The controller can overlay a thumbnail at x169..223 on the Picture row.
                c.clipRect(4, y, media && i == 0 ? 169 : 231, y + pitch);
                String value = values.get(i);
                int icon = icons[i];
                // Addresses distinguish Work and Home even before any value is entered.
                if (icon > 0 && (address || (value != null && !value.isEmpty()))) {
                    c.drawBitmap(ui.artwork.icon(icon), 4, y + (address ? 4 : media ? 29 : 31), null);
                }
                ui.text(c, labels.get(i), address ? 32 : 4, y + 24, 25, color);
                int x = media ? (icon > 0 ? 34 : 4) : 32;
                c.clipRect(x, y, 231, y + pitch);
                int pan = i == selected ? ui.contactPan(i, value, 22, 231 - x) : 0;
                ui.text(c, value, x - pan, y + (media ? 46 : 49), 22, color);
            } finally {
                c.restoreToCount(save);
            }
        }
        if (count - first == 2) divider(c, 239);
        if (count > 3) scrollbar(c, first, count, 3);
        ui.softkeys(c, left, right);
    }

    void reader(Canvas c, String name, List<String> values, int[] icons, int selected,
                String left, String right) throws IOException {
        c.drawBitmap(ui.firmwareSized("Title_image", 234, 68), 0, NativeChrome.STATUS_HEIGHT, null);
        c.drawBitmap(ui.artwork.icon(60269), 4, 48, null);
        int header = c.save();
        c.clipRect(30, 28, 234, 93);
        ui.centered(c, name, 52, 22, ui.artwork.color("Title_text"));
        c.restoreToCount(header);
        int count = values.size();
        selected = Math.max(0, Math.min(selected, count - 1));
        int first = Math.max(0, selected - 5);
        for (int i = first; i < Math.min(count, first + 6); i++) {
            int y = TOP + (i - first) * 31;
            if (i == selected) focus(c, false, y);
            if (icons[i] > 0) c.drawBitmap(ui.artwork.icon(icons[i]), 4, y + 4, null);
            int save = c.save();
            try {
                c.clipRect(31, y, 231, y + 31);
                int pan = i == selected ? ui.contactPan(i, values.get(i), 25, 200) : 0;
                ui.text(c, values.get(i), 31 - pan, y + 24, 25,
                        ui.artwork.color(i == selected ? "Highlight_text" : "Text"));
            } finally {
                c.restoreToCount(save);
            }
        }
        if (count - first < 6) divider(c, TOP + (count - first) * 31 + 16);
        if (count > 6) scrollbar(c, first, count, 6);
        ui.softkeys(c, left, right);
    }

    private void focus(Canvas c, boolean field, int y) throws IOException {
        // Approximate the effective opacity of the two VanillaGlow highlights on the LCD.
        pixels.setAlpha(field ? 195 : 185);
        if (field) c.drawBitmap(ui.firmwareSized("Highlight_image", 194, 58), 18, y, pixels);
        else c.drawBitmap(ui.firmwareSized("Highlight_small_image", 200, 32), 15, y, pixels);
    }

    private void divider(Canvas c, int y) throws IOException {
        pixels.setColor(ui.artwork.color("Text"));
        c.drawRect(57, y, 175, y + 1, pixels);
    }

    private void scrollbar(Canvas c, int first, int count, int visible) throws IOException {
        int height = BOTTOM - TOP;
        int thumb = Math.max(6, height * (100 * visible / count) / 100 - 2);
        int offset = Math.min(first, count - visible);
        int y = TOP + 1 + (int) ((long) (height - thumb - 2) * offset / (count - visible));
        pixels.setColor(ui.artwork.color("Scrollbar_background"));
        pixels.setAlpha(128);
        c.drawRect(231, TOP, 240, BOTTOM, pixels);
        int face = ui.artwork.color("Scrollbar_slider");
        pixels.setColor(bevel(face, 0.70f));
        c.drawRect(232, y, 239, y + thumb, pixels);
        pixels.setColor(bevel(face, 1.11f));
        c.drawRect(232, y, 238, y + thumb - 1, pixels);
        pixels.setColor(face);
        c.drawRect(233, y + 1, 238, y + thumb - 1, pixels);
    }

    private static int bevel(int color, float scale) {
        return Color.rgb(Math.min(255, Math.round(Color.red(color) * scale)),
                Math.min(255, Math.round(Color.green(color) * scale)),
                Math.min(255, Math.round(Color.blue(color) * scale)));
    }
}
