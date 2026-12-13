package dev.k770.nativeui.mms;

import android.graphics.Canvas;
import android.graphics.Paint;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import java.util.List;

/** Recorder body on the 240 x 320 LCD. VoicePanel owns the clock and both actions. */
final class VoiceView {
    private static final int REELS = 62168, SPEECH = 62174, WARNING = 60915;
    private static final int LABEL_WIDTH = 222;
    private final SonyUi ui;
    private final Paint paint = new Paint();

    VoiceView(SonyUi ui) {
        this.ui = ui;
        paint.setTypeface(ui.artwork.regular);
        paint.setAntiAlias(true);
        paint.setFontFeatureSettings("kern=0,liga=0");
    }

    void draw(Canvas c, String title, String status, boolean recording, boolean playing,
              long positionMs, long durationMs, int amplitude, String left, String right) throws IOException {
        long duration = Math.max(0, durationMs);
        long position = recording || playing ? Math.max(0, positionMs) : duration;
        if (duration > 0) position = Math.min(position, duration);
        long remaining = duration - position;
        boolean countdown = recording && duration > 0 && remaining <= 10000;
        // MAIN 0x45cdc824 lists six consecutive reel frames with delay 150.
        int icon = recording || playing ? REELS + (int) (position / 150 % 6)
                : duration > 0 ? SPEECH : REELS;
        int save = c.save();
        try {
            c.clipRect(0, 28, 240, 290);
            ui.title(c, title);
            c.drawBitmap(ui.artwork.icon(countdown ? WARNING : icon), 22, 72, null);
            int ink = ui.artwork.color("Text");
            if (countdown) {
                // The original replaces the running time with a seconds warning.
                String warning = ui.artwork.language.slot(6983) + " " + (remaining + 999) / 1000;
                caption(c, warning, 214, ink);
            } else {
                caption(c, status, 193, ink);
                String time = clock(position);
                if (playing && duration > 0) time += " / " + clock(duration);
                paint.setTextSize(30);
                int size = Math.min(30, (int) (30 * LABEL_WIDTH / paint.measureText(time)));
                ui.centered(c, time, 243, size, ink);
            }
            if (recording) level(c, amplitude);
            else if (playing) ui.transferBar(c, position, duration);
        } finally {
            c.restoreToCount(save);
        }
        ui.softkeys(c, left, right);
    }

    private static String clock(long millis) {
        long seconds = millis / 1000;
        return seconds / 60 + (seconds % 60 < 10 ? ":0" : ":") + seconds % 60;
    }

    private void caption(Canvas c, String label, int baseline, int ink) {
        if (label == null || label.isEmpty()) return;
        int size = 23;
        List<String> lines = ui.wrap(label, size, LABEL_WIDTH);
        if (lines.size() > 2) {
            size = 19;
            lines = ui.wrap(label, size, LABEL_WIDTH);
        }
        if (lines.size() == 1) {
            ui.centered(c, label, baseline, size, ink);
            return;
        }
        ui.centered(c, lines.get(0), baseline - 12, size, ink);
        String second = lines.get(1);
        if (lines.size() > 2) {
            paint.setTextSize(size);
            while (!second.isEmpty() && paint.measureText(second + "...") > LABEL_WIDTH) {
                second = second.substring(0, second.offsetByCodePoints(second.length(), -1));
            }
            second += "...";
        }
        ui.centered(c, second, baseline + 14, size, ink);
    }

    private void level(Canvas c, int amplitude) throws IOException {
        // Compress peaks so ordinary speech registers well below full scale.
        int lit = (int) Math.round(20 * Math.sqrt(Math.max(0, Math.min(32767, amplitude)) / 32767d));
        int active = ui.artwork.color("Progress_bar_slider");
        int idle = ui.artwork.color("Progress_bar_fill");
        for (int i = 0; i < 20; i++) {
            int x = 31 + 9 * i;
            paint.setColor(i < lit ? active : idle);
            c.drawRect(x, 266 - i / 2, x + 7, 271, paint);
        }
    }
}
