# Original editor assets, popup and SMS study

Bounded source-backed research, 2026-12-12. No production source, original
capture, memory, Git state, device, build, QEMU guest or parent session was
changed. All writes are in this directory and the assigned ignored artifact
directory. The running original firmware remains exclusively parent-owned.

## Recovered editor resources

Coordinates are original 240x320 LCD pixels; origins refer to the complete
decoded asset including transparent margins. All wrapper offsets are `(0,0)`.
No image was synthesized, redrawn, copied from screenshot pixels or enlarged.

| Observed profile / resource | Original numeric ID | Asset size | Origin | Exact opaque pixels per frame |
| --- | ---: | --- | --- | ---: |
| Note context | 60206 | 110x80 | (10,80) | 3,434 |
| Contact-name context | 60214 | 110x80 | (10,80) | 2,147 |
| Alarm-text context | 60180 | 110x80 | (10,80) | 1,796 |
| Aa, all three small editors | 60323 | 30x24 | (128,76) | 600 |
| T9-like, Note and contact-name | 60322 | 30x24 | (159,76) | 600 |
| Aa, settled SMS body | 60323 | 30x24 | (138,32) | 600 |
| T9-like, settled SMS body | 60322 | 30x24 | (169,32) | 600 |
| Lowercase a, sampled T9-off SMS after first letter | 60318 | 30x24 | (138,32) | 600 |
| Phone-number/SMSC context | 60185 | 110x80 | (10,80) | 2,573 |
| Phone-number/SMSC numeric123 | 60314 | 30x24 | (128,76) | 600 |
| Send-message review envelope | 60816 | 110x80 | (10,80) | 3,000 |

The small-editor sources are the exact independent frames pinned by the
preceding `interactive-layout-audit`. Alarm's entire absent-T9 30x24 rectangle
matches independently sourced `Input2`/navigation background exactly (720px).
Presence here does not recover the complete mode-dependent visibility rules.

Opaque comparisons swap red/blue **only for decoded original icon records**,
then floor RGB565 and expand: R/B `floor(channel/8)*255//31`, G
`floor(channel/4)*255//63`. Theme images retain their source RGB order. The
source/icon-byte format remains RGBA; this is the measured compatibility-oracle
display order, not a physical handset claim. Conventional straight-alpha
compositing of the context images over original theme pixels differs by at most
9 channel levels at translucent edges, so exact opaque matches do not establish
an exact alpha renderer.

`verification.json` records original MAIN addresses, ID-index/offset addresses,
symbol-table hash records and addresses, record SHA256, raw-RGBA SHA256, alias
IDs and measured visible/opaque bounds. Original symbolic **names** were not
recovered. Descriptive labels above are documentation, not invented firmware
symbols to pass into a symbolic resource resolver.

## Write new popup

Both independent preserved captures agree: robust `settings-finish-ui-reference-05/new-popup.png`
and the parent's `fidelity-workflows-04/0012-lsk-write-new.ppm`. Their statusbar
times/backgrounds differ, while the measured popup interior agrees. These
results apply to this Write new popup, not every More/options popup.

| Row | Original record candidate(s) | Asset | Matching origin |
| --- | --- | --- | --- |
| Text message | 60504 / 60836 | 25x25 | (18,90) |
| Picture msg | 60776 | 25x25 | (18,121) |
| Equivalent Picture candidate | 60748 | 25x25 | (18,122) |
| Voice message | 60847 | 25x25 | (18,152) |
| Email | 60749 | 25x25 | (18,183) |

All opaque source pixels match with zero error. 60504 and 60836 are actual
same-address, identical-record aliases. For Picture, the complete visible RGBA
of 60748 at y122 equals 60776 at y121, including every translucent pixel;
60748's last row and 60776's first row are empty. No screenshot can distinguish
the original requested ID in either pair. Use 60776/y121 for the measured 31px
origin pitch if integrating these original bytes, while retaining this explicit
ID ambiguity. Recover the actual firmware resource-ID call argument to prove
which alias the runtime requested. Remaining popup icons are unique candidates
in the bounded opaque search, without proof of symbolic names or call arguments.

Exact theme sources and source transforms:

| Theme property / member | Source size | Measured destination |
| --- | --- | --- |
| Popup_image / `PopUp.png` | 214x234 | unscaled at (13,41), ends (227,275) |
| Popup_title_image / `PopUp+AF8-title.png` | 212x39 | best tested fit: (23,44), 195x36 |
| Popup_highlight_image / `PopUp+AF8-HighLight.png` | 203x38 | (27,86), 176x33 |

The body has **11,090/11,090 exact opaque clean-strip pixels in each capture**.
The masks exclude icons, text, title and divider. The source also reproduces
all 8,402 fully opaque bottom pixels below y235 exactly in a separate probe.

Best tested sampling for title/highlight uses **floor-anchored nearest**:

```python
scaled = source[np.arange(dst_h) * src_h // dst_h][:,
                np.arange(dst_w) * src_w // dst_w]
```

This differs from Pillow's center-based nearest sampling. For the title,
floor-anchored sampling over independently matched popup body yields
5,070/5,101 exact clean pixels, MAE 0.060054, max difference 25; 5,082 are within
9 levels. Thus 31 edge pixels still differ. The translucent-corner renderer is
not fully recovered. For highlight, the clean x193..202 strip has 330/330 exact
pixels. A top-left unscaled crop also exactly matches that strip because the
source is horizontally uniform and its bottom stripe is omitted. That probe
cannot distinguish these two highlight operations. Normal nearest resize
matches 300/330, bilinear 270/330. Uniform-middle removal and crop/nearest/
bilinear alternatives are retained in `popup-verification.json`; no 9-slice
renderer is established. Use the best source transform as a bounded fit with
this limitation, rather than describing it as exact recovered firmware drawing.

Measured text **ink boxes**, exclusive right/bottom:

| Displayed text | Ink box |
| --- | --- |
| Write new | [73,53,168,68) |
| Text message | [45,93,189,115) |
| Picture msg | [47,124,172,146) |
| Voice message | [45,155,204,177) |
| Email | [47,186,102,203) |

Row ink tops have 31px pitch. Leftmost ink differs by glyph bearing; no logical
text origin or baseline is recovered by these boxes. The solid original title/
normal-row color is (65,0,65), corresponding to theme `Popup_title_text` /
`Popup_text` 0x400040. Selected text includes 573 exact pixels of theme
`Popup_highlight_text` 0xd3d3d3 -> RGB565(213,210,213). Outer popup alpha/dimming,
full edge composition, disabled states, scrolling and other popup styles remain
unverified. Do not reuse this as a generic options-menu geometry.

## Settled SMS editor

Source frame is original `settings-finish-ui-reference-05/sms-continue.png`,
SHA256 `38c3e4abe93af863cba0fc069ff9451fa98b60942d460916fa09f4196d4f69d9`.
The earlier black transient SMS frame is not an oracle.

**Use `Input1.png` unscaled 240x266 at (0,28), clipped at softkey y290.**
The full navigation-plus-input alpha model across 60,305 clean pixels has
MAE 0.016610, max error 9; every one of 58,668 source-opaque clean pixels matches
exactly. Flat opaque strips alone falsely tie several resized images/origins;
including alpha edges and regions outside each candidate panel resolves the
best unscaled source at y28. The prior y24 proposal does not match this frame.

The measured empty-body caret is `[11,68,12,85)`, a **1x17 vertical mark**.
Aa/T9 origins are in the first table. No context graphic or title is visible.
Observed softkeys are **Continue / More**. This blank frame does not recover
cursor blink timing, line spacing, typed-text bearings, wrapping, scrolling,
multi-tap/predictive behavior or recipient/send workflow. No device input,
recipient, send action or guest control was performed by this study.

## Parent integration guidance

### Additional original T9-off / newline captures

`study_sms_modes.py` and `sms-mode-verification.json` freeze six additional
robust05 frames plus source inputs, without repinning or modifying the earlier
studies. All five editor frames reproduce the same unscaled `Input1.png` at
(0,28), height266 clipped at290: 55,860 clean panel pixels per frame are within
9 channel levels, MAE0.016732. The broad mask includes bottom/alpha edges and
excludes the short body text/caret and upper-right transient input preview.

The **lowercase a** indicator is original numeric **60318**, 30x24 at (138,32),
zero wrapper offsets. Its 600 opaque pixels match exactly in all three
`sms-off-first-letter`, `sms-case-one`, and `sms-case-two` frames. Original MAIN
record is `0x459d4506`, SHA256
`7f5e38bc5ec550def659907f9c7102f7c8a8f460089f89944dfe1aeafca0cd78`.
Bank ID index is `0x458f5560`, 24-bit offset entry `0x458f6706`, and original
symbol-table record is `0x458bbdec` (hash `0xeb7993`, ID60318). Both its numeric
bank linkage and exact original bytes are verified against MAIN. No original
symbolic name is claimed. Load this original bank record rather than drawing a
letter as an approximation of the image.

Observed frame sequence, with physical-action provenance supplied by parent:

| Original frame | Exact indicator | Observed body / header |
| --- | --- | --- |
| sms-off-entry | Aa60323 | Empty, caret[11,68,12,85); former T9 rectangle is720/720 exact background pixels |
| sms-off-first-letter | a60318 | Uppercase A ink[12,75,27,92); former T9 rectangle720/720 background |
| sms-case-one | a60318 | Same A ink; transient upper-right display obscures part of former T9 rectangle |
| sms-case-two | a60318 | Dark body ink[12,75,35,98), includes additional mark; no inferred character from this box |
| sms-case-three | Aa60323 | A ink[12,75,27,92), second-line caret[11,100,12,117); upper-right Return/paragraph display |
| sms-hash-held | Language popup | Writing language; English, Turkish, Russian, Arabic, Ukrainian, Standard abc |

This supports the observed uppercase-first-letter / lowercase-next indicator
and Aa-after-newline sequence. **Correction from later counterexample:** parent
physical2,#,2 produces `A a` on one line in `sms-two-lines.png`: first short#
is SPACE. Earlier `sms-case-three` shows a newline after repeated# separator
choices; it does not establish a universal hash-newline action. Parent associates
a1.2s hold with the language popup. The pixels alone do not prove key
duration or a universal sentence-capitalization rule. No # case-toggle or
predictive engine is established by these observations. The caret-to-caret
vertical displacement is32px in this sequence; this is not a recovered font
baseline or universal line-height declaration.

The transient Return/paragraph graphic at the upper right is still unresolved.
The optional `--search-return` probe decodes the1,900 AA bank IDs and searches
eligible unscaled images in ROI[180,28,234,60), excluding the26 unsupported old
formats. It finds sparse opaque coincidences, including a40x4 horizontal bar
(ID62145) on uniform colors, but no complete matching Return/paragraph asset
was identified. Do not treat those coincidences as the pictogram or synthesize
its artwork. Recover the firmware input-preview draw-call ID/glyph arguments
and actual source decoding to settle it. Detailed negative scope/candidates
are in ignored `sms-mode-return-search.json` in the assigned artifact directory.

### Phone/review resources, precise SMS metrics, and true Morelist

Additional bounded replay `study_phone_more_metrics.py` pins14 inputs including
the exact phone-number/SMSC/review frames, More panel, SMS glyph/caret frames,
MAIN, tables, layout and THM. `phone-more-metrics-verification.json` retains
all source table/record addresses and hashes. The phone context60185 and
numeric60314 each match in both phone-number-editor and smsc-editor captures;
review envelope60816 matches in recipient-review-settled. All five placements
total **9,346 exact opaque source pixels**, with dimensions/origins in the first
table. No original symbolic names are claimed.

All three panels use `Input2.png` at(0,64),240x226. The broad conventional alpha
model has24,753/24,755 clean pixels within9, MAE0.024722; the other two pixels
are LCD(8,282)/(231,282), max difference16. This explicitly preserves a bottom
edge mismatch instead of declaring complete composition recovered.

| Original frame | Title ink box | Body ink / caret boxes |
| --- | --- | --- |
| phone-number-editor | [52,37,188,52) | Number:[23,165,114,182); caret[21,190,22,207) |
| smsc-editor | [55,37,183,52) | Same Number:/caret boxes |
| recipient-review-settled | [56,37,183,56) | To:000[22,162,92,177) |

The glyph/caret replay asserts SMS blank caret[11,68,12,85), uppercase A
ink[12,75,27,92), and after-newline caret[11,100,12,117). The first A's complete
15x17 source-frame rectangle remains byte-identical after the newline. Thus
the observed glyph ink top is7px below the caret top, and sampled caret pitch
is32px. **Keep text placement separate from caret placement.** There is no
typed second-line glyph in the supplied frame; A at y107 after another input
would be a prediction, not a measured result. `FontE_25R` remains only the
original layout declaration. No font baseline or glyph advance is inferred.

For `sms-more-again`, exact THM has **no `Morelist_image` property**. Its body
is source `Morelist Color=0xd3cdd8` -> RGB565(213,206,222), frame
`Morelist_frame Color=0x000000`; the two clean body probes have1,344/1,344 exact
pixels. Layout declares MORELIST212x193 and MORELIST_HIGHLIGHT203x33. The actual
visible black outer bounds are[28,95,240,289): top stroke y95, left x28,
right x238..239, bottom y288. This observed height194 includes the bottom
stroke; do not silently equate declaration193 with the visible outer rectangle.
Scrollbar and submenu-arrow rendering remain separate, unrecovered details.

The Morelist highlight uses its actual property
`Morelist_highlight_image -> PopUp+AF8-HighLight.png`,203x38 source, at observed
footprint **[41,101,217,134)**,176x33. Floor-anchored nearest sampling matches
all1,221 pixels of clean right strip[180,101,217,134). An unscaled top-left crop
also matches this uniform strip, so source sampling versus clipping is not
uniquely recovered by the probe. The parent can reproduce this bounded source
fit without adding a nonexistent background bitmap or importing the Write new
popup's geometry.

Parent reports a queued LSK reached **Send inside the original Flight-only
guest**, producing `after-number-ok.png`: “Message will be sent when flight
mode is off.” This frame is pinned here; the action/Flight/local-outbox context
comes from the parent. Do not describe the overall original run as zero Send
attempts. This research study performed no input, and no Android/carrier send
was performed by it. Parent owns guest-local outbox disposal on quit.

### Visible Add symbol palette: exact source units and original images

`study_symbol_palette.py` passes with6 input pins, **49 source-backed visible
cells and12 original icon matches /3,486 exact opaque pixels**. Formal production
data is `symbol-palette-verification.json`; discovery search candidates are in
the assigned ignored artifact directory. No screenshot pixels became assets.

The exact first49 UTF16LE units at **MAIN0x45cd424c** agree with the captured
7x7 grid in `sms-symbol-palette.png`. The98 bytes have SHA256
`ebb6068627a479253ab0696b9eecaff9e83f93693509c37ee0275732a4c804ed`.
Nearby original literals are `dsp_symb.c` at0x45cd42ec and `Symbols` at0x45cd42f8.
No connected callback/reference to the49-unit range is claimed; the proof is
literal source order plus independent pixel agreement of its12 pictogram IDs.

| Visible row (zero based) | Seven exact source units, left to right |
| --- | --- |
| 0 | `. ? ! , : ; -` |
| 1 | `' " / ( ) U+EEA9 U+EEB4` |
| 2 | `U+EEAD U+EEB0 U+EEB2 U+EEB1 U+EEA5 U+EEAE U+EEA8` |
| 3 | `U+EEAF U+EEA7 U+EEAB + * =` then U+005C backslash |
| 4 | `@ & % < > #` then U+000A LF |
| 5 | U+2029 paragraph separator, `_ £ $ € ¢ ¥` |
| 6 | `§` then U+03C2 Greek final sigma, `© ® ¤ ¿ ¡` |

The paragraph-looking glyph is source **U+2029**, not a guessed U+00B6.
The cell after § is **U+03C2**, not another copyright sign. The first49 units
include37 text/control entries and12 private-use pictograms. Later source
data exists but **unobserved later rows are unqualified**; do not extend the
available native palette from that data without further capture.

Each private-use value equals the original bank ID directly:

| Source unit | Original numeric icon ID | Adjacent original ASCII association |
| --- | ---: | --- |
| U+EEA9 | 61097 | `:-)` |
| U+EEB4 | 61108 | `;-)` |
| U+EEAD | 61101 | `:-(` |
| U+EEB0 | 61104 | `:-o` |
| U+EEB2 | 61106 | `:-D` |
| U+EEB1 | 61105 | `:-P` |
| U+EEA5 | 61093 | `:@` |
| U+EEAE | 61102 | `:-S` |
| U+EEA8 | 61096 | `:$` |
| U+EEAF | 61103 | `B-)` |
| U+EEA7 | 61095 | `:'(` |
| U+EEAB | 61099 | `:-*` |

All are **25x25, unscaled**, zero wrapper offsets, with source-origin formula
`x=23+27*column`, `y=86+26*row`. Grid nominal cell origins are
`x=21+27*column`, `y=85+26*row`; observed first selected border is
**[21,85,49,113)**,28x28. Column/row pitches27/26 are independently supported
by all12 icon placements. Other selected-border positions are translations,
not separately captured states. The palette's visible black outer bounds are
[13,44,228,272). Original body color is **Popup0x6b5577 ->(106,85,115)**;
2,057 clean body pixels match exactly. It does not match Input_popup's gray.
Selected fill(131,129,131) matches Popup_highlight0x808080; selected border
(213,210,213) collides with several floor-quantized theme properties, so no
unique border-property source is claimed. Header/softkeys are Add symbol /
Insert / blank; exact title ink bounds are in JSON. Control-code display
markers and text baselines/font raster remain unrecovered.

The adjacent ASCII associations are116 exact original bytes at
**0x45cd4300..0x45cd4373**, SHA256
`970fce9ee54258bcaccd02284846c27560a569665c280d86f596da0ca5ed9398`.
They prove the original strings exist beside the PUA list. They do **not**
prove whether Insert emits the PUA unit, expands to ASCII or converts later.
Qualify insertion with an original selection plus copied/stored content or a
connected callback trace. Render palette pictograms from these actual bank
records; do not use Unicode emoji, generic smiley fonts or invented glyphs.

### Corrected short-# group and exit dialog

`study_hash_exit.py` pins the same-line `A a` counterexample and exit choices,
plus original MAIN/THM. Four further independent comparison pins cover the
fourth-choice frame and three prior candidates. Earlier first-#-means-newline
interpretation is withdrawn: parent physical2,#,2 produces **A a on one line**
in the misleadingly named `sms-two-lines.png`.

Original descriptor0x45cd57a0 contains characters pointer0x45cd602e, counts
pointer0x45cd6340 and original enum0. The12 counts are
`[6,13,10,8,5,5,8,8,6,5,5,0]`. Prefix-summing first10 gives74 units, placing
group10 at **0x45cd60c2**, length5:
**[U+0020 SPACE,U+000A LF,U+2029 PARAGRAPH SEPARATOR,U+0023 #,U+002A *]**.
Its complete10 bytes are `20000a00292023002a00`. Descriptor0x45cd57c0 has enum1,
characters0x45cd6974, counts0x45cd69e8:
`[2,13,5,5,6,4,5,4,5,5,3,0]`. Prefix54 gives **0x45cd69e0**, length3:
**[SPACE,LF,U+2029]**, six bytes `20000a002920`. JSON preserves complete
32-byte descriptor fields and all range hashes. These are source table
descriptors, without a proven enum-to-current-English mapping or connected
physical-key callback. Do not select the5-entry group merely by assuming enum0
means the captured English setting.

The parent's four consecutive physical# capture `hash-fourth-choice.png`
shows the SPACE candidate selected with Return/paragraph alternatives. Its
entire **46x24 preview[184,32,230,56) is byte-identical** to `sms-case-one.png`,
and differs from both case-two and case-three. Given the parent's physical
sequence, this supports **3-choice wrap in this captured setting**, while the
5-entry source group remains independently documented. No timeout or hold
duration comes from `StringInputInfo`'s language TTL.

The exit choices use **PopUp.png unscaled214x234 at(13,41)**. Exact probes:
3,050 body pixels and4,000 upper content-band pixels. An unconditional title
image overlay would replace those upper body pixels and is unsupported here.
Header ink rows are[28,67,209,84) and[101,96,139,113), displaying “You are about
to / exit”. Choices have31px pitch, measured ink boxes:
Save message[19,183,165,205), Don't save[20,214,131,231),
Continue writing[20,245,199,267). Highlight is original
PopUp+AF8-HighLight at[27,176,203,209),176x33; floor sampling/crop matches all
759 clean strip pixels. Softkeys Select / blank. Ink boxes do not prove
baselines. The outer dimming/alpha behavior remains a separate qualification.

### Rendering boundaries

Load the exact numeric bank records through the existing verified original
resource API; all needed records are already bundled. Keep source dimensions,
transparent padding and zero wrapper offsets. Do not substitute menu-sized
icons, draw Aa/T9 as text, or use system icons. Check the existing renderer's
icon channel conversion before adding another conversion.

Keep small-editor and SMS profiles separate. The preceding audit establishes
`Input2` at (0,64) for the three sampled small editors; this study adds their
original pictograms. SMS uses `Input1` at (0,28) and different info positions.
Add popup images through their actual THM member/property links, preserving the
documented best-fit sampling and its unresolved edge differences.

`StringInput`'s `FontE_25R` is an XML declaration. Neither that identifier nor
the observed ink/caret boxes proves Android font size, baseline, advances,
glyph raster, or original font selection. Those remain independent work.

## Reproduce / actual validation

Use the already installed document Python/Pillow/NumPy runtime, located with
`codex-local-runtime/scripts/locate_runtime.py`. No installation is needed.
From the project root, substitute its returned Python executable:

```powershell
& '<document-python>' -B android-launcher/fidelity/editor-firmware-study/verify_study.py
& '<document-python>' -B android-launcher/fidelity/editor-firmware-study/study_popup.py
& '<document-python>' -B android-launcher/fidelity/editor-firmware-study/study_sms.py
& '<document-python>' -B android-launcher/fidelity/editor-firmware-study/study_sms_modes.py
& '<document-python>' -B android-launcher/fidelity/editor-firmware-study/study_phone_more_metrics.py
& '<document-python>' -B android-launcher/fidelity/editor-firmware-study/study_symbol_palette.py
& '<document-python>' -B android-launcher/fidelity/editor-firmware-study/study_hash_exit.py
```

All seven replay scripts passed. Main replay: **15 frozen input hashes,
1,926 bundled records checked byte-for-byte against original MAIN, original
ID/offset/symbol tables revalidated, 14 placements / 12,488 exact opaque pixels**
(includes explicitly documented duplicate popup candidates). Popup replay pins
both independent captures and THM, checks body and best-fit transform bounds.
SMS replay pins its settled frame, THM and icon records and checks measured
status icons, caret and full panel model. They write only verification JSON
beside themselves. `--freeze` refuses existing pins and is solely an explicit
first-input setup operation; never use it to bypass a changed-input failure.
The additional SMS-mode replay has11 separate frozen inputs, five clean panel
checks, five exact600px indicator matches (3,000px), and direct MAIN record/
bank-index/original-symbol-table checks. It pins the held-# language-popup frame
without pretending that image matching verifies the parent's physical inputs.

`search_bank.py` is the reproducible discovery scan; its JSON is in
`artifacts/android-launcher/editor-firmware-study-01/`. It verifies record hashes,
decodes 1,900 original AA records, then scans eligible unscaled dimensions in
the declared bounded ROIs, sampling opaque pixels before ranking full opaque
masks. The first 26 bank IDs 58689..58714 have an unsupported older format and
are explicitly outside decoded-image search scope; their raw bytes are still
validated against MAIN. Search scope is not every firmware resource, every
screen position, every transform or a uniqueness proof. `inspect_alpha.py` is
an exploratory stdout probe, not the authoritative replay.

No Android UI, app build, integrated Java behavior, physical handset, whole
screen fidelity or current live guest state was validated here. Parent owns
integration, screenshots, memory capture and broader qualification.
