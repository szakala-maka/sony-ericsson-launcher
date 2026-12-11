# Original SWF native graphics foundation

This work decodes the original Sony theme artwork into Java data and provides an
Android Canvas adapter. It does **not** implement a Flash VM, run firmware, or
replace original graphics. No movie is marked fidelity-complete.

## Original-byte inventory

The reproducible machine report is
`artifacts/android-launcher/fidelity-swf/inventory.json`. It records every tag's
absolute byte offset, length, containing timeline and zero-based frame; every
symbol ID; all shape edges and fill transforms; every timeline placement and
label; and all action opcode/payload bytes. Button conditional actions carry a
separate context string; their presence in the containing frame's command list
is inventory storage, not a claim that they execute as frame actions.

All three files are **FWS version 4, 240×320 pixels, 20 fps**. Coordinates in the
model are original twips, 20 per pixel.

| Original file under extracted-v3 | Bytes | Root frames | Symbols | Vector edges | Action blocks / records |
| --- | ---: | ---: | ---: | ---: | ---: |
| `original-fs/tpa/preset/system/desktop/flash/Aperture_desktop.swf` | 83,841 | 2 | 47 | 365 | 43 / 1,337 |
| `themes/Aperture.thm/Aperture_standby.swf` | 6,260 | 49 | 7 | 20 | 8 / 732 |
| `themes/Grid line.thm/GridLine_standby.swf` | 35,318 | 27 | 7 | 64 | 10 / 243 |

The desktop's 43 action blocks include 25 DoAction tags and 18 button conditional
blocks. The Grid line directory also contains `._GridLine_standby.swf`, an 82-byte
AppleDouble companion with a non-FWS signature. It is not a movie and is excluded.

Original SHA-256 pins, also asserted by the test:

```text
c2ef3957630074cfd26170a6b510ed30defe3e9f06d0d310dba03fd371dd1a1e  Aperture_desktop.swf
cec15ffa0c5aaa27b029fbd1b891cd492591e33411de3e8b425a6687b4d0111a  Aperture_standby.swf
95444e99b2caba4487062357b40ebd7329a861de008cedb7a4d21da527f81b40  GridLine_standby.swf
```

Recursive tag counts, including sprites:

| Code / tag | Desktop | Aperture standby | GridLine standby |
| --- | ---: | ---: | ---: |
| 0 End | 12 | 7 | 3 |
| 1 ShowFrame | 285 | 201 | 117 |
| 2 DefineShape | 15 | 0 | 2 |
| 9 SetBackgroundColor | 1 | 1 | 1 |
| 12 DoAction | 25 | 8 | 10 |
| 20 DefineBitsLossless | 1 | 0 | 1 |
| 22 DefineShape2 | 2 | 0 | 1 |
| 26 PlaceObject2 | 144 | 96 | 66 |
| 28 RemoveObject2 | 3 | 2 | 3 |
| 32 DefineShape3 | 1 | 1 | 0 |
| 34 DefineButton2 | 1 | 0 | 0 |
| 36 DefineBitsLossless2 | 14 | 0 | 1 |
| 37 DefineEditText | 1 | 0 | 0 |
| 39 DefineSprite | 11 | 6 | 2 |
| 43 FrameLabel | 10 | 4 | 2 |
| 48 DefineFont2 | 1 | 0 | 0 |

## Concrete native implementation

`native-shell/src/main/java/dev/k770/nativeui/swf/` contains:

- `SwfMovie`: immutable model; original tag/action/unsupported-symbol bytes are
  retained through defensive copies. Shapes retain original bounds, solid RGBA,
  fills, line styles, straight/Bezier edges, style changes and matrices.
- `SwfParser`: bounded FWS parser, nested sprites, signed bit fields, fixed-point
  matrices, CXFORM/CXFORMWITHALPHA, display-list controls, labels, zlib lossless
  bitmaps and raw ActionScript records. Bad lengths, truncations, bad zlib and
  duplicate IDs fail. Unknown tags and unsupported characters create issues.
- `SwfTimeline`: explicitly **declarative** zero-based display-list sampling with
  replacement, inherited move fields, placement age and depth removal. It never
  infers script stop/goto behavior. Each ignored action block is reported.
- `SwfPaths`: exact endpoint joining of fill contours, with opposite-side edges
  reversed, disconnected contours and holes preserved. Stroke record order is
  retained. All 449 original edges have closed fill contours.
- `SwfCanvasRenderer`: native Canvas paths, original clipped/repeating bitmap
  fills, RGBA colors, affine transforms, nested color transforms and display-list
  traversal. No invented artwork or fallback icon is drawn. Unsupported symbols,
  missing fills, open contours, recursion and masks have explicit limitations.
- `SwfActions`: opcode names for corpus metadata only, not an interpreter.

The corpus uses solid fills and clipped bitmap fills (0x41), including unreferenced
dummy 0xffff bitmap styles with no edges. The Canvas adapter skips these empty
styles. Bitmap color arrays are straight ARGB; direct Lossless2 data is
unpremultiplied from its original ARGB representation before Android's bitmap
creation. The original source includes Lossless1 palette RGB and direct RGB,
and Lossless2 direct ARGB. Synthetic tests additionally cover RGBA palettes,
RGB15, gradient-independent signed matrix math, and transparency.

Gradient fill parsing and Canvas adapters are implemented as a foundation but
the original corpus has no gradient fills. They have no original-screen
validation. JPEG, morph shapes, Shape4, fonts and text rendering are not supported.

## Original desktop artwork reuse

Desktop symbols 3, 5, …, 25 are the twelve original **62×52** icon bitmaps. Shapes
4, 6, …, 26 apply their original bitmap fills at bounds
`[-620,620] × [-520,520]` twips. Sprite 27's frames 0…11 select these shapes in
original order; no substitute icons are needed. Bitmap exports are under
`artifacts/android-launcher/fidelity-swf/Aperture_desktop.swf/bitmap-*.png`.

The original App1…App12 variables identify, in that order: PlayNow,
InternetServices, Entertainment, Camera, Messaging, MediaPlayer, FileManager,
Phonebook, MenuItem_SetTemporaryAlarm, Calls, Organizer, Settings. This is SWF
evidence; the parent/resource-linker owns dispatch and localized labels.

Sprite 47's `init` action explicitly clones the icon prototype into a 3×4 grid,
using `x = col*70-20` and `y = row*58+19`, for col=1…3 and row=1…4. These yield
centers x=50,120,190 and y=77,135,193,251 pixels. The root `icoOrig` prototype is
offstage. Rendering the root display list without the clone actions cannot
produce the original complete menu. A native caller may draw the recovered
symbols explicitly while implementing the recovered menu semantics separately.

Example for a single icon, using an already parsed original desktop:

```java
SwfMovie movie = SwfParser.parse(originalDesktopBytes);
SwfCanvasRenderer renderer = new SwfCanvasRenderer();
int save = canvas.save();
canvas.translate(iconCenterX, iconCenterY);
canvas.scale(1f / 20f, 1f / 20f); // native adapter takes original twips
SwfCanvasRenderer.Result result = renderer.drawSymbol(canvas, movie, 4, 0);
canvas.restoreToCount(save);
// Surface result.limitations. This sample draws original artwork only.
```

`drawFrame(canvas,movie,frame,targetRect)` samples the movie's declarative display
list and stretches its original stage bounds to the caller's explicit rectangle.
It returns movie-wide issues as well as rendering issues. `drawSymbol` reports
limitations in the selected artwork subtree; it does not claim movie completeness.

## Exact unsupported fidelity frontier

All **2,312** ActionScript operation records remain unexecuted. They include
Play/Stop, arithmetic, variables, string operations, property access, target
selection, clone/remove sprites, trace, random numbers, branches, frame calls,
labels and URL dispatch. `inventory.json` preserves every opcode, raw payload,
offset and Push string. Unclassified opcode **0x2d** occurs twice in the desktop
and once in Aperture standby, near `StartVibrate` / `GetTimeSeconds` strings.
It is separately flagged as `UnclassifiedAction`; no host-call behavior is
guessed. It is absent from the consulted general SWF specification's opcode
list (and the consulted Ruffle opcode metadata).

The desktop has three unsupported characters: **30 DefineButton2, 39 DefineFont2,
40 DefineEditText**. Button records/conditional action blocks are inventoried;
button states, hit testing, key events and dispatch are not implemented. Font
and text tags retain original bytes but have no renderer. No system font or
replacement title is silently supplied.

Aperture standby's spiral and GridLine's animated lines depend on procedural
ActionScript (randomization, timing, clone/property operations). Advancing the
declarative frames is **not** a faithful reproduction of those animations.
Sprite sampling, masks and unsupported symbols are surfaced in renderer
results. A mask's unsupported interval is omitted, with a diagnostic, instead
of drawing a misleading unmasked scene.

No Android device execution or comparison against original LCD captures was
performed by this worker. Canvas anti-aliasing, clipping at bitmap edges,
stroke rasterization, nested transform rounding and pixel alpha/color rounding
have not been proven equal to Sony's renderer. A successful decode or a result
without structural limitations is not a pixel-fidelity certification.

## Validation and reproduction

Run from the project root using the existing JDK, Python and Android SDK:

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File android-launcher/fidelity/swf/Test-Swf.ps1
```

The script compiles the pure Java model and host harness, runs **214 checks**,
regenerates inventory and PNG exports, independently verifies them with Python
stdlib, then compiles the Canvas adapter against the existing Android 35 jar.
It installs no dependencies and uses no emulator. All outputs stay under
`artifacts/android-launcher/fidelity-swf/`.

Host checks cover pinned original hashes, headers, shape straight/curved delta
decoding, RGBA colors, contour closure, lossless formats and padded rows,
premultiplied transparency, immutable arrays/lists, matrix rotation/scale and
translation, signed color transforms, move-field inheritance, remove depth,
unexecuted-action diagnostics, unsupported-tag retention, truncation, corrupt
zlib and inflated-size mismatches.

The independent Python verifier reads original SWF bytes, not Java parser state.
It matches **1,062** recursive tag records, **2,312** action records including
button blocks, **449** exact shape edge records, **17** bitmap pixel SHA-256
values, and the same **17** PNGs after independently undoing PNG filters.
`verification.json` reports these totals and PASS. This verifies decoding and
export, not Android rendering.

## Format references consulted

- Adobe *SWF File Format Specification*, version 19, especially basic bit fields,
  RECT/MATRIX/CXFORM, shape records and two-sided fills, DefineBitsLossless/
  Lossless2, sprites, placements, buttons and ActionScript records:
  <https://open-flash.github.io/mirrors/swf-spec-19.pdf>. Download and extracted
  reference text are in the output directory; no runtime is bundled.
- Ruffle opcode-name metadata was read as a cross-check for the unclassified
  opcode; no Ruffle implementation or dependency is included:
  <https://github.com/ruffle-rs/ruffle/blob/master/swf/src/avm1/opcode.rs>.

Original resources were not modified. No UI source, dispatch model, memory,
Git state, dependency installation, release or emulator action was performed.
