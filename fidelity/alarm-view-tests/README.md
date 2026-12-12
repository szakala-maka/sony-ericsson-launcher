# Alarm LCD evidence

From the repository root, run `python -B android-launcher/fidelity/alarm-view-tests/verify.py`
with NumPy and Pillow. It reads the original frames in
`artifacts/native-offline-exhaustive/alarms-deep-retry` and the launcher's
Sony bank and English index. It writes no files.

The test compares visible opaque icon pixels in the original RGB565 captures.
It excludes the overlapped part of the inactive tab and the clipped bottom of
the sound icons. It also checks 19 English slot hashes, the Contour thumbnail
bounds, the last-page divider and thumb positions. This verifies the source
evidence. For Android measurements see the frame table below.

| Frames | Observation |
| --- | --- |
| 003, 031, 167 | Title and row bells use the selected and per-slot enabled state. The recurring indicator is at x202. |
| 006, 013, 025, 029, 063 | The three editor rows begin at y96, 160 and 224. The selected tab covers its neighbour. |
| 041, 045, 052, 118 | The inline help symbol sits on the first text line. Large two-line confirmations put art at y80. A one-line off confirmation puts it at y95. |
| 150, 158, 162 | Moving up from slot five keeps slot three at the top. Returning from the editor on slot four instead puts slot two at the top. |
| 032, 054, 159, 169 | Entry frames show progressive row visibility, upward offsets and delayed neighbouring tab art. The shared motion model estimates timing. |

The default Android alarm signal is displayed as the localized Default entry.
A newly configured stock alarm can instead supply `Wonderful alarm.m4a` to
match frame 006. Additional migrated slots use the localized Alarm label and
a numeric suffix beyond the original five.

## Android emulator comparison

Run `python -B android-launcher/fidelity/alarm-view-tests/compare.py` with
Pillow after exporting the OrganizerDeviceChecks alarm frames under
`artifacts/android-launcher/release-0.19.0/frames`. The table compares each
240 by 262 body, excluding the changing status bar and the softkeys. The
last column counts pixels with no channel more than ten values away.
The tests also sample list and tab movement every 40 ms and check that
the stock GIF changes on a simulated alert. These measurements do not
establish original timing.

Android font edges and theme tint differ. The sound list includes an
extra Default row for Android, omits the second storage glyph and uses
the original AMR files inside VideoDJ. The alert screen is a local
adaptation. The off popup compares different slot backdrops. The ringing
screen and the Android photos are excluded from the comparison.

| Android frame | K770 step | Exact of 62,880 | Within 10 |
| --- | ---: | ---: | ---: |
| list9 | 3 | 2287 | 50491 |
| info | 4 | 2 | 53940 |
| form9 | 6 | 2024 | 50423 |
| time | 8 | 12 | 56561 |
| week | 11 | 2076 | 54158 |
| all | 12 | 2111 | 54144 |
| marked | 13 | 1932 | 50910 |
| tab9 | 14 | 1822 | 50695 |
| text | 17 | 846 | 61349 |
| picture | 20 | 1065 | 56167 |
| call | 23 | 36566 | 58682 |
| contour | 24 | 36566 | 58432 |
| attached | 25 | 1803 | 51994 |
| silent | 28 | 712 | 55824 |
| muted | 29 | 1710 | 50838 |
| enabled | 30 | 731 | 55499 |
| on | 31 | 2210 | 50085 |
| subset | 36 | 2123 | 54132 |
| replace | 39 | 797 | 56427 |
| delete | 41 | 399 | 55437 |
| silentinfo | 45 | 181 | 60921 |
| off | 55 | 2320 | 50102 |
| source | 60 | 490 | 55717 |
| sounds | 61 | 1925 | 49531 |
| sony | 62 | 2225 | 50833 |
| signal | 63 | 1662 | 51832 |
| disabled | 118 | 720 | 55777 |
