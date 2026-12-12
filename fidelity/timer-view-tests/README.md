# Timer LCD checks

Run `python -B android-launcher/fidelity/timer-view-tests/verify.py` from the
project root with NumPy and Pillow. It reads the packaged Sony resources and
`artifacts/native-offline-exhaustive/utilities-live`. It writes no files.

The script checks all 2,638 opaque pixels of icon 60207 at (10, 80) on each
of 12 editor frames and all 241 opaque pixels of 62209 at (5, 267) on five
standby frames. It also checks 25,623 unobscured pixels of Input2 at (0, 64)
on step 048 and the English index entries for Start, Turn off and HH:MM:SS.
The packaged regular font rendered with Pillow gave a minimum intersection
over union of 81.1% for the editor time and 88.4% for the standby time.
These are source geometry checks. Android glyph hinting, outlines, theme
overrides and translated strings require separate device comparison.

| Steps | Observed behavior |
| --- | --- |
| 048–053 | Starting 00:00:03 returns to standby. Restart on the expiry alert opens the editor with 00:00:03. |
| 054–057 | Starting zero shows 00:00:00 before the alert. OK dismisses it. |
| 059–067 | The input sequences 006512 and 0000605 settle at 00:51:20 and 00:00:05. Both seconds digits appear grey on 063–064 and 066–067. |
| 068–077 | Standby shows 00:01:58 and 00:03:59. Reopening retains the two- or four-minute preset. Turn off returns to standby without the timer. |

TimerView draws the editor with a 36 px regular face on baseline 207,
then the localized format hint on baseline 255. Standby overlays the icon
and time on baseline 285. The caller decides when to omit that overlay.
The view rounds the remaining time down to whole seconds, including the final zero.
The captures do not establish subsecond timing.

Cursor zero represents the dark opening and completed states. Using grey
for the current pair at other cursor positions extrapolates from the
seconds field. The captures lag some key presses and show grey even on
step 067, so the exact focus phase cannot be inferred. No blink or slide
animation is added.
