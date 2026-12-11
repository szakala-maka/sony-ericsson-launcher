# Original DesktopTopMenuGFX2 behavior contract

Recovered 2026-12-11, read-only MAIN/FS/reference-frame investigation. Output is
`artifacts/android-launcher/fidelity-desktop/desktop-contract.json`, with exact
resource IDs, original labels, rectangles, key targets and source region hashes.
`source-excerpts.txt` contains bounded annotated original disassembly.

This establishes an implementable **settled 240x320 desktop profile** and original
navigation arithmetic. It does not establish a complete menu visibility engine,
the original text rasterizer, or animated transitions. No guest session, Android
device, Unicorn execution, dependency install, flash write or original-file edit
was performed. Parent owns root memory and native Canvas integration.

## The actual renderer, not the similarly named desktop module

Original MAIN SHA256 is
`86ff41bfca28fdee6ae1289341cdd5681fbfcf6df7844e507cd1617327013f52`.
Addresses below are original mapped MAIN addresses, Thumb entry points even unless
explicitly marked ARM. They are recovered boundaries, not original symbol names.

The menu's `DesktopTopMenuGFX2` token is UTF-16LE at `45CED9C0`; its original
`{value, UTF16-name-pointer}` table record at `45CED670` has value **13**. The
lookup algorithm `454BCB24` reads the name pointer at record+4 and returns the
value at record+0. The parser `454BCE3A` uses table `45CED620`, and stores the
menu layout byte at `454BCEEA..EC`.

The LaF factory `45448E5C` dispatches layout13 through byte `6C` at `45448E80`
to `45448EE2`, which calls **`45450C50`**. This creates
**`ListLaF_TopmenuWFX`**, descriptor `45CD996C`, vtable `45CD9978`, original
file string `dsp_list_laf_topmenu_wfx.c` at `45CD9950`.

The generic `ListLaF_Desktop` (`4544B120`, descriptor `45CD967C`) is a different
LaF. Its medium geometry resembles this desktop, but its edge clamp must not be
applied here. Early investigation of that module is retained as comparison
evidence; the final contract uses WFX. The complete caller chain copying parser
fields into GUI setters has not been recovered, so that last linkage remains
qualified; the exact token enum, factory target, and frame geometry agree.

## Visible original profile and replacement limits

`MainMenu` has 14 direct `<element>` declarations, `MapToKeypad`, and
`<highlight>4</highlight>`. Two adjacent alternatives occupy one visual slot:

- `PlayNow replace="next"`, followed by `OperatorWebPage`.
- `DesktopCallListLink_Hook_Id replace="next"`, followed by `Calls`.

The reference frames display the following row-major profile. Each icon and label
is linked through the original MAIN symbol tables by the resource-linker, not
inferred from filenames. Opaque icon pixels corroborate every visual slot in
three existing original frames. The first alternative shows PlayNow's graphic;
the Calls slot shows the original Calls graphic. A hook could supply the same
visual content, so this does **not** prove which internal Calls hook instance
was active. Do not equate 14 declarations with 14 visible cells or silently treat
every declaration as visible in other menus/contexts.

| Index | Original element ID | Original English label | Normal / selected icon ID |
| --- | --- | --- | --- |
| 0 | PlayNow | PlayNow (original trademark retained in JSON) | 60943 / 60944 |
| 1 | InternetServices | Internet | 60053 / 60054 |
| 2 | Entertainment | Entertainment | 60032 / 60033 |
| 3 | Camera | Cyber-shot (original trademark retained in JSON) | 60030 / 60031 |
| 4 | Messaging | Messaging | 60035 / 60036 |
| 5 | MediaPlayer | Music player | 60463 / 60464 |
| 6 | FileManager | File manager | 58931 / 58932 |
| 7 | Phonebook | Contacts | 60045 / 60046 |
| 8 | MenuItem_SetTemporaryAlarm | Alarms | 60024 / 60025 |
| 9 | Calls (visual fallback identity; hook unresolved) | Calls | 60028 / 60029 |
| 10 | Organizer | Organizer | 60043 / 60044 |
| 11 | Settings | Settings | 60049 / 60050 |

Initial focus is **index4, Messaging**, corroborating zero-based highlight over
the resolved visible profile. Existing home-usability evidence exercises
Messaging -> Down -> Contacts -> Down -> Organizer -> Right -> Settings; Back
from Settings retains Settings focus in the grid, then Back returns home. This
is evidence for that route and warm return, not for fresh-entry focus retention
in every lifecycle. XML entry IDs and label text IDs are preserved in JSON.

Runtime predicates deciding availability/replacement and operator customization
are still unresolved. `cust_menuitem.c` at `453ECC36..62` explicitly compares
`DESKTOP_CALL_LIST` and invokes `453ED02C`, reinforcing the hook qualification.
The parser recognizes replacement/lock tokens and stores per-element state, but
that does not recover the complete runtime selection policy.

## Source geometry and selected image positions

WFX initializes these literals in **`45451264`**:

| Object field | Meaning inferred from its consumer | Value |
| --- | --- | --- |
| +36 / +38 | columns / rows | 3 / 4 |
| +28 / +26 | normal cell width / height | 73 / 53 |
| +2A / +2C | left / right margin | 9 / 8 |
| +2E / +30 | horizontal / vertical gap | 2 / 2 |
| +32 / +34 | bottom / top margin | 9 / 0 |
| +1E / +20 / +24 | title top / bottom / nominal text height | 7 / 7 / 22 |
| +22 | initialized parameter; consumer meaning unresolved | 10 |

Offsets in this table are hexadecimal. Width73/height53 include transparent
padding in the actual assets; do not resize the nontransparent footprint to
fill the cell. Selected source assets are91x67, separately supplied originals.

`layout.xml` declares default display object `(x=0,y=28,width=240,height=262)`.
WFX title rectangle helper **`454515A4`** copies the object left/right/top and,
when `4548EE9C(owner)==1`, sets its bottom to top+7+22+7 = **64**. Otherwise it
collapses the title rectangle to zero height. The reference profile has title
enabled, object bounds `[0,240,28,290]` in original L,R,T,B order, and title
height36. This is corroborated by pixels; no runtime object RAM was captured.

For `i`, `column=i%3`, `row=i/3` (integer), page start0, the normal rectangle
helper **`45450CC8`** gives:

```
left   = 9 + 75*column
right  = left + 73
top    = 28 + 36 + 55*row
bottom = top + 53
```

Normal image origins are x **9,84,159**, y **64,119,174,229**. For more items or
another display size, original fit helpers `454512F8`/`454513CC` can reduce cell
dimensions and account for scrollbars. This report does not generalize the
240x320 result to other resolutions, orientations or item counts.

Initialization **`45450E30..32`** enables selected expansion (`state+3A=1`).
Selected-rectangle helper **`45450D68`** expands the normal rectangle by9 on
both horizontal sides and8 on both vertical sides, without the generic Desktop
edge clamp. Resulting selected rectangles are91x69. The static icon draw helper
**`454516B4`** centers the actual source bitmap using signed division by2,
truncating toward zero; it clips when source dimensions exceed the destination.

Thus a settled91x67 selected image starts at x **0,75,150**, y
**57,112,167,222**. The right selected rectangle ends at **241**; clipping belongs
to the display/graphics clip, not a shift left to149. Exact observed matches:

- Messaging selected: `(75,112)`,4207/4207 opaque pixels within8 channel levels.
- Contacts selected: `(75,167)`,3581/3581 within8.
- Settings selected: `(150,222)`,2386/2386 within8.

The measurement initially required the whole image inside240px and therefore
falsely favoredx149 with25.54 mean channel error. Allowing the source's final
column beyond the display findsx150 with0.441 error. This caught the distinct
WFX/generic-Desktop boundary behavior; the final JSON usesx150.

WFX item painting **`45451120`** compares the destination size to that item's
selected rectangle size, choosing selected image getter `45446260` only on a
size match; otherwise it uses normal image getter `4544622C`. This is a real
transition-state condition, not simply a selected boolean. Final composition
can reproduce settled normal/selected layers, but transition interpolation,
invalidations and drawing order during motion are not fully recovered.

## Keys and wrap, from the actual WFX callback

Actual key callback **`45450F2C`** branches on original logical enums from the
original keypad table (`docs/k770-offline-keypad-map.md`): Up09, Right0B,
Down0D, Left0F. It ignores fifth argument values>=3; original meanings and repeat
timing of0/1/2 have not been established here. An input adapter still needs the
original lifecycle gating; do not execute both Android key down and key up as
two actions.

For a valid selected index and12 active items:

```
Right: (i+1) % 12
Left:  (i+11) % 12
Down:  (i+3) % 12
Up:    (i+9) % 12
```

Right/Left cross row boundaries: Entertainment2 -> Right -> Camera3;
Camera3 -> Left -> Entertainment2; Settings11 -> Right -> PlayNow0;
PlayNow0 -> Left -> Settings11. Up from the top row wraps to the bottom row in
the same column. Down from the bottom wraps to the top. These wraps are source
translations, not newly executed native key trials.

Both horizontal paths reject count<2 and focusFFFF, then call focus setter
**`4543DD14`**. Getter **`4543DEB4`** reads focus at list+`B6`; count getter
**`4543E064`** reads list+`C0`. Up helper **`454514AC`** and Down helper
**`4545152C`** use a padded grid when N is not divisible byC:

```
pad = (C - N%C)%C
Up:   candidate=(i+N+pad-C)%(N+pad); if candidate>=N: candidate-=C
Down: candidate=(i+C)%(N+pad);       if candidate>=N: candidate=N-1
```

This is not per-row wrap. The source division veneer **`4555041C`** enters
`44680584` (Thumb->ARM), then ARM code `44680588..44680674`, returning
**remainder inr0, quotient inr1**, preservingr2/r3. Assuming ordinary C ABI
quotient-inr0 would reverse the recovered geometry/navigation calculations.

The callback first checks common numeric accelerators **`454496CC`** and invokes
**`45449708`**. UTF16`MapToKeypad` at`45CEDA0C` maps to3 via record`45CEDA40`;
parser`454BD22E` stores that value. In accelerator configuration3:

```
1 2 3 -> indices 0 1 2
4 5 6 -> indices 3 4 5
7 8 9 -> indices 6 7 8
* 0 # -> indices 9 10 11
```

After selecting a valid target it dispatches event **0FC2**, so the numeric
accelerator requests activation, not only focus movement. Optional state+12
handling skips entries flagged by getter`4544640C`; another list flag can affect
non-keypad modes. The XML-to-list setter chain and runtime skipping state are
not captured; the matrix above is the source configuration3/no-skipped-item
contract. It must not be generalized to all menu accelerators. Centre/softkey
activation lives above this WFX arrow callback; Back/Clear are not handled here.

## Text and highlight boundaries

WFX title painter **`454515E4`** retrieves the focused item's original label via
`45446198`. It resolves theme text color with key`19` (hex) via`454B938C`, and
theme background with key`3F`/argument1. The original theme-name table at
`45CE6D84` maps `Desktop_title_text` to25(decimal)=19(hex).

At **`45451630`**, title font selection is **30(hex)** through`45493668`.
Original font initialization **`45493BDE..BE6`** passes fontID30 and UTF16 name
**`E_22R` at`45CDBC40`** (`45CDBB34+10C`) to`45493A30`. This gives the actual
regular font descriptor corresponding to layout spelling`FontE_22R`. It does
not prove Android's size22 rasterizer produces identical pixels. Original font
selection uses cache table`2016EE1C`, global current-font byte`20052BE2`, and
context setter`454981B4`. Value3 passed to`4549814C` is a graphics context mode
atcontext+20, **not** a font identifier.

The title text draw boundary is **`45492C0C`** with alignment argument2, header
bounds, nominal rowheight22, top offset7 and resolved colors. Baseline, glyph
hinting, kerning, rounding and font-engine interpretation are not recovered.
Measured ink masks (`maxRGB<100`, ROI[0,28,240,64), exclusive right/bottom):
Messaging`[73,37,168,56)`, Settings`[85,37,155,56)`. These are observed glyph
bounds, not text baselines. Existing original regular/bold TTFs and fonts.xml
are pinned; replacing them with Android system fonts is unsupported.

Original icon width/height boundaries are`45493D24`/`45493D38`, static image
draw`45498254`; text width/height measurement used by other item text paths is
`45498F34`/`45498ED8`. These are relevant call boundaries, not recreated font
engines.

WFX creates a synthetic highlight itemID`FFFD` at`45450E3E..5C`; painter
`45451120` routes it to **`454517CC`**. That helper uses theme/effect image key
**3000** via`454893AC`; an animation instance may draw via`454AAE34`, otherwise
`45488FE8` paints the theme image. Its explicit final fallback is original
iconID**EA82**=60034, a91x67 white oval. The reference purple corner frame must
not be replaced with this fallback unconditionally. Actual theme files spell
the property **`Desktop_higlight_image`** (no second h), which the original
theme-name table retains. Transition timing and effect-resource decoding remain
separate work.

## Frame match and color qualification

`measure_frames.py` uses only existing original PPMs and linked original PNGs.
Its PNG parser checks chunk CRCs and reconstructs PNG filter rows. It locates
with dispersed fully opaque source pixels, then scores every opaque pixel.
Transparent/partial-alpha edges and animated overlap are excluded from exact
asset-color claims. All36 icon placements across3frames are retained, including
small overlap discrepancies near the selected image, with both channel orders
reported. This is pixel matching, not OCR or visual-identification automation.

**Every best match reverses the exported PNG's red/blue channels.** In unoccluded
areas, BGRA interpretation usually yields mean absolute channel error0.3..0.65;
the selected Messaging/Contacts/Settings matches above all meet the8-level bound.
This affects original PNG payloads and original zlib pixels, not only one format.
No assets were changed. The QEMU LCD path in`w580-lcd.inc` explicitly expands
RGB565 usingr=(v>>11)*255/31,g=((v>>5)&63)*255/63,b=(v&31)*255/31; it does not
make this comparison a physical-handset color calibration. Either resource
channel handling or original display/panel handling needs independent resolution.
Report a raw-asset view and an oracle-frame comparison distinctly; don't silently
change linker semantics or claim a verified handset color order.

## Reproduce and limits

From project root, existing environment only:

```powershell
.\.venv\Scripts\python.exe -B android-launcher/fidelity/desktop-behavior/build_contract.py
.\.venv\Scripts\python.exe -B android-launcher/fidelity/desktop-behavior/measure_frames.py
```

`build_contract.py`: PASS original MAIN pin,45 bounded source regions,8 source-file
pins, exact UTF16 token/font records, source dispatch byte, mode-block pins and12
profile cells; original source hashes unchanged. `measure_frames.py`: PASS3
original PPM decodes,36 original icon placements scored, all3 selected icons
corroborated with every opaque pixel within8 after the explicit channel-order
comparison. No new firmware UI execution or physical-device validation follows.

Remaining unknowns: replacement/visibility predicates, actual Calls hook
instance, full parser-to-GUI field-copy chain, key-state/repeat lifecycle,
font-engine raster/baseline, display color interpretation, animation timing and
transition composition. The parent should keep those qualifications in the
native implementation's fidelity claims. Root memory was not edited under the
delegated ownership limit; this report is the bounded capture for parent routing.
