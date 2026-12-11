# Native K770 visual direction

This Android theme is an original native reinterpretation of the compact K770
navigation experience. All shipped artwork is Java Canvas geometry or an Android
vector drawable. It contains no firmware images, screenshots, extracted icons,
manufacturer logos, fonts, or wallpaper assets. No firmware execution is needed
to build or draw it.

## Evidence and interpretation

References inspected in the existing repository (observation only):

- `research/home-startup/templates/home.ppm`: a 240 x 320 portrait standby screen,
  a narrow status strip, right-aligned time/date, and bottom Calls/Menu legends.
- `research/home-startup/templates/menu.ppm`: twelve colorful object icons in
  three columns and four rows, a selected-item heading, visible focus brackets,
  and Select/Back legends. The selected messaging icon is enlarged in this capture.
- `research/offline-coverage-review/contact-sheet-01.png`: settings and profile
  lists use a translucent full-width selection bar and persistent softkey labels;
  the sheet also demonstrates changing text lengths and writing directions.
- `research/offline-feature-inventory/more-menus.png`: mixed portrait menus and
  landscape editors demonstrate persistent command legends and overlays. Photo
  editor content in this sheet is evidence only and is not included in the app.

The home/menu captures show a pale violet wallpaper and shaded object icons.
The blue and green palettes here are a deliberate new design choice, not a claim
that these captures establish an exact original blue/green theme. Flowing ribbons
and gentle highlights retain the sense of depth while a darker canvas improves
white text contrast. Original rounded icon tiles replace detailed shaded objects
with readable silhouettes. Layout and navigation cues carry the resemblance;
pixel-level fidelity and firmware behavior are outside this theme's scope.

## Layout guidance

- Use the full available application surface, with safe system insets. Keep a
  compact status row, content area, and persistent bottom softkey legend. Do not
  draw a phone shell or on-screen numeric keypad.
- Home: keep substantial quiet space above the time/date, align the clock to the
  trailing edge, and use the bottom legend for available actions. Keep labels
  truthful to the Android implementation; do not imply network connectivity.
- Main menu: use three columns and four rows. Show the selected item name in the
  heading and keep icon labels short. Physical directional keys move focus;
  selection needs both a visible background and a readable name. Avoid relying
  on color alone. A modest icon scale change may reinforce focus, but keep the
  cell size stable and do not obscure neighboring icons.
- Lists: use a consistent leading icon gutter, a flexible text region, and a
  full-row selection background. Let long text wrap or provide horizontal space
  according to the host UI; do not compress fonts to match a screenshot.
- Place white `TEXT` on the dark wallpaper/selection fills, `MUTED` on secondary
  labels, and `ACCENT` on small highlights. Suggested text sizes: 13–14sp status,
  16–18sp menu/list text, 14–16sp softkeys, and 40–48sp home clock. Honor font
  scaling and allow rows to grow. Softkeys should sit on a stable dark surface.
- Suggested icon size: 40–48dp in menu cells and 24–32dp in lists. Use at least
  48dp touch targets regardless of painted icon size. On compact screens reduce
  blank margins before reducing text. The 240 x 320 references establish visual
  proportions, not Android pixel or touch-target sizes.

## Theme API

`dev.k770.launcher.RetroTheme` has no UI-library or third-party dependencies and
uses Java 8-compatible platform APIs available at minSdk 26:

| Member | Contract |
| --- | --- |
| `TEXT`, `MUTED`, `ACCENT` | Public ARGB color constants. |
| `wallpaper(boolean green)` | Fresh drawable, stretches its logical portrait canvas to its bounds; blue by default, green when true. |
| `icon(String id)` | Fresh drawable with approximately 48dp intrinsic dimensions; aspect-preserving artwork centered in arbitrary bounds. Null/unknown IDs use the default glyph. |
| `selection(boolean selected, boolean green)` | Fresh view-background drawable; selected states have dark tinted fills and a bright outline; unselected is a quiet translucent fill. |

Supported IDs: `entertainment`, `internet`, `camera`, `messaging`, `media`,
`files`, `organizer`, `contacts`, `radio`, `calls`, `apps`, `settings`, `notes`,
`calculator`, `alarm`, `bluetooth`, and `default`.

Drawables support alpha and color filters. Each call creates an independent
instance so one view's bounds, alpha, or tint do not affect another. Icon art
uses a 48-unit canvas with clear strokes, a restrained highlight, and individual
category colors. Wallpaper gradients are prepared on bounds changes; no timers,
bitmaps, external files, or animation loops are required. The wallpaper reserves
most visual detail for the lower half and adds top/bottom scrims. Intrinsic icon
sizes and selection radii use the system density; callers should supply explicit
view dimensions when using a display with a distinct density.

`app/src/main/res/drawable/launcher_icon.xml` is a separate original orbit and
direction symbol in a 108-unit vector canvas. It is a standard vector resource,
not an adaptive-icon resource; the host manifest may reference it directly.

## Validation and limits

Theme checks on 2026-12-11 passed: `javac -source 8 -target 8 -Xlint:all`
against the installed API 35 `android.jar`, and Android build-tools 36 `aapt2
compile` followed by `aapt2 link` against API 35 with a temporary minSdk 26
manifest. Java emitted only the expected source-8 bootstrap and platform
`getOpacity()` deprecation warnings. Check outputs stayed in the system temporary
directory; the application's manifest and build configuration were not changed.

Compile the Java source against Android API 35 with Java 8 language compatibility
and compile the drawable with Android's resource compiler. The root integration
build and tests cover the complete application. Theme source/resource compilation
alone does not establish device rendering, touch behavior, keyboard focus routing,
font scaling, or accessibility correctness; check those through the integrated
app. No original firmware or handset behavior is simulated by these drawables.
