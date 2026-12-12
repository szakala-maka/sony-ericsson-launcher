# Calendar renderer checks

Run `python -B android-launcher/fidelity/calendar-view-tests/run.py` from the repository root with a JDK supporting `javac --release 8`. It compiles the production CalendarView and OrganizerData against a recording Canvas and minimal UI doubles. Classes live in a temporary directory under this folder. The checks cover geometry, softkey dispatch, ISO week rollover, leap day, Sunday start, completion filtering, appointment duration, midnight and local dates on the spring and autumn transitions in Europe/Bucharest. These checks do not measure Android text rasterization or exercise the controller.

## Original frame references

Paths are relative to `artifacts/native-offline-exhaustive/`. See also `docs/k770-offline-deep-pim.md`.

| Frames | Observed behavior |
| --- | --- |
| `pim-deep-01/step-217.png`, steps 225–226 | Six rows at 25 px, seven columns at 34 px, alternating translucent and gray strips, selected day black. Week 53 remains across the year boundary. Month keys are Select and More. |
| `pim-deep-01/step-219.png`, steps 222–224 | Week starts at x=40, y=119 with seven 28 px columns and 12 px per hour from 08:00. The selected weekday has a white background. Week keys are Select and Change. |
| `pim-deep-01/step-255.png` and step 287 | Occupied dates use bold numerals. After removal the same dates return to regular weight. |
| `pim-recovery-01/step-323.png` and step 330 | Sunday and Monday start positions for December 2030. |
| `pim-repeat-02/step-257.png` | December 31, 2030 has week number 1. |

The caller supplies the wallpaper and status bar. The renderer uses English date headings as in the captures. The four inspected week frames show an empty grid. Appointment bars, two-pixel markers for off-screen times, and underlines for unfinished dated tasks are implementation choices. Overlapping intervals share the same column. A continuation into the next date is computed from local start and duration, without modifying the stored record.
