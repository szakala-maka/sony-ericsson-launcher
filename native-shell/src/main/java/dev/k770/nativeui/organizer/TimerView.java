package dev.k770.nativeui.organizer;

import android.graphics.Canvas;
import android.graphics.Paint;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;

/** Timer on the 240 x 320 LCD. The controller owns the preset and the deadline. */
public final class TimerView {
    private final SonyUi ui;
    private final Paint font = new Paint(Paint.ANTI_ALIAS_FLAG);
    private long shownSecond = -1;
    private String countdown;

    public TimerView(SonyUi ui) {
        this.ui = ui;
        font.setTypeface(ui.artwork.regular);
        font.setFontFeatureSettings("kern=0,liga=0");
    }

    /** Six HHMMSS digits. Opening the form and completing the last pair return to cursor zero. */
    public void draw(Canvas c, String title, String digits, int cursor, boolean active) throws IOException {
        ui.background(c);
        ui.title(c, title);
        c.drawBitmap(ui.artwork.themeImage("Input_small_image"), 0, 64, null);
        c.drawBitmap(ui.artwork.icon(60207), 10, 80, null);

        int ink = ui.artwork.color("Input_popup_text");
        int focus = ui.artwork.color("Input_popup");
        // Keep the 19 px digits and 8 px separators on the measured grid, including narrow ones.
        font.setTextAlign(Paint.Align.LEFT);
        font.setTextSize(36);
        for (int pair = 0; pair < 3; pair++) {
            int x = 54 + 46 * pair;
            int i = 2 * pair;
            font.setColor(cursor != 0 && cursor / 2 == pair ? focus : ink);
            c.drawText(digits, i, i + 1, x, 207, font);
            c.drawText(digits, i + 1, i + 2, x + 19, 207, font);
            if (pair < 2) {
                font.setColor(ink);
                c.drawText(":", x + 38, 207, font);
            }
        }
        font.setTextSize(22);
        font.setColor(ink);
        font.setTextAlign(Paint.Align.CENTER);
        c.drawText("( " + ui.artwork.language.slot(2207) + " )", 119, 255, font);
        ui.softkeys(c, ui.text("Start"), active ? ui.artwork.language.slot(7315) : null);
    }

    /** Overlay on full standby only. Zero remains visible until the expiry alert takes over. */
    public void standby(Canvas c, long remainingMillis) throws IOException {
        long seconds = Math.max(0, remainingMillis) / 1000;
        if (shownSecond != seconds) {
            countdown = OrganizerData.elapsed(remainingMillis, false);
            shownSecond = seconds;
        }
        c.drawBitmap(ui.artwork.icon(62209), 5, 267, null);
        font.setTextAlign(Paint.Align.LEFT);
        font.setTextSize(21);
        font.setColor(ui.artwork.themedColor("Standby_time_outline",0xff000000));
        font.setStyle(Paint.Style.FILL_AND_STROKE);
        font.setStrokeWidth(2);
        c.drawText(countdown, 25, 285, font);
        font.setStyle(Paint.Style.FILL);
        font.setColor(ui.artwork.color("Standby_time"));
        // Blend over the outline to reproduce the factory LCD's (222, 218, 222) digit interiors.
        font.setAlpha(232);
        c.drawText(countdown, 25, 285, font);
    }
}
