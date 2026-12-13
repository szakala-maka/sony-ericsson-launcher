package dev.k770.nativeui.media;

import android.graphics.Canvas;
import android.graphics.Paint;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import java.util.List;

/** TrackID on the shared 240 x 320 LCD. The shell supplies the backdrop and status row. */
final class TrackIdView {
    private static final int TID_LIST = 62207, MUSIC_SEARCH = 62208;
    private static final int SAMPLE_MS = 6000, ROWS = 8;
    private final SonyUi ui;
    private final Paint paint = new Paint();

    TrackIdView(SonyUi ui) {
        this.ui = ui;
    }

    private String t(String english) {
        return TrackIdLabels.text(ui, english);
    }

    private int header(Canvas c, boolean compact) throws IOException {
        c.clipRect(0, 28, 240, 290);
        ui.title(c, t("TrackID™"));
        if (compact) c.drawBitmap(ui.artwork.icon(TID_LIST), 107, 68, null);
        else c.drawBitmap(ui.artwork.icon(MUSIC_SEARCH), 22, 64, null);
        return ui.artwork.color("Text");
    }

    void home(Canvas c) throws IOException {
        int save = c.save();
        try {
            String intro = t("Hear a song you want to know more about?") + "\n"
                    + t("Press Start to identify music");
            int size = 20;
            List<String> lines = ui.wrap(intro, size, 228);
            // Keep both instructions and the local shortcuts visible in longer translations.
            while (size > 16 && lines.size() * (size + 2) > 90) {
                lines = ui.wrap(intro, --size, 228);
            }
            boolean compact = lines.size() * (size + 2) > 90;
            if (compact) {
                size = 19;
                lines = ui.wrap(intro, size, 228);
            }
            int ink = header(c, compact);
            centered(c, lines, compact ? 174 : 203, size, ink);
            ui.centered(c, t("Local matches only"), 264, 16, ink);
            ui.centered(c, t("Down: Local options"), 284, 18, ink);
        } finally {
            c.restoreToCount(save);
        }
        ui.softkeys(c, t("Start"), t("Info"));
    }

    void sampling(Canvas c, int elapsedMs, int peak) throws IOException {
        int elapsed = Math.max(0, Math.min(elapsedMs, SAMPLE_MS));
        int save = c.save();
        try {
            List<String> lines = ui.wrap(t("Sampling music. Please wait."), 19, 228);
            boolean compact = lines.size() > 3;
            int ink = header(c, compact);
            centered(c, lines, compact ? 162 : 191, 19, ink);
            // Use the recorder's square-root scale to keep quiet passages visible.
            int lit = (int) Math.round(20 * Math.sqrt(Math.max(0, Math.min(peak, 32768)) / 32768d));
            int active = ui.artwork.color("Progress_bar_slider");
            int idle = ui.artwork.color("Progress_bar_fill");
            for (int i = 0; i < 20; i++) {
                int x = 31 + 9 * i;
                paint.setColor(i < lit ? active : idle);
                c.drawRect(x, 241 - i / 2, x + 7, 246, paint);
            }
            ui.centered(c, "0:0" + elapsed / 1000 + " / 0:06", 267, 20, ink);
            ui.transferBar(c, elapsed, SAMPLE_MS);
        } finally {
            c.restoreToCount(save);
        }
        ui.softkeys(c, "", t("Cancel"));
    }

    void working(Canvas c, String message, int completed, int total, String detail) throws IOException {
        int save = c.save();
        try {
            String body = t(empty(message) ? "Please wait" : message);
            if (!empty(detail)) body += "\n" + detail;
            List<String> lines = ui.wrap(body, 19, 228);
            boolean compact = lines.size() > 4;
            int ink = header(c, compact);
            if (lines.size() > 7) {
                // Leave room for the count even with a very long media filename.
                lines = lines.subList(0, 7);
                lines.set(6, ui.wrap(lines.get(6), 19, 200).get(0) + "...");
            }
            centered(c, lines, compact ? 172 : 201, 19, ink);
            if (total > 0) {
                int done = Math.max(0, Math.min(completed, total));
                ui.centered(c, done + " / " + total, 267, 18, ink);
                ui.transferBar(c, done, total);
            }
        } finally {
            c.restoreToCount(save);
        }
        ui.softkeys(c, "", t("Cancel"));
    }

    private void centered(Canvas c, List<String> lines, int middle, int size, int ink) {
        int pitch = size + 2;
        int y = middle - lines.size() * pitch / 2 + size - 1;
        for (String line : lines) {
            ui.centered(c, line, y, size, ink);
            y += pitch;
        }
    }

    private static boolean empty(String value) {
        return value == null || value.trim().isEmpty();
    }

    private List<String> metadata(String title, String artist, String album, String caption) {
        String body = t("Title") + ": " + (empty(title) ? "-" : title)
                + "\n" + t("Artist") + ": " + (empty(artist) ? t("Unknown artist") : artist)
                + "\n" + t("Album") + ": " + (empty(album) ? t("Unknown album") : album);
        if (!empty(caption)) body += "\n" + caption;
        return ui.wrap(body, 20, 220);
    }

    /** Inclusive last first-line index. Recompute after changing the match or phone language. */
    int maxScroll(String title, String artist, String album, String caption) {
        return Math.max(0, metadata(title, artist, album, caption).size() - ROWS);
    }

    void result(Canvas c, String title, String artist, String album, String caption, int scroll)
            throws IOException {
        int save = c.save();
        try {
            int ink = header(c, true);
            List<String> lines = metadata(title, artist, album, caption);
            int last = Math.max(0, lines.size() - ROWS);
            int first = Math.max(0, Math.min(scroll, last));
            for (int row = 0; row < ROWS && first + row < lines.size(); row++) {
                ui.text(c, lines.get(first + row), 6, 116 + 23 * row, 20, ink);
            }
            if (last > 0) {
                int height = Math.max(9, 184 * ROWS / lines.size());
                int y = 98 + (184 - height) * first / last;
                paint.setColor(ui.artwork.color("Scrollbar_slider"));
                c.drawRect(232, y, 239, y + height, paint);
            }
        } finally {
            c.restoreToCount(save);
        }
        ui.softkeys(c, t("Play"), t("Back"));
    }
}
