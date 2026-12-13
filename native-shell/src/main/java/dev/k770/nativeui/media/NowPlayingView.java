package dev.k770.nativeui.media;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;

/** Original 240 x 320 player body. The caller owns the backdrop and status row. */
public final class NowPlayingView {
    private static final int PANEL = 60695, PROGRESS = 60471;
    private static final int LOOP = 60473, SHUFFLE = 60475, LOOP_ONE = 60476;
    private static final int PAUSE = 60477, PLAY = 60478, STOP = 60485;
    private static final int BASS = 60688, NORMAL = 60691;
    private static final int INK = 0xff181818;

    private final SonyUi ui;
    private final MusicLabels labels;
    private final Paint paint = new Paint();
    private final Rect art = new Rect();

    public NowPlayingView(SonyUi ui) {
        this.ui = ui;
        labels = new MusicLabels(ui);
        paint.setTypeface(ui.artwork.bold);
        paint.setAntiAlias(true);
        paint.setFontFeatureSettings("kern=0,liga=0");
    }

    public void draw(Canvas c, String title, String artist, String album, Bitmap cover,
              int index, int count, long elapsed, long duration, boolean playing, boolean preparing,
              boolean shuffle, int repeat, boolean equalized, String status) throws IOException {
        draw(c, title, artist, album, cover, index, count, elapsed, duration, playing, preparing,
                shuffle, repeat, equalized ? BASS : NORMAL, status);
    }

    public void draw(Canvas c, String title, String artist, String album, Bitmap cover,
              int index, int count, long elapsed, long duration, boolean playing, boolean preparing,
              boolean shuffle, int repeat, int eqIcon, String status) throws IOException {
        boolean track = count > 0;
        boolean active = track && playing && !preparing;
        long position = track ? Math.max(0, elapsed) : 0;
        if (duration > 0) position = Math.min(position, duration);

        int save = c.save();
        try {
            c.clipRect(0, 28, 240, 290);
            // The previous/next arrows are already part of the panel.
            icon(c, PANEL, 0, 28);
            icon(c, eqIcon, 5, 32);
            if (repeat == 1 || repeat == 2) icon(c, repeat == 1 ? LOOP : LOOP_ONE, 205, 32);
            if (shuffle) icon(c, SHUFFLE, 205, 56);
            if (track && cover != null) {
                int w = cover.getWidth(), h = cover.getHeight();
                float scale = 96f / Math.max(w, h);
                int width = Math.max(1, Math.round(w * scale));
                int height = Math.max(1, Math.round(h * scale));
                int x = (240 - width) / 2, y = 81 - height / 2;
                art.set(x, y, x + width, y + height);
                c.drawBitmap(cover, null, art, null);
            }

            line(c, track ? title : labels.t("No tracks found"), 158, 24);
            if (track && known(artist, "Unknown artist")) line(c, artist, 183, 20);
            if (track && known(album, "Unknown album")) line(c, album, 205, 18);
            if (status != null && !status.isEmpty()) line(c, status, 227, 17);
            else if (preparing) line(c, labels.t("Loading"), 227, 17);

            paint.setTextSize(20);
            paint.setColor(INK);
            paint.setTextAlign(Paint.Align.LEFT);
            if (track) {
                int number = Math.max(0, Math.min(index, count - 1)) + 1;
                counter(c, number + "/" + count, 5, 0, 92);
            }
            paint.setTextAlign(Paint.Align.RIGHT);
            long seconds = position / 1000;
            counter(c, twoDigits(seconds / 60) + ":" + twoDigits(seconds % 60), 235, 148, 240);
            progress(c, position, duration);
            icon(c, active ? PLAY : position > 0 ? PAUSE : STOP, 8, 268);
        } finally {
            c.restoreToCount(save);
        }
        ui.softkeys(c, labels.t(active ? "Pause" : "Play"), labels.t("More"));
    }

    private static String twoDigits(long n) {
        return n < 10 ? "0" + n : Long.toString(n);
    }

    private static boolean known(String value, String placeholder) {
        return value != null && !value.isEmpty() && !placeholder.equalsIgnoreCase(value)
                && !"<unknown>".equalsIgnoreCase(value);
    }

    private void icon(Canvas c, int id, int x, int y) throws IOException {
        c.drawBitmap(ui.artwork.icon(id), x, y, null);
    }

    private void line(Canvas c, String value, int baseline, int size) {
        if (value == null || value.isEmpty()) return;
        paint.setColor(INK);
        paint.setTextSize(size);
        float width = paint.measureText(value);
        int save = c.save();
        c.clipRect(4, baseline - size, 236, baseline + 6);
        paint.setTextAlign(Paint.Align.LEFT);
        c.drawText(value, Math.max(4, Math.round(120 - width / 2)), baseline, paint);
        c.restoreToCount(save);
    }

    private void counter(Canvas c, String value, int x, int left, int right) {
        int save = c.save();
        c.clipRect(left, 235, right, 259);
        paint.setTextScaleX(Math.min(1f, 85f / paint.measureText(value)));
        c.drawText(value, x, 259, paint);
        paint.setTextScaleX(1);
        c.restoreToCount(save);
    }

    private void progress(Canvas c, long position, long duration) throws IOException {
        // The bank strip has a transparent trough with rounded, shaded edges.
        paint.setColor(0xff000000);
        c.drawRect(44, 268, 229, 269, paint);
        paint.setColor(0xffffffff);
        c.drawRect(44, 269, 229, 279, paint);
        if (duration > 0 && position > 0) {
            paint.setColor(0xff79d52a);
            c.drawRect(44, 269, 44 + (int) (185.0 * position / duration), 279, paint);
        }
        icon(c, PROGRESS, 0, 259);
    }
}
