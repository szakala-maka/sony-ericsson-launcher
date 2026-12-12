package dev.k770.nativeui.organizer;

import android.graphics.Canvas;
import android.graphics.Paint;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;

/** Stopwatch LCD. Splits are cumulative milliseconds, followed by one live lap. */
public final class StopwatchView {
    private static final int BLACK = 0xff000000;
    private static final int TAB_WIDTH = 22, VISIBLE_TABS = 9;
    private final SonyUi ui;
    private final Paint ink = new Paint();

    public StopwatchView(SonyUi ui) {
        this.ui = ui;
    }

    public void draw(Canvas c, String title, OrganizerData.State state, long nowMillis,
                     int selected) throws IOException {
        int count = state.laps.size();
        int lap = Math.max(0, Math.min(selected, count));
        long split = lap == count ? nowMillis : state.laps.get(lap);

        ui.background(c);
        ui.title(c, title);
        panel(c);
        // utilities-live 078–102: the hand and shadow stay fixed, even while counting.
        c.drawBitmap(ui.artwork.icon(60205), 4, 75, null);
        reading(c, split, true);

        int first = Math.max(0, lap - VISIBLE_TABS + 1);
        for (int i = first; i <= count && i < first + VISIBLE_TABS; i++) {
            String label = Integer.toString(i + 1);
            int size = label.length() <= 2 ? 14 : 36 / label.length();
            int x = 28 + (i - first) * TAB_WIDTH - size * label.length() / 4;
            ui.text(c, label, x, 230, size, BLACK);
        }
        if (count > 0) {
            outline(c, 17 + (lap - first) * TAB_WIDTH);
            long previous = lap == 0 ? 0 : state.laps.get(lap - 1);
            reading(c, Math.max(0, split - previous), false);
        }

        boolean idle = !state.watchRunning && count == 0 && nowMillis == 0;
        int left = state.watchRunning ? 2279 : idle ? 2278 : 2258; // Stop, Start, Restart
        int right = state.watchRunning ? 2236 : 2256; // New lap, Reset
        ui.softkeys(c, ui.artwork.language.slot(left), idle ? null : ui.artwork.language.slot(right));
    }

    private void panel(Canvas c) {
        // Fitted against exposed wallpaper and the RGB565 panel in steps 091 and 078.
        ink.setColor(0xc9f6faf6);
        c.drawRect(11, 131, 228, 273, ink);
        // One-pixel top/left edge and a heavier lower/right edge with offset corners.
        ink.setColor(0xb2000000);
        c.drawRect(10, 130, 229, 131, ink);
        c.drawRect(10, 131, 11, 274, ink);
        c.drawRect(228, 131, 230, 273, ink);
        c.drawRect(11, 273, 230, 275, ink);
    }

    private void reading(Canvas c, long millis, boolean total) {
        long tenths = Math.max(0, millis) / 100;
        long minutes = tenths / 600;
        int seconds = (int) (tenths / 10 % 60);
        String time = (minutes < 10 ? "0" : "") + minutes + (seconds < 10 ? ":0" : ":")
                + seconds + "." + tenths % 10;
        // The Sony regular face advances digits by 16 and punctuation by 7 at 30 px.
        int width = (time.length() - 2) * 16 + 14;
        int size = Math.min(30, 30 * 178 / width);
        ui.text(c, time, total ? 198 - width * size / 30 : 20, total ? 182 : 261, size, BLACK);
    }

    // Draw the two-on, two-off LCD strokes on integer pixels. The first tab shares
    // its left edge with the box, so the dash phase continues down to the bottom.
    private void outline(Canvas c, int left) {
        ink.setColor(BLACK);
        int right = left + TAB_WIDTH - 1;
        horizontal(c, left + 3, right, 215);
        vertical(c, left, 218, left == 17 ? 266 : 237);
        vertical(c, right, 218, 237);
        horizontal(c, 20, left + 1, 237);
        for (int x = 217; x + 1 >= right; x -= 4)
            c.drawRect(Math.max(x, right), 237, x + 2, 238, ink);
        if (left != 17) vertical(c, 17, 240, 266);
        vertical(c, 221, 240, 266);
        horizontal(c, 17, 221, 266);
    }

    private void horizontal(Canvas c, int start, int end, int y) {
        for (int x = start; x < end; x += 4)
            c.drawRect(x, y, Math.min(x + 2, end), y + 1, ink);
    }

    private void vertical(Canvas c, int x, int start, int end) {
        for (int y = start; y < end; y += 4)
            c.drawRect(x, y, x + 1, Math.min(y + 2, end), ink);
    }
}
