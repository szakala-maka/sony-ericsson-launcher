package dev.k770.nativeui.mms;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import java.util.List;

/** 240 x 320 picture-message editor. The controller owns focus, media and softkeys. */
final class MmsComposerView {
    private static final int TEXT = -1, PICTURE = -2;
    private static final int[] ICONS = {62151, 62157, 62153, 62149, 62155, 62160};
    private static final String[] ACTIONS = {"Add picture", "Slide", "Add sound", "Camera", "Edit text", "Preview"};
    private final SonyUi ui;
    private final Paint paint = new Paint();
    private final Rect image = new Rect();
    private String wrapped;
    private List<String> lines;

    MmsComposerView(SonyUi ui) {
        this.ui = ui;
        paint.setTypeface(ui.artwork.regular);
        paint.setTextSize(25);
        paint.setFontFeatureSettings("kern=0,liga=0");
    }

    void draw(Canvas c, MmsMessage message, int slide, int tool, Bitmap picture,
              String left, String right) throws IOException {
        int count = message.slides.size();
        slide = Math.max(0, Math.min(slide, count - 1));
        MmsMessage.Slide s = count == 0 ? new MmsMessage.Slide() : message.slides.get(slide);
        boolean hasImage = s.media.length != 0 && s.mime.startsWith("image/");
        boolean sound = s.audio.length != 0 || (s.media.length != 0 && s.mime.startsWith("audio/"));
        boolean focused = tool == TEXT;
        if (!s.text.equals(wrapped)) {
            lines = ui.wrap(s.text.replace("\r\n", "\n").replace('\r', '\n'), 25, 213);
            wrapped = s.text;
        }

        int save = c.save();
        try {
            c.clipRect(0, 28, 240, 290);
            header(c, slide, Math.max(1, count), message);
            c.drawBitmap(ui.artwork.icon(61109), 0, 56, null);
            if (s.background != 0) fill(c, 0, 56, 231, 253, s.background);
            // Writer 141/169 place both slide bodies one pixel lower than 050/130.
            int inset = count > 1 ? 1 : 0;
            int top = 85 + inset, bottom = 247;
            if (hasImage && picture != null) {
                fit(picture, s.textTop);
                if (s.textTop) {
                    bottom = image.top - 7;
                } else {
                    image.offset(0, inset);
                    top = image.bottom + 7;
                    // The second populated line pushes the viewport down to the caret.
                    if (top > 187 && twoLines()) {
                        int shift = focused ? top - 187 : 0;
                        image.offset(0, -shift);
                        top -= shift;
                        bottom = top + 66;
                    }
                }
                c.drawBitmap(picture, null, image, null);
                if (tool == PICTURE) outline(c);
            }
            field(c, s, top, bottom, focused);
            scrollbar(c, bottom, focused);
            if (sound) c.drawBitmap(ui.artwork.icon(62153), 5, 57, null);
            toolbar(c, tool, hasImage);
        } finally {
            c.restoreToCount(save);
        }
        ui.softkeys(c, left, right);
    }

    private boolean twoLines() {
        return lines.size() > 2 || (lines.size() == 2 && !lines.get(1).isEmpty());
    }

    private void header(Canvas c, int slide, int count, MmsMessage message) throws IOException {
        c.drawBitmap(ui.artwork.icon(61111), 0, 28, null);
        c.drawBitmap(ui.artwork.icon(slide > 0 ? 62140 : 62139), 74, 29, null);
        c.drawBitmap(ui.artwork.icon(60579), 87, 29, null);
        c.drawBitmap(ui.artwork.icon(slide + 1 < count ? 62138 : 62137), 158, 29, null);
        String pages = (slide + 1) + (count > 9 ? "/" : " / ") + count;
        paint.setTextSize(18);
        ui.text(c, pages, 134 - Math.round(paint.measureText(pages) / 2), 48, 18, Color.WHITE);
        // Display estimate only. The firmware itself disagrees after a resize/reopen.
        long bytes = 0;
        for (MmsMessage.Slide s : message.slides) bytes += s.media.length + s.audio.length;
        long kb = 1 + (bytes + 1023) / 1024 + (message.payloadBytes() - bytes) / 1024;
        String size = kb + ui.text("KB");
        ui.text(c, size, 236 - Math.round(paint.measureText(size)), 48, 18, Color.WHITE);
    }

    private void fit(Bitmap picture, boolean textTop) {
        // Call (176x144) occupies 119x96 below the field and 149x121 above it.
        // Contour (240x320) occupies 89x120 above it. Keep the centre at x=115.
        int w = picture.getWidth(), h = picture.getHeight();
        int maxHeight = textTop ? (twoLines() ? 86 : 96) : 120;
        boolean landscape = w >= h;
        int width = Math.min(221, Math.max(1, (int) ((maxHeight + (landscape ? 2 : 0)) * (double) w / h)));
        if ((width & 1) == 0) width--;
        int height = Math.min(maxHeight + (!textTop && landscape ? 1 : 0),
                Math.max(1, (int) Math.round((width + 1) * (double) h / w)));
        int x = (231 - width) / 2, y = textTop ? 245 - height : 63;
        image.set(x, y, x + width, y + height);
    }

    private void outline(Canvas c) {
        int l = image.left - 2, t = image.top - 2, r = image.right + 2, b = image.bottom + 2;
        for (int x = l; x < r; x += 2) {
            int color = (x - l) % 4 == 0 ? Color.WHITE : Color.BLACK;
            fill(c, x, t, Math.min(x + 2, r), t + 1, color);
            fill(c, x, b - 1, Math.min(x + 2, r), b, color);
        }
        for (int y = t; y < b; y += 2) {
            int color = (y - t) % 4 == 0 ? Color.WHITE : Color.BLACK;
            fill(c, l, y, l + 1, Math.min(y + 2, b), color);
            fill(c, r - 1, y, r, Math.min(y + 2, b), color);
        }
    }

    private void field(Canvas c, MmsMessage.Slide s, int top, int bottom, boolean focused) throws IOException {
        int paper = s.background != 0 ? s.background : focused ? Color.WHITE : 0xffe6eae6;
        int ink = s.foreground != 0 ? s.foreground : Color.BLACK;
        paint.setTextSize(25);
        paint.setColor(Color.BLACK);
        c.drawRoundRect(5, top, 226, bottom, 4, 4, paint);
        paint.setColor(paper);
        c.drawRoundRect(6, top + 1, 225, bottom - 1, 3, 3, paint);
        if (!focused && s.background == 0) {
            if (top < 159) fill(c, 8, top + 1, 223, Math.min(160, bottom - 1), 0xffeeeeee);
            if (bottom > 231) fill(c, 8, Math.max(top + 1, 230), 223, bottom - 1, 0xffe6e6e6);
        }
        if (focused) {
            paint.setColor(Color.BLACK);
            c.drawRoundRect(130, top - 23, 225, top + 2, 4, 4, paint);
            fill(c, 131, top - 22, 224, top + 2, paper);
            c.drawBitmap(ui.artwork.icon(sentenceStart(s.text) ? 60323 : 60318), 133, top - 23, null);
            c.drawBitmap(ui.artwork.icon(60322), 164, top - 23, null);
        }
        int save = c.save();
        c.clipRect(6, top + 1, 225, bottom - 1);
        int rows = Math.max(1, (bottom - top + 9) / 32);
        int first = focused ? Math.max(0, lines.size() - rows) : 0;
        for (int i = first; i < Math.min(first + rows, lines.size()); i++) {
            int baseline = top + 25 + (i - first) * 32;
            String line = lines.get(i);
            ui.text(c, line, 9, baseline, 25, ink);
            if (focused && i == lines.size() - 1) {
                int x = Math.min(223, 8 + Math.round(paint.measureText(line)));
                fill(c, x, baseline - 17, x + 1, baseline + 2, ink);
            }
        }
        c.restoreToCount(save);
    }

    private static boolean sentenceStart(String text) {
        int i = text.length();
        while (i > 0 && text.charAt(i - 1) == ' ') i--;
        return i == 0 || "\n\r.!?".indexOf(text.charAt(i - 1)) >= 0;
    }

    private void scrollbar(Canvas c, int bottom, boolean focused) {
        int start = focused && bottom > 247 ? 60 : 57;
        int end = bottom > 247 ? (focused ? 240 : 238) : 247;
        fill(c, 231, 56, 240, 253, 0x8052669c);
        fill(c, 232, start, 239, end, 0xff949594);
        fill(c, 232, start, 238, end - 1, 0xffeeeeee);
        fill(c, 233, start + 1, 238, end - 1, 0xffd5d6d5);
    }

    private void toolbar(Canvas c, int tool, boolean hasImage) throws IOException {
        boolean raised = tool >= 0 && tool < ICONS.length;
        c.drawBitmap(ui.artwork.icon(62158), 0, raised ? 237 : 253, null);
        if (raised) {
            fill(c, 0, 210, 240, 237, 0x80525563);
            String label = tool == 0 && hasImage ? "Picture options" : ACTIONS[tool];
            ui.centered(c, ui.text(label), 231, 25, Color.WHITE);
        }
        for (int i = 0; i < ICONS.length; i++) {
            int x = 40 * i;
            if (i == tool) {
                paint.setColor(0x99ffffff);
                c.drawRoundRect(x, 242, x + 40, 285, 4, 4, paint);
                c.drawBitmap(ui.artwork.icon(ICONS[i] - 1), x, 243, null);
            } else {
                c.drawBitmap(ui.artwork.icon(ICONS[i]), x + 5, raised ? 248 : 256, null);
            }
        }
    }

    private void fill(Canvas c, int x, int y, int right, int bottom, int color) {
        paint.setColor(color);
        c.drawRect(x, y, right, bottom, paint);
    }
}
