package dev.k770.nativeui.media;

import android.graphics.Canvas;
import android.graphics.Paint;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import java.util.List;

/** Music player side lists on the 240 x 320 LCD. Caller supplies translated rows. */
final class MusicMoreView {
    private static final int ROW = 31, VISIBLE = 6;
    private final SonyUi ui;
    private final MusicLabels labels;
    private final Paint paint = new Paint();
    private int parentTop = 188;

    MusicMoreView(SonyUi ui) {
        this.ui = ui;
        labels = new MusicLabels(ui);
    }

    private static boolean hasArrow(int[] submenus, int index) {
        if (submenus != null) {
            for (int item : submenus) if (item == index) return true;
        }
        return false;
    }

    private void fill(Canvas c, int left, int top, int right, int bottom, int color) {
        paint.setColor(color);
        c.drawRect(left, top, right, bottom, paint);
    }

    void draw(Canvas c, List<String> items, int selected, int[] submenus, boolean nested)
            throws IOException {
        int count = items.size();
        if (count == 0) return;
        int rows = Math.min(VISIBLE, count);
        int first = Math.max(0, Math.min(selected, count - 1) - rows + 1);
        // files-recovery-a 071/075/089/103/108: fixed bottom, 9px total padding.
        // 109: only the parent list gets another wash, with the child raised by 15px.
        int left = nested ? 54 : 28;
        int bottom = nested ? 275 : 290;
        int top = bottom - rows * ROW - 9;
        if (!nested) parentTop = top;
        int dim = ui.artwork.color("Popup_dim");
        int wash = dim == 0xffffffff ? 0x68d8e8d8 : 0x68000000 | (dim & 0xffffff);
        fill(c, nested ? 28 : 0, nested ? parentTop : 28, 240, 290, wash);

        fill(c, left, top, 240, bottom, ui.artwork.color("Morelist_frame"));
        fill(c, left + 1, top + 1, 238, bottom - 2, ui.artwork.color("Morelist"));
        if (ui.artwork.optional("Morelist_image") != null) {
            c.drawBitmap(ui.firmwareSized("Morelist_image", 237 - left, bottom - top - 3),
                    left + 1, top + 1, null);
        }
        if (selected >= first && selected < first + rows) {
            c.drawBitmap(ui.firmwareSized("Morelist_highlight_image", 176, 33),
                    nested ? 58 : 41, top + 6 + ROW * (selected - first), null);
        }
        int text = ui.artwork.color("Morelist_text");
        int focus = ui.artwork.color("Morelist_highlight_text");
        int right = count > VISIBLE ? 231 : 238;
        for (int row = 0; row < rows; row++) {
            int index = first + row;
            int y = top + 6 + ROW * row;
            boolean arrow = hasArrow(submenus, index);
            int saved = c.save();
            c.clipRect(left + 1, y, arrow ? 215 : right, y + 33);
            ui.text(c, items.get(index), left + 5, y + 24, 25, index == selected ? focus : text);
            c.restoreToCount(saved);
            if (arrow) {
                // The source icon has a faint extra column beyond the 8px marker.
                saved = c.save();
                c.clipRect(217, y, 225, y + ROW);
                c.drawBitmap(ui.artwork.icon(60220), 215, y + 4, null);
                c.restoreToCount(saved);
            }
        }
        if (count > VISIBLE) {
            int height = bottom - top - 4;
            int thumb = Math.max(10, height * rows / count);
            int y = top + 2 + (height - thumb) * first / (count - rows);
            fill(c, 231, top + 2, 239, bottom - 2, ui.artwork.color("Morelist_scrollbar_background"));
            fill(c, 232, y, 238, y + thumb, ui.artwork.color("Morelist_scrollbar_slider"));
        }
        ui.softkeys(c, labels.t("Select"), "");
    }
}
