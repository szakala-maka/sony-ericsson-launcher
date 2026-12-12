# Shared UI corrections, v0.4.0

The original-frame evidence and reproducible measurements are in
[interactive-layout-audit](interactive-layout-audit/README.md). These changes
correct specific differences; they do not establish complete visual fidelity.

Nested application/menu titles now use the original `Title_text` color. The
desktop grid retains `Desktop_title_text`. `NativeChrome.drawMenuTitle` selects
the nested color explicitly; shared SonyUi titles and Settings tab titles use
that path.

The common single-line list starts at y64 with a 31-pixel row pitch and a
32-pixel selector. Original menu icons use the 33-pixel icon slot, placing the
measured 25-pixel icons at x4/y68 + 31 times the row. Touch mapping uses the same
pitch. Original Messaging and Organizer captures support these values. Applying
the profile to other common single-line lists is an adaptation; multiline and
Settings-tab layouts have separate metrics. Selector edge/alpha composition,
scrollbar rendering, original fonts/baselines and all list variants remain open.

Notes, contact-name editing and alarm-text editing now opt into the original
`Input_small_image` (`Input2.png`) unscaled at (0,64). A blank Note uses the
measured one-pixel caret at (21,158), height17. Contact names include `Name:` and
start editing at the measured caret origin (21,190). Alarm text uses the same
field-label arrangement; its original capture does not establish a visible
caret. Label baselines and subsequent text rows are current Android rendering
choices, not recovered font metrics. Original context pictograms now use exact
bank IDs60206/60214/60180 at(10,80), with source-backed Aa/lower-a indicators for
the supported sentence-case mode. Prediction remains unavailable; the native
multi-tap state does not show a false T9 indicator. Current small-editor
Save/Cancel and Next/Cancel actions remain functional adaptations. Other generic
editors retain their prior input-art profile pending screen-specific evidence.

## Original SMS workflow and screen study

The running firmware study and direct MAIN/theme/table/pixel replays are in
[editor-firmware-study](editor-firmware-study/README.md). Original development
run05 closed normally with unchanged source flash. It is the existing offline
compatibility oracle, not physical-handset or unmodified-boot acceptance.

Write new now opens the original four-choice popup. The supported SMS flow is
body first, Send to, Phone number, then a separate Send message review. Only
the fresh left softkey labelled Send dispatches from a displayed review.
External prefills remain editable and never send automatically. The generic
five-action composer has been removed. Back uses the captured Save message /
Don't save / Continue writing dialog; save/discard require explicit selection.

The full SMS panel is original Input1, unscaled at(0,28), clipped above y290.
Its blank caret is(11,68),1x17; sampled newline caret displacement is32 pixels.
There is no page title. Original mode IDs60323/60318 are at(138,32); T9 is absent
in the supported native T9-Off state. Font25 and the current text baseline are
Android rendering choices compared against the observed A ink box, not proof
that the firmware font engine was ported. An actual caret-free Android font
probe supported size25/x12/baseline92; it improves alignment while retaining
raster-edge differences. Caret origin stays x11/y68. Small field labels use
size25 at baseline182 following the original Name: ink box and StringInput
font declaration; complete font metrics remain unproved.

The Write-new popup uses original PopUp.png at(13,41), original numeric icon
records and measured title/highlight transforms. The editor More side panel
uses the original theme color/frame and highlight; no Morelist background
image exists in the source theme. Phone-number and Send-message review use
original small input art and contexts60185/60816. All numeric identities retain
source-table/address/hash evidence; aliases are documented without inventing
unrecovered symbol names.

The first visible7x7 symbol page preserves the49 original UTF16 values and12
original pictogram records. Thirty-seven literal entries insert at the caret.
Private pictogram insertion is guarded until the original transport conversion
is established; adjacent ASCII associations alone do not prove callback behavior.
Later pages and the visible LF/paragraph cell glyph mapping remain unfinished.

Physical # in this observed English T9-Off profile first inserts SPACE, with
repeated presses cycling LF/paragraph. The earlier parent interpretation of
first-press newline was disproved by original A a and corrected. Native900ms
multi-tap timing is not recovered handset timing; held-# language selection,
predictive text and additional writing options remain unfinished.

The shared physical editor also fixes Android implementation defects:

- Wrapped rows preserve source offsets and whitespace. Up/Down keep the preferred
  code-point column across short/long rows, including shared soft-wrap endpoints.
- The viewport follows the caret instead of always drawing the final eight rows.
  The caret is a one-pixel rectangle rather than an inserted `|` glyph.
- Supplementary characters cannot exceed a UTF-16 input limit, masquerade as a
  keypad digit through truncation, or be split by deletion/navigation. Invalid
  surrogate input is rejected; restored cursors inside a pair snap left.
- Contact-name/number Up/Down reaches the editor instead of scrolling an unrelated
  phone status field. Multi-tap timing and literal symbol input are preserved.

Editor behavior is a tested native implementation choice. Original Up/Down,
prediction, case/mode cycling and blink timing are not established by the blank
reference frames. Device regression outcomes belong in
[native-validation](../docs/native-validation.md).
