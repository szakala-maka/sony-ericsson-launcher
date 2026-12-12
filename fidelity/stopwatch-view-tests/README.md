# Stopwatch LCD verification

Run `python -B android-launcher/fidelity/stopwatch-view-tests/run.py` from the
repository root with a JDK supporting `--release 8`. Temporary classes stay
inside this directory and are removed after the run. The test reads the local
`artifacts/native-offline-exhaustive/utilities-live` PNGs and packaged Sony
bank and English language resources. It uses no emulator or Gradle.

## Evidence

| Steps | Observed behavior |
| --- | --- |
| 078–079 | Start on the left starts counting. Only lap number 1 appears until the first split. |
| 080–083 | New lap on the right advances the tab. Stop on the left freezes the time and changes the labels to Restart and Reset. |
| 084–086 | Left visits older splits. The upper reading is cumulative and the lower reading is that lap's duration. |
| 087–089 | Restart from lap 1 resumes the live fourth lap. The next stop and restart retain the previous splits. |
| 090–093 | Back while running opens language slot 2168. Yes keeps counting with icon 62232 at (60, 2) in Organizer. Reopening shows the live lap. |
| 094–097 | No exits and clears the watch on re-entry. |
| 098–102 | After two splits, Stop then Reset returns to the initial display. |

The face and shadow remain fixed in all 19 unobscured watch frames. The test
compiles the production view, state and original decoders with recording UI
stubs. It checks all 2,969 opaque face pixels per frame at (4, 75), the black
dashes around the selected lap, the title and softkey strings, tab positions,
and both displayed readings. It also checks the 275 opaque status icon pixels
in each of 091 and 092 independently of the view. The controller owns the
status indicator, key handling, elapsed time, persistence and exit prompt.

The translucent panel is drawn over the selected theme. Its fill and edges
were estimated using the clear wallpaper strip at x215–229 in 091 and the
panel in 078. The host blend check tolerates one RGB565 step per channel.
Android text rasterization, translucent icon pixels, theme variants and live
timing need device checks. Input milliseconds within each captured tenth
are examples. Durations are subtracted before truncation to tenths.

## Uncaptured cases

The renderer keeps elapsed minutes past 59 and fits longer readings in the
panel. Nine 22-pixel tabs fit across the box. Later selections shift that
window and labels shrink beyond two digits. Captures only reach 16.7 seconds
and four tabs. Stopped at exactly zero without splits is indistinguishable
from reset with the supplied state. The trace establishes no behavior for
Select, Right, wrapping, or Back while stopped.
