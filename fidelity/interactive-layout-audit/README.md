# Bounded original interactive-layout audit — 2026-12-12

Three corrections have direct original-frame support. No production source,
existing evidence, memory, device, guest, or build was changed by this audit.
Parent owns integration and live validation. `input-pins.json` fixes the exact
32 inputs; `verification.json` contains the measurements and original LNG slots.

## 1. Nested titles need `Title_text`, not the desktop-title color

**Patch:** retain `NativeChrome.drawTitle` as a desktop-only helper; use a
nested-title path with original theme `Title_text` for `SonyUi.title` and
`NativeLauncherView.drawOriginalList`. Other callers must choose the appropriate
title profile explicitly. Do not silently recolor the desktop grid.

Exact source: original THM `Theme_Sony Ericsson_6024.1.thm`, SHA256
`759cf1a913209efead410c931f3f8c4c907926ce392b1b0e2a5186d111c84a2a`,
member `Theme.xml`, declarations `Title_text Color="0x400040"` and
`Desktop_title_text Color="0x47314f"`. NativeArtwork selects this exact THM.

| Preserved LCD frame | Solid nested-title pixels `(65,0,65)` | Solid desktop-color pixels `(65,48,74)` |
| --- | ---: | ---: |
| `artifacts/native-offline-apps/apps-interactive/25-messaging.ppm` | 423 | 0 |
| same directory, `34-organizer-list.ppm` | 361 | 0 |
| `artifacts/android-launcher/fidelity-reference-01/0008-settings.ppm` | 467 | 0 |
| `artifacts/android-launcher/fidelity-visuals/native-validation-messaging.png` | 0 | 324 |

Values are the existing oracle's floor/expand RGB565 conversion of those exact
theme colors. `0008-settings` actually shows **Select profile**, not a Settings
tab: its filename is not a semantic oracle. Title masks use ROI `[0,28,240,62)`
to exclude the old native selector at y63. Original Messaging ink bounds are
`[73,37,168,56)`; these are observations, **not an inferred baseline**.

**Objection / limit:** `Title_image -> RowTitle.png` exists, but unconditional
overlay is unsupported here. Original nested headers preserve thousands of
exact navigation-background pixels, while `RowTitle.png` is an almost entirely
opaque 240x71 gray image. Do not add it simply because its name sounds right.
Changing only the title color does not solve title raster/advance differences.

## 2. Sampled single-line menu icon pitch is 31 pixels

**Patch:** for this observed single-line profile, first row y64, pitch31,
25x25 icon origin `(4,68+31*row)`, selector probe span y64..95 (32 pixels).
Keep icon inset4 independent of pitch: centering a25px icon in a31px cell gives
the wrong origin. A33px icon slot gives inset4. Update the matching native touch
row mapping to `(y-64)/31` when applying the visual profile.

The seven original Messaging icon origins are `(4,68)`, `(4,99)`, `(4,130)`,
`(4,161)`, `(4,192)`, `(4,223)`, `(4,254)`. Existing native screenshot origins
are y66,98,130,162,194,226,258. Both sets use the **same original25x25 icons**:
their opaque pixels all match within8 channel levels, using the previously
measured icon-only red/blue order. Organizer independently reproduces all seven
original origins. Totals:21 original/native icon placements,7,635 opaque pixels.

Exact original menu source: `sony/fs/tpa/preset/system/menu/menu.ml`,
`MainMenu/Messaging/Menu_Messaging_Id` and
`MainMenu/Organizer/Menu_Organizer_Id`, preserved left-icon symbols. Original
symbol/ID records are in `sony/linked/menu-links.json`; byte-pinned `.icn`
records are in `input-pins.json`. Messaging IDs are60510,60515,60509,61077,
60516,60511,60513 in measured order. No image was resized to obtain these matches.

The clean vertical probe atx210 differs from the original navigation background
at y64..95, versus native y63..94. This proves the vertical change for these
captured first-row selections; it is not a recovery of the whole selector.

**Objections / limits:** `layout.xml` `BackgroundManager`, attr positions26/27
literally declare231x33 for `HIHGLIGHT_FULL_SCREEN_LIST`; actual theme source
`Navigation+AF8-HighLightSmall.png` is231x38. Neither number proves row pitch.
Original selected rows also preserve navigation pixels atx215..230, y75/y90;
native fills that strip. Alpha composition/edge shape and the reason for this
horizontal discrepancy remain unresolved. Do not infer a215px clip or a universal
row/selector geometry. Original disabled-state policy, all list types, scrolling,
label anchors, original font mapping and baselines remain unproved by this audit.

## 3. Notes/contact-name/alarm-text use the small original editor image

**Patch:** add an opt-in small-input profile for these measured editor routes:
`Input_small_image -> Input2.png`, **unscaled at `(0,64)`**, ending y290. Do not
apply this result automatically to SMS, long message composition, or every
generic editor. The prior generic `SonyUi.editor` used `Input_image -> Input1.png`
at `(0,24)` with first text baseline88, which cannot match these captured profiles.

Exact source declarations: same THM `Theme.xml`, `Input_small_image` and
`Input_text Color="0x1a001a"`; `layout.xml` `BackgroundManager` attr positions40/41
are240x226 `INPUT_SMALL`, versus positions38/39,240x262 `INPUT`.
`StringInputInfo` attributes explicitly describe30px input status-icon and
counter widths and24px info object height, but do not by themselves establish
the visible origins below.

For each of three original frames, all4,340 fully opaque source pixels in the
clean x200..219 strip match within8 levels with `Input2` at y64. Bounded scans
over both input images, heights226/262/266 plus their actual height, origins24..72
find that as the unique minimum raw RGB error (MAE2.001536). The old unscaled
Input1/y24 hypothesis matches only3,340/5,200 opaque strip pixels within8,
MAE9.184487. Counts are different-sized probes, not a whole-screen score.

All rectangles below are **visible ink/footprints**, exclusive right/bottom.
They are not text baselines, font/em sizes, layout client rectangles or editable
viewport limits. Ink threshold is maxRGB<100; info footprints are difference>8
from clean Input2, compared after RGB565 conversion.

| Original capture | Title ink / displayed title | Body ink | Observed caret | Info footprints |
| --- | --- | --- | --- | --- |
| `artifacts/native-offline-apps/apps-interactive/66-note-editor.ppm` | `[98,37,141,52)` / Note | empty | `[21,158,22,175)` | `[128,78,158,98)`, `[159,78,189,98)` |
| same directory, `07-contact-name-editor.ppm` | `[103,37,137,52)` / Edit | `[23,165,89,182)` / Name: | `[21,190,22,207)` | same two footprints |
| `artifacts/native-offline-editors/first/105-alarm-text-baseline.ppm` | `[71,37,169,52)` / Alarm text | `[21,165,138,182)` / Alarm text: | none visible in this frame | `[128,78,158,98)` only |

The observed carets are1x17px vertical marks, not literal `|` glyphs. The alarm
frame does not prove a missing caret defect or blink timing. At clean x210,
Input2 source header ends before sourcey53 (LCD117); its opaque body ends before
sourcey219 (LCD283). Rounded corners/transparent tail end before y290.

Displayed softkeys: Note **Save / More**, name and alarm **OK / More**. These and
the table's titles/labels exist verbatim in the original decoded LNG; complete
duplicate-slot sets are in `verification.json`. Alarm text and Alarm text: have
exact slots7264/7265. An equal duplicate string is not proof of the original
semantic symbol chosen by that screen.

**Objections / limits:** large context pictograms and the Aa/T9-like info
pictograms are visible but their original bank IDs/symbols have not been
identified here. Footprint measurement is not a license to redraw them, use
system icons, or enlarge menu icons. Original editor Up/Down semantics, fonts,
text client rectangles, predictive text, mode cycling and complete viewport/
cursor scrolling are not recovered by these three blank-entry observations.
The parent's separate Unicode/cursor-viewport fixes need their own tests.

## Reproduce

Use the already installed document Python/Pillow/NumPy runtime; locate it using
the workstation's `codex-local-runtime/scripts/locate_runtime.py`. No installation
is needed. From the project root:

```powershell
& '<located-document-python>' -B android-launcher/fidelity/interactive-layout-audit/verify_audit.py
```

Actual audit run: **PASS**,32 frozen SHA256 input pins,4 title frames,21 exact
icon placements /7,635 opaque icon pixels within8,3 small-editor frames /
13,020 clean opaque input pixels within8. Captured metadata hashes are checked;
the alarm source run reports completed/owned-process-closed/flash-unchanged.
The script writes only `verification.json` beside itself. Original inputs remain
unchanged. No current integrated Java, font fidelity, device rendering, full
screen equivalence, real handset behavior or emulator runtime is tested here.

Original PPMs are from the existing development compatibility oracle. The frozen
native screenshot proves the earlier discrepancy and remains independent of
concurrent parent edits. No root build/device/memory/Git operations were run.
