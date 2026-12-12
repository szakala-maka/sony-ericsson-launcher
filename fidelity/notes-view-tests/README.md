# Notes presentation

`NotesView` draws on the caller's 240 × 320 canvas. The list and reader
expect the normal app background. Standby overlays only the paper and text,
leaving the operator name, clock, date and softkeys to the home screen.
Pass a positive note ID for the pin, or zero for none. Row zero creates a
note. Row *n* uses `state.notes.get(n - 1)` without sorting or changing it.

## Firmware evidence

The reference frames below are local captures from
`artifacts/native-offline-exhaustive/pim-deep-01`. The app uses the original
font, language, highlight and icon resources. It needs no captured screens.

| Steps | Observed behavior |
|---|---|
| 119, 126, 135 | New note uses Add and a blank right key. The newest note appears first after save. |
| 120, 127, 131, 136 | A saved row uses View and More. Text starts at x31, including on unpinned rows. Highlight starts at x15, y64 with 31 px row pitch. The divider spans x57–174 at y142 for two rows and y173 for three. |
| 121, 130, 138 | More lists Show in standby or Hide in standby, Edit, Send and Delete. |
| 122 | The standby frame spans x4–234, y62–210. The single line of ink spans x27–210, y127–141. |
| 127–129 | The pinned icon remains after declining deletion. Bank 60880 at (4,99) matches all 188 opaque pixels on the first saved row. |
| 137 | The Note reader shows OK and More. Its frame spans x6–230, y69–283. The sample text ink spans x9–46, y75–89. |

Coordinates in the table are inclusive. The paper opacity and shadow are
estimates. Longer notes use a 26 px line pitch, eight reader lines and up to
five centered standby lines. Those capacities, the seven-row scrolling list
and wrapping are adaptations beyond the captured short examples. Reader
scroll is a zero-based wrapped line offset bounded by `maxScroll(text)`.

## Run from the repository root

```powershell
.venv/Scripts/python.exe -B android-launcher/fidelity/notes-view-tests/check.py --api35 --capture artifacts/native-offline-exhaustive/pim-deep-01/step-127.png
```

With just a JDK supporting `--release 8` and Python, omit both options.
The host test checks word and hard breaks, blank lines, UTF-16 boundaries,
preview text, compressed English slots and pin dimensions. The optional
capture check uses the original BGR channel convention and RGB565 quantization.
The optional API 35 check compiles the renderer with the production sources.
Temporary classes stay under this directory and are removed after the run.

Device checks should cover a pin moving to a different row after insertion,
clipping at each panel edge, the last reader page followed by one Up press,
and home text changing after an edit or unpin. Host checks do not render
Android Canvas or exercise controller and storage behavior.
