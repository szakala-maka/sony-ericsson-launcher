package dev.k770.nativeui.organizer;

import android.graphics.Canvas;
import dev.k770.nativeui.SonyUi;
import java.util.TimeZone;

public final class CalendarViewTest {
    private static final CalendarView view = new CalendarView(new SonyUi());
    private static final OrganizerData.State state = new OrganizerData.State();

    private static Canvas render(String date, boolean week, boolean sunday) throws Exception {
        Canvas c = new Canvas();
        String key = OrganizerData.day(OrganizerData.parseDay(date, TimeZone.getDefault()));
        if (sunday) view.draw(c, key, state, week, true);
        else view.draw(c, key, state, week);
        assert c.saves == 0;
        assert c.keys.equals(week ? "Select/Change" : "Select/More");
        return c;
    }

    public static void main(String[] args) throws Exception {
        Canvas dec = render("2026-12-02", false, false);
        assert dec.labels.contains("Dec 2026@120,53,regular");
        assert dec.labels.contains("49@0,50,regular");
        assert dec.rectangles.contains("69,122,102,146,ff000000");
        assert dec.rectangles.contains("1,147,238,171,ffdedede");
        assert dec.labels.contains("31@135,241,regular");
        Canvas jan = render("2027-01-01", true, false);
        assert jan.labels.contains("1 Jan 2027@120,53,regular");
        assert jan.labels.contains("53@0,50,regular");
        assert jan.rectangles.contains("152,96,180,118,ffffffff");
        assert render("2030-12-31", false, false).labels.contains("1@0,50,regular");
        assert render("2030-12-06", false, true).rectangles.contains("171,122,204,146,ff000000");
        assert render("2024-02-29", false, false).labels.contains("29@135,241,regular");

        OrganizerData.Appointment event = new OrganizerData.Appointment();
        event.day = "2027-01-01";
        event.minute = 870;
        event.duration = 120;
        state.appointments.add(event);
        OrganizerData.Task task = new OrganizerData.Task();
        state.tasks.add(task);
        task.day = "2026-12-31";
        Canvas week = render(event.day, true, false);
        assert week.rectangles.contains("154,197,179,221,ff53445a");
        assert week.rectangles.contains("128,115,148,117,ff480044");
        assert render(event.day, false, false).labels.contains("1@169,141,bold");
        task.done = true;
        assert !render(event.day, true, false).rectangles.contains("128,115,148,117,ff480044");
        assert week.rectangles.size() == render(event.day, true, false).rectangles.size() + 1;

        TimeZone.setDefault(TimeZone.getTimeZone("Europe/Bucharest"));
        for (String sunday : new String[]{"2026-03-29", "2026-10-25"}) {
            event.day = sunday;
            event.minute = 23 * 60 + 30;
            event.duration = 600;
            Canvas sun = render(sunday, true, true);
            assert sun.labels.contains("Su@54,112,regular");
            assert sun.rectangles.contains("42,286,67,288,ff53445a");
            assert sun.rectangles.contains("70,120,95,137,ff53445a");
        }
        event.day = "2026-12-31";
        assert render("2027-01-01", false, false).labels.contains("1@169,141,bold");
        event.duration = 30;
        assert render("2027-01-01", false, false).labels.contains("1@169,141,regular");
        assert !render("2027-01-04", true, false).rectangles.toString().contains("ff53445a");
        event.minute = 870;
        event.duration = 120;
        event.recurrence = OrganizerData.Appointment.WEEKLY;
        event.day = "2026-12-25";
        assert render("2027-01-01", false, false).labels.contains("1@169,141,bold");
        assert render("2027-01-01", true, false).rectangles.contains("154,197,179,221,ff53445a");
        assert render("2027-01-08", true, false).rectangles.contains("154,197,179,221,ff53445a");
        assert !render("2026-12-18", true, false).rectangles.toString().contains("ff53445a");
        event.day = "2026-12-27";
        event.minute = 23 * 60 + 30;
        event.duration = 600;
        assert render("2027-01-04", true, false).rectangles.contains("42,120,67,137,ff53445a");
        event.recurrence = OrganizerData.Appointment.YEARLY;
        event.day = "2024-02-29";
        assert !render("2027-02-28", false, false).labels.toString().contains("bold");
        assert render("2028-02-29", false, false).labels.toString().contains("bold");
        System.out.println("CalendarView host checks passed");
    }
}
