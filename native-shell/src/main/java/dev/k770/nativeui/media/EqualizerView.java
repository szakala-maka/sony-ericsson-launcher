package dev.k770.nativeui.media;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;

/** Music settings on the 240 x 320 LCD. The player supplies the backdrop and status bar. */
final class EqualizerView {
    static final int MAX = 16;
    private static final int[] LABELS = {4183, 4107, 4269, 4235};
    // Filled segments in Normal, Bass, Voice and Treble boost order.
    private static final int[][] PRESETS = {
        {8, 8, 8, 8, 8},
        {13, 8, 8, 8, 11},
        {8, 8, 8, 14, 8},
        {8, 8, 8, 8, 14}
    };

    private final SonyUi ui;
    private final Paint pixels = new Paint();

    EqualizerView(SonyUi ui) {
        this.ui = ui;
        pixels.setFilterBitmap(false);
    }

    static int[] preset(int index) {
        return PRESETS[index].clone();
    }

    private String slot(int id) throws IOException {
        return ui.artwork.language.slot(id);
    }

    void draw(Canvas c, int preset, int[] levels, int band) throws IOException {
        ui.title(c, slot(4138));
        c.drawBitmap(ui.artwork.icon(60465), 0, 64, pixels);
        Bitmap well = ui.artwork.icon(60466);
        Bitmap fill = ui.artwork.icon(60467);
        for (int i = 0; i < 5; i++) {
            int x = 48 + 30 * i;
            c.drawBitmap(well, x, 73, pixels);
            // The bank strip has sixteen 6px segments separated by transparent scanlines.
            int count = Math.max(0, Math.min(MAX, levels[i]));
            if (count > 0) {
                int save = c.save();
                c.clipRect(x + 1, 74 + 7 * (MAX - count), x + 23, 185);
                c.drawBitmap(fill, x + 1, 74, pixels);
                c.restoreToCount(save);
            }
            if (i == band) {
                pixels.setColor(Color.RED);
                pixels.setStyle(Paint.Style.STROKE);
                c.drawRect(x - 0.5f, 72.5f, x + 24.5f, 186.5f, pixels);
                pixels.setStyle(Paint.Style.FILL);
            }
        }

        // Voice and Treble boost both occupy the middle row on their scrolled pages.
        int first = Math.max(0, preset - 1);
        int save = c.save();
        int top = 195 + 31 * (preset - first);
        c.clipRect(15, top, 215, top + 32);
        c.drawBitmap(ui.firmwareSized("Highlight_small_image", 200, 33), 15, top, pixels);
        c.restoreToCount(save);
        save = c.save();
        c.clipRect(4, 195, 231, 290);
        for (int i = first; i < LABELS.length && i < first + 3; i++) {
            // A reopened manual curve leaves Normal in the regular text colour (step 132).
            boolean focus = i == preset && !(band >= 0 && preset == 0);
            ui.text(c, slot(LABELS[i]), 4, 219 + 31 * (i - first), 25,
                    ui.artwork.color(focus ? "Highlight_text" : "Text"));
        }
        c.restoreToCount(save);
        if (preset == 3) divider(c, 273);
        scrollbar(c, first == 0 ? 196 : 220);
        if (band >= 0) ui.softkeys(c, ui.text("Done"), slot(4201));
        else ui.softkeys(c, ui.text("Select"), slot(4159));
    }

    private void scrollbar(Canvas c, int y) throws IOException {
        pixels.setColor(ui.artwork.color("Scrollbar_background"));
        pixels.setAlpha(128);
        c.drawRect(231, 195, 240, 290, pixels);
        int face = ui.artwork.color("Scrollbar_slider");
        pixels.setColor(bevel(face, 0.70f));
        c.drawRect(232, y, 239, y + 69, pixels);
        pixels.setColor(bevel(face, 1.11f));
        c.drawRect(232, y, 238, y + 68, pixels);
        pixels.setColor(face);
        c.drawRect(233, y + 1, 238, y + 68, pixels);
    }

    private static int bevel(int color, float scale) {
        return Color.rgb(Math.min(255, Math.round(Color.red(color) * scale)),
                Math.min(255, Math.round(Color.green(color) * scale)),
                Math.min(255, Math.round(Color.blue(color) * scale)));
    }

    void mode(Canvas c, boolean shuffle, int repeat, int selected) throws IOException {
        ui.title(c, slot(4191));
        setting(c, 64, slot(4225), toggle(shuffle), selected == 0);
        // The launcher also supports repeat-one through its star shortcut.
        setting(c, 121, slot(4157), repeat == 2 ? "One" : toggle(repeat == 1), selected == 1);
        divider(c, 207);
        ui.softkeys(c, ui.text("Select"), "");
    }

    void stereo(Canvas c, boolean enabled) throws IOException {
        String title = slot(4230);
        ui.title(c, title);
        setting(c, 64, title, toggle(enabled), true);
        divider(c, 150);
        ui.softkeys(c, ui.text("Select"), "");
    }

    private String toggle(boolean enabled) throws IOException {
        return ui.text(enabled ? "On" : "Off");
    }

    private void setting(Canvas c, int y, String label, String value, boolean focus) throws IOException {
        if (focus) c.drawBitmap(ui.firmwareSized("Highlight_image", 194, 58), 18, y, pixels);
        int ink = ui.artwork.color(focus ? "Highlight_text" : "Text");
        int save = c.save();
        c.clipRect(4, y, 231, y + 57);
        ui.text(c, label, 4, y + 24, 25, ink);
        ui.text(c, value, 4, y + 49, 22, ink);
        c.restoreToCount(save);
    }

    private void divider(Canvas c, int y) throws IOException {
        pixels.setColor(ui.artwork.color("Text"));
        c.drawRect(57, y, 175, y + 1, pixels);
    }
}
