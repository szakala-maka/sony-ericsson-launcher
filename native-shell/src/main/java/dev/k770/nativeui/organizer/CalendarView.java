package dev.k770.nativeui.organizer;

import android.graphics.Canvas;
import android.graphics.Paint;
import dev.k770.nativeui.SonyUi;

import java.io.IOException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.IsoFields;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Original 240x320 Calendar grids. Organizer dates and minute offsets are local wall time. */
final class CalendarView {
    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH);
    private static final String[] DAYS = {"Mo", "Tu", "We", "Th", "Fr", "Sa", "Su"};
    private static final int BLACK = 0xff000000, WHITE = 0xffffffff;
    private static final int GRID = 0xffbdbabd, BORDER = 0xff393839;
    private static final int WEEK_X = 40, WEEK_Y = 119, HOUR = 12, START = 8 * 60;
    private final SonyUi ui;
    private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint();

    CalendarView(SonyUi ui) {
        this.ui = ui;
        ink.setFontFeatureSettings("kern=0,liga=0");
    }

    void draw(Canvas c, String date, OrganizerData.State state, boolean week) throws IOException {
        draw(c, date, state, week, false);
    }

    void draw(Canvas c, String date, OrganizerData.State state, boolean week, boolean sunday) throws IOException {
        LocalDate day = LocalDate.parse(date);
        String title = (week ? day.getDayOfMonth() + " " : "") + MONTH.format(day);
        rect(c, 5, 32, 234, 96, 0xffcdcad5);
        fill.setColor(0xffcdcad5);
        c.drawRoundRect(5, 28, 234, 40, 4, 4, fill);
        int color = ui.artwork.color("Title_text");
        label(c, title, 120, 53, 22, color, Paint.Align.CENTER, false);
        label(c, Integer.toString(day.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)), 0, 50, 18,
                color, Paint.Align.LEFT, false);
        int selected = column(day, sunday);
        for (int i = 0; i < 7; i++) {
            boolean active = week && selected == i;
            int x = week ? WEEK_X + 28 * i + 14 : 34 * i + 17;
            if (active) {
                fill.setColor(WHITE);
                c.drawRoundRect(x - 14, 96, x + 14, 118, 2, 2, fill);
            }
            label(c, DAYS[(i + (sunday ? 6 : 0)) % 7], x, week ? 112 : 113, 18,
                    active ? BLACK : WHITE, Paint.Align.CENTER, false);
        }
        if (week) week(c, day.minusDays(selected), state);
        else month(c, day, sunday, state);
        ui.softkeys(c, ui.text("Select"), ui.text(week ? "Change" : "More"));
    }

    private static int column(LocalDate date, boolean sunday) {
        return (date.getDayOfWeek().getValue() + (sunday ? 0 : 6)) % 7;
    }

    // Include the previous date for appointments crossing midnight. No elapsed-day arithmetic.
    private static Map<String, Integer> dates(LocalDate first, int count) {
        Map<String, Integer> result = new HashMap<>();
        for (int i = -1; i < count; i++) result.put(first.plusDays(i).toString(), i);
        return result;
    }

    // Compute a weekly offset once per event instead of parsing each date in the grid.
    private static int firstOffset(OrganizerData.Appointment event, LocalDate first, Map<String, Integer> days) {
        if (event.recurrence == OrganizerData.Appointment.NONE)
            return days.getOrDefault(event.day, days.size());
        if (event.recurrence != OrganizerData.Appointment.WEEKLY) return -1;
        long diff = LocalDate.parse(event.day).toEpochDay() - first.toEpochDay();
        return diff >= -1 ? (int) diff : (int) Math.floorMod(diff + 1L, 7L) - 1;
    }

    private static String[] dateKeys(Map<String, Integer> days) {
        String[] keys = new String[days.size()];
        for (Map.Entry<String, Integer> cell : days.entrySet()) keys[cell.getValue() + 1] = cell.getKey();
        return keys;
    }

    private void month(Canvas c, LocalDate day, boolean sunday, OrganizerData.State state) {
        LocalDate first = day.withDayOfMonth(1);
        int offset = column(first, sunday);
        boolean[] busy = new boolean[day.lengthOfMonth()];
        Map<String, Integer> days = dates(first, busy.length);
        String[] keys = dateKeys(days);
        for (OrganizerData.Appointment event : state.appointments) {
            int stride = event.recurrence == OrganizerData.Appointment.WEEKLY ? 7 :
                    event.recurrence == OrganizerData.Appointment.NONE ? days.size() : 1;
            for (int index = firstOffset(event, first, days); index < days.size() - 1; index += stride) {
                if (stride == 1 && !event.occurs(keys[index + 1])) continue;
                if (index >= 0) busy[index] = true;
                if (event.minute + event.duration > 1440 && index + 1 < busy.length) busy[index + 1] = true;
            }
        }
        for (OrganizerData.Task task : state.tasks) {
            Integer index = days.get(task.day);
            if (index != null && index >= 0 && !task.done) busy[index] = true;
        }
        // Alternating rows remain fixed when the selection moves.
        for (int row = 0; row < 6; row++) {
            int y = 121 + row * 25;
            rect(c, 1, y + 1, 238, y + 25, row % 2 == 0 ? 0xbfffffff : 0xffdedede);
        }
        for (int x = 0; x <= 238; x += 34)
            rect(c, x, 121, x + 1, 272, x == 0 || x == 238 ? BORDER : GRID);
        for (int y = 121; y <= 271; y += 25)
            rect(c, 0, y, 239, y + 1, y == 121 || y == 271 ? BORDER : GRID);
        for (int i = 0; i < busy.length; i++) {
            int cell = offset + i, x = 34 * (cell % 7), y = 121 + 25 * (cell / 7);
            boolean active = i + 1 == day.getDayOfMonth();
            if (active) rect(c, x + 1, y + 1, x + 34, y + 25, BLACK);
            label(c, Integer.toString(i + 1), x + 33, y + 20, 22,
                    active ? 0xffacaeac : BLACK, Paint.Align.RIGHT, busy[i]);
        }
    }

    private void week(Canvas c, LocalDate first, OrganizerData.State state) {
        Map<String, Integer> days = dates(first, 7);
        int save = c.save();
        c.clipRect(0, WEEK_Y, 240, 290);
        rect(c, 3, WEEK_Y, 36, 290, WHITE);
        rect(c, WEEK_X, WEEK_Y, 237, 290, 0xbfffffff);
        for (int hour = 8; hour <= 22; hour++) {
            int y = WEEK_Y + (hour - 8) * HOUR;
            rect(c, WEEK_X, y, 237, y + 1, hour == 8 ? BORDER : 0xff8b898b);
            if (hour % 2 == 0) {
                label(c, hour == 8 ? "08" : Integer.toString(hour), 11, y + 11, 14, BLACK, Paint.Align.CENTER, true);
                label(c, "00", 26, y + 9, 12, BLACK, Paint.Align.CENTER, true);
            } else rect(c, 18, y + 4, 21, y + 7, BLACK);
        }
        for (int x = WEEK_X; x <= 236; x += 28)
            rect(c, x, WEEK_Y, x + 1, 290, x == WEEK_X || x == 236 ? BORDER : GRID);
        String[] keys = dateKeys(days);
        for (OrganizerData.Appointment event : state.appointments) {
            int stride = event.recurrence == OrganizerData.Appointment.WEEKLY ? 7 :
                    event.recurrence == OrganizerData.Appointment.NONE ? days.size() : 1;
            for (int index = firstOffset(event, first, days); index < days.size() - 1; index += stride) {
                if (stride == 1 && !event.occurs(keys[index + 1])) continue;
                int end = event.minute + event.duration;
                if (index >= 0) interval(c, index, event.minute, Math.min(end, 1440));
                if (end > 1440 && index < 6) interval(c, index + 1, 0, end - 1440);
            }
        }
        c.restoreToCount(save);
        for (OrganizerData.Task task : state.tasks) {
            Integer index = days.get(task.day);
            if (index == null || index < 0 || task.done) continue;
            int x = WEEK_X + 28 * index;
            rect(c, x + 4, 115, x + 24, 117, 0xff480044);
        }
    }

    private void interval(Canvas c, int index, int start, int end) {
        int x = WEEK_X + index * 28;
        // Retain a thin edge marker for appointments outside the visible hours.
        int top = Math.max(120, Math.min(286, WEEK_Y + (start - START) * HOUR / 60));
        int bottom = Math.max(top + 2, Math.min(288, WEEK_Y + (end - START) * HOUR / 60));
        rect(c, x + 2, top, x + 27, bottom, 0xff53445a);
    }

    private void rect(Canvas c, int left, int top, int right, int bottom, int color) {
        fill.setColor(color);
        c.drawRect(left, top, right, bottom, fill);
    }

    private void label(Canvas c, String text, int x, int y, int size, int color, Paint.Align align, boolean bold) {
        ink.setTypeface(bold ? ui.artwork.bold : ui.artwork.regular);
        ink.setTextAlign(align);
        ink.setTextSize(size);
        ink.setColor(color);
        c.drawText(text, x, y, ink);
    }
}
