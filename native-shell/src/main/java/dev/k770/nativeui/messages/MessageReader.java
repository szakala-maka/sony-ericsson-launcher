package dev.k770.nativeui.messages;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import java.text.BreakIterator;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Original 240x320 draft View and text-template Preview. The host supplies the status bar. */
final class MessageReader {
    private static final int BOTTOM = 290, PITCH = 24, FONT = 22;
    private static final int DRAFT_TOP = 96, TEMPLATE_TOP = 64;
    private final SonyUi ui;
    private final Paint font = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pixels = new Paint();
    private final List<String> lines = new ArrayList<>();
    private String previous, recipient, date;
    private int top;

    MessageReader(SonyUi ui) {
        this.ui = ui;
        font.setTypeface(ui.artwork.regular);
        font.setFontFeatureSettings("kern=0,liga=0");
        font.setTextSize(FONT);
    }

    /** Empty title expects "recipient\ndate\nbody". Named previews take the whole body. */
    int draw(Canvas c, String title, String text, int scroll, String left, String right) throws IOException {
        boolean draft = title == null || title.isEmpty();
        int bodyTop = draft ? DRAFT_TOP : TEMPLATE_TOP;
        int height = BOTTOM - bodyTop - 2;
        int rows = height / PITCH;
        if (text == null) text = "";
        if (top != bodyTop || !text.equals(previous)) {
            layout(text, draft, rows);
            previous = text;
            top = bodyTop;
        }
        int last = Math.max(0, lines.size() - rows);
        int first = Math.max(0, Math.min(scroll, last));
        int rightEdge = last == 0 ? 240 : 231;
        int offset = first * PITCH;
        // The middle draft LCD moves 32 px. Snap intermediate positions up to
        // 16 px and bottom-align the final row, including a partial template row.
        if (first > 0) offset = first == last ? lines.size() * PITCH - height : (offset + 15) / 16 * 16;

        if (draft) {
            int ink = ui.artwork.color("Title_text");
            int saved = c.save();
            try {
                c.clipRect(0, 28, 240, top);
                c.drawBitmap(ui.artwork.themeImage("Title_image"), 0, 28, null);
                ui.text(c, recipient, 3, 52, FONT, ink);
                ui.text(c, date, 3, 77, 19, ink);
            } finally {
                c.restoreToCount(saved);
            }
        } else {
            ui.title(c, title);
        }

        int saved = c.save();
        try {
            c.clipRect(0, top, rightEdge, BOTTOM);
            c.drawColor(Color.WHITE);
            int i = offset / PITCH;
            int y = top + 19 - offset % PITCH;
            for (; i < lines.size() && y - 19 < top + height; i++, y += PITCH) {
                ui.text(c, lines.get(i), 1, y, FONT, Color.BLACK);
            }
        } finally {
            c.restoreToCount(saved);
        }
        if (last > 0) scrollbar(c, height, offset);
        ui.softkeys(c, left, right);
        return first;
    }

    private void layout(String text, boolean draft, int rows) {
        String value = text.replace("\r\n", "\n").replace('\r', '\n').replace('\u0085', '\n')
                .replace('\u2028', '\n').replace('\u2029', '\n');
        recipient = date = "";
        if (draft) {
            int a = value.indexOf('\n'), b = value.indexOf('\n', a + 1);
            if (b >= 0) {
                recipient = value.substring(0, a);
                date = value.substring(a + 1, b);
                value = value.substring(b + 1);
            }
        }
        BreakIterator chars = BreakIterator.getCharacterInstance(Locale.ROOT);
        chars.setText(value);
        // Full-width drafts fit 21 digits. Reflow at 20 only when the bar appears.
        wrap(value, chars, 238, rows);
        if (lines.size() > rows) wrap(value, chars, 229, Integer.MAX_VALUE);
    }

    private void wrap(String value, BreakIterator chars, int width, int limit) {
        lines.clear();
        int start = 0;
        while (true) {
            int end = value.indexOf('\n', start);
            if (end < 0) end = value.length();
            if (start == end) lines.add("");
            while (start < end) {
                int next = fit(value, chars, start, end, width);
                int after = next;
                if (next < end) {
                    for (int p = next; p > start; p--) {
                        if (Character.isWhitespace(value.charAt(p)) && chars.isBoundary(p + 1)) {
                            next = p;
                            after = p + 1;
                            break;
                        }
                    }
                }
                lines.add(value.substring(start, next));
                start = after;
                if (lines.size() > limit) return;
            }
            if (end == value.length() || lines.size() > limit) return;
            start = end + 1;
        }
    }

    private int fit(String value, BreakIterator chars, int start, int end, int width) {
        // Bound each Paint request even for an entire SMS history on a single line.
        int stop = start + Math.min(128, end - start);
        int next;
        while (true) {
            next = start + font.breakText(value, start, stop, true, width, null);
            if (next < stop || stop == end) break;
            stop += Math.min(stop - start, end - stop);
        }
        if (!chars.isBoundary(next)) next = chars.preceding(next);
        return next > start ? next : chars.following(start);
    }

    private void scrollbar(Canvas c, int height, int offset) throws IOException {
        int track = ui.artwork.color("Scrollbar_background");
        int face = ui.artwork.color("Scrollbar_slider");
        int total = lines.size() * PITCH;
        int thumb = Math.max(6, height * (height * 100 / total) / 100);
        int percent = (int) (100L * offset / (total - height));
        int y = top + 1 + (height - thumb) * percent / 100;
        pixels.setColor(Color.WHITE);
        c.drawRect(231, top, 240, BOTTOM, pixels);
        pixels.setColor(track);
        pixels.setAlpha(128);
        c.drawRect(231, top, 240, BOTTOM, pixels);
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
