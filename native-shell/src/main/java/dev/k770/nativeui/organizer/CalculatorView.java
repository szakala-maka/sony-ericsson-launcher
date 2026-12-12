package dev.k770.nativeui.organizer;

import android.graphics.Canvas;
import android.graphics.Paint;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;

/** Original calculator display and seven-key operator strip on the 240 x 320 LCD. */
public final class CalculatorView {
    private static final int KEYS = 58820, FOCUS = 58821, SYMBOLS = 58822;
    private final SonyUi ui;
    private final Paint fill = new Paint();
    private final Paint number = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stored = new Paint(Paint.ANTI_ALIAS_FLAG);

    public CalculatorView(SonyUi ui) {
        this.ui = ui;
        number.setTypeface(ui.artwork.regular);
        number.setFontFeatureSettings("kern=0,liga=0");
        number.setTextSize(30);
        number.setTextAlign(Paint.Align.RIGHT);
        stored.setTypeface(ui.artwork.bold);
        stored.setFontFeatureSettings("kern=0,liga=0");
        stored.setTextSize(20);
    }

    /** The controller supplies complete display lines, including any operators and signs. */
    public void draw(Canvas c, String title, String first, String second, String result,
                     String memory, int selected) throws IOException {
        int screen = c.save();
        try {
            c.clipRect(0, 28, 240, 320);
            ui.background(c);
            ui.title(c, title);
            paper(c);

            int display = c.save();
            c.clipRect(10, 75, 229, 239);
            if (!memory.isEmpty()) c.drawText("M: " + memory, 23, 99, stored);
            c.drawText(first, 225, 168, number);
            c.drawText(second, 225, 201, number);
            c.drawText(result, 225, 234, number);
            c.restoreToCount(display);

            // The symbols form a single transparent overlay above the orange tile.
            c.drawBitmap(ui.artwork.icon(KEYS), 0, 248, null);
            c.drawBitmap(ui.artwork.icon(FOCUS), 4 + 34 * selected, 254, null);
            c.drawBitmap(ui.artwork.icon(SYMBOLS), 4, 254, null);
            ui.softkeys(c, ui.text("Select"), ui.text("More"));
        } finally {
            c.restoreToCount(screen);
        }
    }

    private void paper(Canvas c) {
        // The bottom and right edges extend one pixel down and right. Paint each
        // translucent pixel once, including the corners of the offset outline.
        fill.setColor(0xb1000000);
        c.drawRect(9, 74, 230, 75, fill);
        c.drawRect(9, 75, 10, 239, fill);
        c.drawRect(229, 75, 231, 239, fill);
        c.drawRect(9, 239, 231, 240, fill);
        c.drawRect(10, 240, 231, 241, fill);
        fill.setColor(0xbcffffff);
        c.drawRect(10, 75, 229, 239, fill);
        fill.setColor(0xff000000);
        c.drawRect(23, 205, 226, 206, fill);
    }
}
