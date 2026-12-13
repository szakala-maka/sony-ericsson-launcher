package dev.k770.nativeui.files;

import android.graphics.Canvas;
import android.graphics.Paint;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import java.util.List;

/** More and its flyout over the caller's already drawn 240 x 320 folder. */
final class FileOptionsView {
    private static final int LEFT = 28, BOTTOM = 290, PITCH = 31, VISIBLE = 6;
    private final SonyUi ui;
    private final FileOptionsLabels labels;
    private final Paint paint = new Paint();
    private int parentTop, anchor, first, previousCount;

    FileOptionsView(SonyUi ui) {
        this.ui = ui;
        labels = new FileOptionsLabels(ui);
        paint.setTypeface(ui.artwork.regular);
        paint.setTextSize(25);
        paint.setSubpixelText(false);
        paint.setFontFeatureSettings("kern=0,liga=0");
    }

    private static boolean arrow(int[] arrows, int index) {
        if (arrows != null) {
            for (int row : arrows) if (row == index) return true;
        }
        return false;
    }

    private void fill(Canvas c, int left, int top, int right, int bottom, int color) {
        paint.setColor(color);
        c.drawRect(left, top, right, bottom, paint);
    }

    private int parentStart(List<String> items, int selected) {
        int count = items.size();
        if (count <= VISIBLE || count != previousCount || selected <= 0) first = 0;
        previousCount = count;
        if (count > VISIBLE && selected > 0 && selected < count) {
            // At the end the sixth row is a divider. Keep the adjoining Mark and
            // View mode rows together even with additional Android actions below.
            if (labels.t("View mode").equals(items.get(selected))
                    && labels.t("Mark").equals(items.get(selected - 1))) {
                first = selected - 1;
            } else if (selected < first) {
                first = Math.max(0, selected - 1);
            } else if (selected >= first + VISIBLE - 1) {
                first = selected - (VISIBLE - 2);
            }
            first = Math.min(first, count - VISIBLE + 1);
        }
        return first;
    }

    private int childLeft(List<String> items) {
        int width = 110;
        for (String item : items) width = Math.max(width, Math.round(paint.measureText(item)) + 11);
        return Math.max(LEFT, 240 - width);
    }

    private int childTop(int height) {
        // files-final-b 030/035/050 align the lower edge one row below the
        // parent centre. The taller flyout in 058/112 opens below or shifts up.
        int top = anchor + PITCH - height;
        if (height <= 3 * PITCH + 9 && top >= parentTop && top + height <= BOTTOM) return top;
        if (anchor + height <= BOTTOM) return anchor;
        return BOTTOM - 15 - height;
    }

    void draw(Canvas c, List<String> items, int selected, int[] arrows, boolean child)
            throws IOException {
        int count = items.size();
        if (count == 0) return;
        int rows = Math.min(count, VISIBLE);
        int start = child ? Math.max(0, Math.min(selected, count - 1) - rows + 1)
                : parentStart(items, selected);
        int height = rows * PITCH + 9;
        int left = child ? childLeft(items) : LEFT;
        int top = child ? childTop(height) : BOTTOM - height;
        int bottom = top + height;
        if (!child) {
            parentTop = top;
            anchor = top + 22 + PITCH * (selected - start);
        }

        // A nested panel washes only the parent. The underlying folder already
        // received its single wash, and the status bar remains untouched.
        int dim = ui.artwork.color("Popup_dim");
        int wash = dim == 0xffffffff ? 0x68d8e8d8 : 0x68000000 | (dim & 0xffffff);
        fill(c, child ? LEFT : 0, child ? parentTop : 28, 240, BOTTOM, wash);
        fill(c, left, top, 240, bottom, ui.artwork.color("Morelist_frame"));
        fill(c, left + 1, top + 1, 238, bottom - 2, ui.artwork.color("Morelist"));
        if (ui.artwork.optional("Morelist_image") != null) {
            c.drawBitmap(ui.firmwareSized("Morelist_image", 237 - left, height - 3),
                    left + 1, top + 1, null);
        }

        int right = count > VISIBLE ? 229 : 238;
        if (selected >= start && selected < start + rows) {
            int width = Math.min(176, right - left - 1);
            int x = child ? left + 1 + (right - left - 1 - width) / 2 : 41;
            int saved = c.save();
            c.clipRect(left + 1, top + 1, right, bottom - 2);
            c.drawBitmap(ui.firmwareSized("Morelist_highlight_image", width, 33),
                    x, top + 6 + PITCH * (selected - start), null);
            c.restoreToCount(saved);
        }
        int text = ui.artwork.color("Morelist_text");
        int focus = ui.artwork.color("Morelist_highlight_text");
        for (int row = 0; row < rows; row++) {
            int index = start + row;
            int y = top + 6 + PITCH * row;
            if (index == count) {
                fill(c, 79, y + 16, 180, y + 17, text);
                break;
            }
            boolean submenu = arrow(arrows, index);
            int saved = c.save();
            c.clipRect(left + 1, y, submenu ? 215 : right, y + 33);
            ui.text(c, items.get(index), left + 5, y + 24, 25, index == selected ? focus : text);
            c.restoreToCount(saved);
            if (submenu) {
                saved = c.save();
                c.clipRect(217, y, 225, y + PITCH);
                c.drawBitmap(ui.artwork.icon(60220), 215, y + 4, null);
                c.restoreToCount(saved);
            }
        }
        if (count > VISIBLE) scrollbar(c, top, bottom, start, count);
        String action = selected >= 0 && selected < count ? items.get(selected) : "";
        boolean info = !child && (labels.t("Mark").equals(action) || labels.t("Use as").equals(action));
        ui.softkeys(c, labels.t("Select"), info ? labels.t("Info") : "");
    }

    private void scrollbar(Canvas c, int top, int bottom, int start, int count) throws IOException {
        int track = bottom - top - 5;
        int length = Math.max(10, (track * VISIBLE / count) & ~1);
        int offset = (track - length) * Math.min(start, count - VISIBLE) / (count - VISIBLE);
        int y = top + 2 + (offset & ~1);
        // The track blends with the panel, while the bevel and face are opaque.
        int tint = ui.artwork.color("Morelist_scrollbar_background");
        fill(c, 229, top + 1, 238, bottom - 2, 0x80000000 | (tint & 0xffffff));
        fill(c, 230, y, 237, y + length, 0xff525052);
        fill(c, 230, y, 236, y + length - 1, 0xffc5c6c5);
        fill(c, 231, y + 1, 236, y + length - 1, ui.artwork.color("Morelist_scrollbar_slider"));
    }
}
