package dev.k770.nativeui.media;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Original 240x320 music browser. The caller owns the status strip and navigation. */
public final class MusicLibraryView {
    // files-recovery-a 069, 077, 079, 105: globe, play, artist, notes, playlists.
    static final int[] ROOT_ICONS = {58934, 60644, 60640, 60653, 60649};
    // A sublist has one header icon and plain rows. A named playlist has neither.
    static final int ARTIST = 60668, ALBUM = 60667, TRACK = 60671, PLAYLIST = 60670;
    private static final int HEADER = 60669, BODY = 60635, HIGHLIGHT = 60636, NEW_PLAYLIST = 60655;
    private static final int INK = 0xff292929, TITLE_INK = 0xff181818;
    private static final int ROWS = 7, PITCH = 31, INFO_ROWS = 9;
    private final SonyUi ui;
    private final Paint pixels = new Paint();

    public MusicLibraryView(SonyUi ui) {
        this.ui = ui;
        pixels.setFilterBitmap(false);
    }

    void draw(Canvas c, String title, List<String> rows, int[] icons, int selected,
              String left, String right) throws IOException {
        // A short Information sheet ends on a translucent fill. Bitmap paint must be opaque.
        pixels.setColor(Color.WHITE);
        int header = icons != null && icons.length == 1 ? icons[0] : 0;
        if (header != ARTIST && header != ALBUM && header != TRACK && header != PLAYLIST) header = 0;
        c.drawBitmap(ui.artwork.icon(HEADER), 0, 28, pixels);
        c.drawBitmap(ui.artwork.icon(BODY), 0, 64, pixels);
        int clip = c.save();
        if (header > 0) {
            c.drawBitmap(ui.artwork.icon(header), 4, 34, pixels);
            c.clipRect(31, 28, 236, 64);
            ui.text(c, title, 31, 52, 22, TITLE_INK);
        } else {
            c.clipRect(4, 28, 236, 64);
            ui.centered(c, title, 52, 22, TITLE_INK);
        }
        c.restoreToCount(clip);

        int count = rows.size();
        int first = Math.max(0, Math.min(selected, count - 1) - ROWS + 1);
        for (int i = first; i < count && i - first < ROWS; i++) {
            int y = 64 + (i - first) * PITCH;
            if (i == selected) {
                // The bank record includes an extra bottom edge absent from the LCD.
                clip = c.save();
                c.clipRect(0, y, 231, y + 32);
                c.drawBitmap(ui.artwork.icon(HIGHLIGHT), 0, y, pixels);
                c.restoreToCount(clip);
            }
            int icon = header == 0 && icons != null && i < icons.length ? icons[i] : 0;
            int x = 4;
            if (icon > 0) {
                boolean globe = icon == ROOT_ICONS[0];
                c.drawBitmap(ui.artwork.icon(icon), globe ? 4 : 5, y + (globe ? 4 : 1), pixels);
                x = globe ? 31 : 41;
            }
            boolean add = i == 0 && header == PLAYLIST;
            if (add) c.drawBitmap(ui.artwork.icon(NEW_PLAYLIST), 194, y + 1, pixels);
            clip = c.save();
            c.clipRect(x, y, add ? 201 : 231, y + 31);
            int pan = i == selected ? ui.rowPan(i, rows.get(i), 25, (add ? 201 : 231) - x) : 0;
            ui.text(c, rows.get(i), x - pan, y + 24, 25, i == selected ? Color.WHITE : INK);
            c.restoreToCount(clip);
        }
        if (count < ROWS) {
            int y = 80 + count * PITCH;
            rect(c, 57, y, 175, y + 1, INK);
        } else if (count > ROWS) {
            int height = Math.max(9, 224 * ROWS / count);
            int top = 65 + (int) ((long) first * (224 - height) / (count - ROWS));
            rect(c, 232, top, 239, top + height, ui.artwork.color("Scrollbar_slider"));
        }
        ui.softkeys(c, left, right);
    }

    private void rect(Canvas c, int x, int y, int right, int bottom, int color) {
        pixels.setColor(color);
        c.drawRect(x, y, right, bottom, pixels);
    }

    private String details(MediaItem item) throws IOException {
        StringBuilder text = new StringBuilder(ui.text("Name:")).append(' ').append(item.title);
        // MediaStore DATE_ADDED is not a creation timestamp. Bundled tracks have no date.
        if (item.addedMillis >= 0) {
            String date = new SimpleDateFormat("dd-MMM-yyyy HH:mm", Locale.getDefault())
                    .format(new Date(item.addedMillis));
            text.append('\n').append(ui.text("Date:")).append(' ').append(date);
        }
        if (item.sizeBytes >= 0) {
            text.append('\n').append(ui.text("File size:")).append(' ')
                    .append(item.sizeBytes / 1024).append(' ').append(ui.text("KB"));
        }
        long seconds = item.duration / 1000;
        text.append('\n').append(ui.text("Length:")).append(' ')
                .append(String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60));
        if (!item.format.isEmpty()) text.append('\n').append(ui.text("File type:")).append(' ').append(item.format);
        if (!item.location.isEmpty()) {
            text.append('\n').append(ui.text("Location:")).append(' ')
                    .append("Phone memory".equals(item.location) ? ui.text("Phone memory") : item.location);
        }
        text.append('\n').append(ui.text("Artist:")).append(' ')
                .append("Unknown artist".equals(item.artist) ? ui.text("Unknown artist") : item.artist);
        text.append('\n').append(ui.text("Album")).append(": ")
                .append("Unknown album".equals(item.album) ? ui.text("Unknown album") : item.album);
        return text.toString();
    }

    int info(Canvas c, MediaItem item, int scroll) throws IOException {
        return sheet(c,ui.artwork.language.slot(4154),details(item),scroll);
    }

    public int sheet(Canvas c,String heading,String body,int scroll)throws IOException{
        // Step 076 returns to the navigation theme with a translucent sheet and 1px shadow.
        ui.artwork.overlay(c, "Title_small_image", 0, 28);
        int clip = c.save();
        c.clipRect(4, 28, 236, 64);
        ui.centered(c, heading, 52, 22, ui.artwork.color("Title_text"));
        c.restoreToCount(clip);
        rect(c, 231, 70, 232, 285, 0x66000000);
        rect(c, 7, 284, 231, 285, 0x66000000);
        rect(c, 6, 69, 231, 70, 0xb3000000);
        rect(c, 6, 283, 231, 284, 0xb3000000);
        rect(c, 6, 70, 7, 283, 0xb3000000);
        rect(c, 230, 70, 231, 283, 0xb3000000);
        rect(c, 7, 70, 230, 283, 0xb3ffffff);

        List<String> lines = ui.wrap(body, 22, 212);
        int last = Math.max(0, lines.size() - INFO_ROWS);
        int first = Math.max(0, Math.min(scroll, last));
        clip = c.save();
        c.clipRect(9, 70, 221, 283);
        for (int i = first; i < lines.size() && i - first < INFO_ROWS; i++) {
            ui.text(c, lines.get(i), 9, 90 + (i - first) * 24, 22, Color.BLACK);
        }
        c.restoreToCount(clip);
        if (last > 0) {
            int height = Math.max(9, 211 * 213 / (lines.size() * 24 + 8));
            int y = 71 + first * (211 - height) / last;
            rect(c, 221, 70, 230, 283, (ui.artwork.color("Scrollbar_background") & 0x00ffffff) | 0x80000000);
            rect(c, 222, y, 229, y + height, 0xff949594);
            rect(c, 222, y, 228, y + height - 1, 0xffeeeeee);
            rect(c, 223, y + 1, 228, y + height - 1, ui.artwork.color("Scrollbar_slider"));
        }
        ui.softkeys(c, ui.artwork.language.slot(2243), "");
        return first;
    }
}
