package dev.k770.nativeui.messages;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.provider.Telephony.Sms;
import dev.k770.nativeui.MenuMotion;
import dev.k770.nativeui.NativeChrome;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import java.util.List;

/** A nonempty detail gives an item the two-line message layout. Templates use one line. */
final class MessageListView {
    private static final int TOP = 64, BOTTOM = NativeChrome.SOFTKEY_TOP, RIGHT = 231;
    private static final int SINGLE = 31, DOUBLE = 61;
    private final SonyUi ui;
    private final Paint pixels = new Paint();
    private final Paint font = new Paint(Paint.ANTI_ALIAS_FLAG);

    MessageListView(SonyUi ui) {
        this.ui = ui;
        font.setTypeface(ui.artwork.regular);
        font.setFontFeatureSettings("kern=0,liga=0");
    }

    // MSG_UI_*_ICN. Saving an Android message leaves its direction and read state intact.
    int icon(int smsType, boolean read, boolean saved) {
        switch (smsType) {
            case Sms.MESSAGE_TYPE_INBOX: return read ? 60799 : 60836;
            case Sms.MESSAGE_TYPE_SENT: return 60829;
            case Sms.MESSAGE_TYPE_DRAFT:
            case Sms.MESSAGE_TYPE_OUTBOX:
            case Sms.MESSAGE_TYPE_QUEUED: return 60844;
            case Sms.MESSAGE_TYPE_FAILED: return 60811;
            default: return 0;
        }
    }

    int templateIcon() { return 60840; }
    int newTemplateIcon() { return 0; }

    private static int pitch(List<String> details, int index) {
        return details.get(index).isEmpty() ? SINGLE : DOUBLE;
    }

    void draw(Canvas c, String title, List<String> primary, List<String> secondary,
              int[] icons, int selected, String left, String right) throws IOException {
        ui.title(c, title);
        int count = primary.size();
        if (count > 0) {
            selected = Math.max(0, Math.min(selected, count - 1));
            // Fit whole rows, including a possible one-line shortcut among two-line messages.
            int first = selected, focus = TOP, end = selected + 1;
            int bottom = TOP + pitch(secondary, selected);
            while (first > 0 && bottom + pitch(secondary, first - 1) <= BOTTOM) {
                int height = pitch(secondary, --first);
                focus += height;
                bottom += height;
            }
            while (end < count && bottom + pitch(secondary, end) <= BOTTOM) {
                bottom += pitch(secondary, end++);
            }
            MenuMotion.Rows fx = ui.messageMotion(title, focus, end - first);
            int save = c.save();
            try {
                c.clipRect(0, TOP, RIGHT, BOTTOM);
                boolean two = pitch(secondary, selected) == DOUBLE;
                pixels.setAlpha(fx == null ? 255 : fx.alpha(selected - first));
                c.drawBitmap(ui.firmwareSized("Highlight_small_image", two ? 194 : 200, two ? 58 : 33),
                        two ? 18 : 15, fx == null ? focus : fx.y, pixels);
                int y = TOP;
                for (int i = first; i < end; i++) {
                    row(c, primary.get(i), secondary.get(i), icons[i], i, i - first, y, i == selected, fx);
                    y += pitch(secondary, i);
                }
                if (end == count) {
                    int line = bottom + (pitch(secondary, end - 1) == DOUBLE ? 25 : 16);
                    if (line < BOTTOM) {
                        pixels.setColor(ui.artwork.color("Text"));
                        if (fx != null) pixels.setAlpha(fx.alpha(end - first - 1));
                        c.drawRect(57, line, 175, line + 1, pixels);
                    }
                }
            } finally {
                c.restoreToCount(save);
            }
            if (end - first < count) scrollbar(c, first, end - first, count);
        }
        ui.softkeys(c, left, right);
    }

    private void row(Canvas c, String label, String detail, int icon, int index, int row,
                     int top, boolean active, MenuMotion.Rows fx) throws IOException {
        int alpha = fx == null ? 255 : fx.alpha(row);
        if (alpha == 0) return;
        int y = top - (fx == null ? 0 : fx.rise(row));
        boolean two = !detail.isEmpty();
        int bottom = y + (two ? 58 : SINGLE);
        int save = alpha == 255 ? c.save() : c.saveLayerAlpha(0, y, RIGHT, bottom, alpha);
        try {
            // Mark several keeps the draft envelope and adds a checkbox on the right.
            boolean marking = icon == 58912 || icon == 58916;
            if (marking) c.drawBitmap(ui.artwork.icon(icon), 202, y + 4, null);
            int leading = marking ? icon(Sms.MESSAGE_TYPE_DRAFT, true, false) : icon;
            if (leading != 0) c.drawBitmap(ui.artwork.icon(leading), 4, y + 4, null);
            int ink = ui.artwork.color(active ? "Highlight_text" : "Text");
            int x = two ? 46 : icon == 0 ? 4 : 31;
            // MenuMotion owns one pan per selection. Prefer the preview if both lines overflow.
            boolean scrolling = active && fx != null;
            boolean longLabel = line(c, label, x, y, marking ? 200 : 226, 25, ink, index, scrolling ? fx : null);
            if (two) line(c, detail, 31, y + 25, 226, 22, ink, index, scrolling && !longLabel ? fx : null);
        } finally {
            c.restoreToCount(save);
        }
    }

    private boolean line(Canvas c, String value, int x, int top, int edge, int size, int ink,
                         int index, MenuMotion.Rows fx) {
        font.setTextSize(size);
        int width = edge - x;
        int fit = font.breakText(value, true, width, null);
        boolean overflow = fit < value.length();
        int pan = fx != null && overflow ? fx.pan(index, value, font.measureText(value) - width) : 0;
        // The stationary Drafts and Templates previews end on whole glyphs.
        if (pan == 0 && overflow) value = value.substring(0, fit);
        int save = c.save();
        try {
            c.clipRect(x, top, edge, top + SINGLE);
            ui.text(c, value, x - pan, top + 24, size, ink);
        } finally {
            c.restoreToCount(save);
        }
        return overflow;
    }

    private void scrollbar(Canvas c, int first, int visible, int count) throws IOException {
        int height = BOTTOM - TOP - 1;
        int thumb = Math.max(10, height * visible / count);
        int y = TOP + 1 + (height - thumb) * first / (count - visible);
        pixels.setColor(ui.artwork.color("Scrollbar_background"));
        c.drawRect(RIGHT, TOP + 1, 240, BOTTOM, pixels);
        pixels.setColor(ui.artwork.color("Scrollbar_slider"));
        c.drawRect(232, y, 239, y + thumb, pixels);
    }
}
