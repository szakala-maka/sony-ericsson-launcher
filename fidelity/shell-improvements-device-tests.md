# Shell improvements device runner

`dev.k770.nativeui.ShellImprovementsDeviceTest` is a dependency-free platform
`Instrumentation` runner (Java 8, minimum API 26). It uses the actual launcher
Activity, original resources, routing and native LCD compositor. No AndroidX or
JUnit dependency is required.

After the parent builds and installs both APKs, invoke the registered runner:

```powershell
adb -s <serial> shell am instrument -w dev.k770.launcher.test/dev.k770.nativeui.ShellImprovementsDeviceTest
```

Success means `failures=0`, a `PASS` stream and instrumentation result code `-1`
(`Activity.RESULT_OK`). A failure returns `0` (`Activity.RESULT_CANCELED`) and
the failing group/stack trace. The runner continues independent groups so its
cleanup and environment checks still run after an assertion.

## Coverage

- Pure editor: complete supplementary Unicode insertion/movement/deletion,
  UTF16 capacity, invalid surrogate/control codepoint rejection, restored cursor
  bounds and mid-pair snapping, existing case/`#`/numeric/multi-tap/held-digit
  behavior, preferred codepoint column across short hard rows, renderer-supplied
  soft rows, shared-offset end affinity, viewport following and Bundle state.
- Actual RGB565 raster: generic Input1 caret; Input2 Note caret at x21,
  y158..174; labeled Input2 caret at x21, y190..206 and Name baseline182 with
  original StringInputFont size25 (observed Name ink `[23,165,89,182)`).
  Repeated/leading/trailing spaces and supplementary glyphs retain their source
  positions. Long editor row offsets preserve whitespace and codepoint
  boundaries; drawing, moving and restoring follow the cursor viewport.
- Shared chrome: `Title_text` menu title and separate `Desktop_title_text`
  desktop title against font/color references on RGB565; common-list highlight
  y64, pitch31, height32, including scrolled selection. Actual original Messaging
  inline list icons are compared with opaque original icon bytes at x4 and the
  corresponding recovered row positions.
- Message settings: all five exact original entry IDs route, draw and restore;
  delivery reports and message alerts toggle locally; service-centre and
  voicemail number editors restore, save local overrides and cancel edits.
- SMS composition: actual type chooser over the original Messaging menu,
  body-first text-message entry, six observed T9-off More rows, Continue to
  Send-to with Contacts default focus, manually entered fixture number and
  explicit Send review. Select/Call and save/restore cannot send; the runner
  never presses the review's Send softkey. External recipient/body prefill opens
  the body without sending. The observed English multi-tap sentence-case profile
  and `hashSeparators` group are opt-in; generic input and numeric `#` remain
  literal. Short `#` starts SPACE, immediate repeated presses cycle LF/U+2029;
  held-key repeats add nothing. Both hard separators restore sentence case.
  Flags persist in Bundle state; transient pending multi-tap is committed on
  restore. The implementation's 900ms cycle window is an Android adaptation,
  not recovered firmware timing. Body Back opens the three-choice exit dialog
  with Save selected; opening and restoring it must preserve the draft and
  selection without committing, discarding or sending. Back cancels safely.
- SMS raster: original unscaled Input1 at (0,28), no title, original uppercase
  mode icon 60323 / lowercase mode icon 60318 at (138,32), blank caret at
  x11/y68..84, measured text origin x12/baseline92 with 25px Android font, row
  pitch32 and 17px caret ending seven pixels above baseline. Caret origin remains
  x11 plus prefix advance, independently of the glyph's one-pixel text inset.
  Explicit synthetic `A\nA`
  checks multiline geometry; it does not prove that a short physical `#` enters
  a newline. Firmware `2 # 2` instead produces `A a` on one line. The More panel
  checks its frame (28,95)..(240,289) and floor-sampled 176x33 highlight at x41,
  y101+row*31. The actual review card checks original Input2 and envelope60816
  at (10,80). Raster assertion failures are recorded independently so synthetic
  PNG exports and safe navigation can continue for parent diagnosis. Actual
  chooser and body More empty-RSK regions must match original navigation art,
  proving backdrop Back/More labels were erased before drawing popup softkeys.
- Original symbol palette: 7x7/49-cell contract, 37 literal text values and 12
  original PUA icons with no invented transport text. The independent host
  verifier owns complete MAIN-table equality; the device runner checks module
  opening, cancel, literal first-period insertion, literal Unicode capacity,
  and PUA rejection preserving body, recipient and local journal. All 12 icon
  cells compare opaque original bank pixels at (23+27*column,86+26*row) in the
  actual composed palette. Restoring an unavailable-PUA notice returns to the
  focused palette without inserting anything.
- Profiles: exact `SelectProfile_Id`, original seven names/order, review before
  Apply, local rename with supplementary Unicode, committed local catalog reload,
  selection restoration and safe root restoration without replaying actions.
- Music: Tracks/Artists/Albums/Playlists/Now playing menu order; passive Now
  playing open/save/restore; create and persist an empty local playlist; safe
  playlist-list restoration. Passive binding rejects `BIND_AUTO_CREATE`; if the
  playback service was initially stopped it must remain stopped. If already
  running, it is preserved and may be passively bound without playback commands.

## Fixture isolation and cleanup

The runner accepts the device's existing SMS/dialer roles and permission grants;
it never revokes or requests them. A blocking outgoing Activity monitor stays
installed through Activity destruction. Any unexpected outgoing Activity,
permission or role intent fails the final boundary check.

Only messages, media and profiles are replaced in the Activity's module registry,
using production implementations with a test-only Activity/context and unique
app-owned preference names. Existing module instances are destroyed before
replacement. The fixture starts with a new namespace rather than clearing any
personal state. Original `sony_messages` and `sony-native-music-v1` preferences
are snapshotted for an unchanged-state assertion; they are never restored over
concurrent real changes or cleared. Profiles use the existing package-private
store/device seam, a temporary catalog and an injected read-only baseline; any
device setter fails immediately.

The Activity is finished and destroyed before fixture cleanup. Media/profile
serial executors must terminate, and the main queue drains before unique test
preferences and the confined temporary directory are removed. Cleanup verifies
canonical paths remain inside that directory. Default phone/SMS roles and all
declared permission grants are checked against the initial snapshot.

## Validation and limits

Standalone compilation of the extended runner passed on 2026-12-12 with JDK17
`javac -encoding UTF-8 -source 8 -target 8 -Xlint:all`, Android35 `android.jar` and
the parent's updated production classes in
`artifacts/android-launcher/native-shell/intermediates/javac/debug/compileDebugJavaWithJavac/classes`.
Only the expected Java8 bootstrap-classpath warning was emitted. This compile
preceded the composed-reference correction below. Gradle, APK installation and
device execution belong to the parent integration task.

The parent's `artifacts/android-launcher/device/shell-improvements-firmware-final.txt`
receipt reported 520 passing checks and five failing composed SMS/review raster
groups. The fixture rendered its reference directly into RGB565, while the actual
compositor draws into ARGB8888 and then applies integer RGB565 floor expansion.
Read-only inspection verified Input1(1,0) and Input2(0,0) are transparent;
Background(1,28) is `FFCED1F2`, whose final floor conversion is the exported
`FFCDD2F6`; Background(0,64) is `FF655F74`, whose conversion is the exported
`FF625D73`. The fixture now uses ARGB8888 plus that final conversion only for
whole composed SMS/review references. The existing direct primitive RGB565
checks remain unchanged. A new parent build/device receipt is required before
claiming these corrected references pass. The parent's subsequent
`artifacts/android-launcher/device/shell-improvements-raster-final.txt` receipt
reported PASS528/0. References were then updated for the measured SMS glyph
x12/baseline92 and Name size25 changes, and blank popup-RSK checks were added;
the updated runner passed 527 checks with zero failing groups on API 36.
See artifacts/android-launcher/device/api36-ShellImprovementsDeviceTest.txt.

This runner deliberately does not press Apply, send calls/SMS, change SIM/carrier
settings, enroll access/roles, mutate MediaStore, record, or play a real playlist.
Profile system integration is represented by an injected read-only device; the
test is evidence of native local workflows, not successful Android Apply.
Tracks/Artists/Albums are not selected when that could request a media grant.
The tested playlist is empty and app-private. Existing playback is not stopped.
The runner checks module Bundle save/restore and profile cold catalog reload;
it does not recreate the framework Activity with fixture module registration.
Original art geometry and Android raster consistency do not establish physical
handset font, color, timing or complete firmware input-options fidelity.

## Synthetic UI exports

The runner retains only these named 240x320 composed PNGs under the target app's
`files/fidelity-improvements-04/` directory, and returns their absolute device
paths in the `screenshots` result list:

| File | Synthetic state |
| --- | --- |
| `chooser.png` | Write-new type chooser over original Messaging menu |
| `blankSMS.png` | Empty text-message body |
| `bodyA.png` | First physical multi-tap `2` produces `A` |
| `bodyAnewlineA.png` | Explicit `A\nA` body to inspect multiline geometry |
| `bodyMore.png` | Body More overlay with six observed T9-off rows |
| `numeric-more.png` | Copy all, Paste and Contacts look-up on a fixture number |
| `review-more.png` | Review actions with no Send selected |
| `phone-jump.png` | Temporary E indicator and synthetic mobile row |
| `phone-default.png` | Two in-memory numbers and the local default picker |
| `phone-share.png` | Send contact before opening a recipient-free draft |
| `review.png` | Typed fixture recipient `5550100`; Send never pressed |
| `smallnote.png` | Blank unsaved isolated Note editor |
| `contact-name.png` | Blank unsaved new contact-name editor, when no live call |
| `symbolPalette.png` | Actual Add-symbol palette with period focused |
| `fontProbe.png` | Caret-free original regular-font `A` at sizes22–26 |

These are diagnostic exports for parent comparison against original asset,
caret and letter ROIs; they are not a claim of pixel equivalence with firmware.
Only synthetic draft content is rendered. The Note/contact modules restore new,
unsaved editor state without resuming alarms, asking for contact permissions,
reading an existing contact identity or saving to a provider. The contact export
is skipped if a live call would replace the editor. Exports intentionally survive
fixture cleanup; the temporary stores and uniquely named preferences do not.
The explicit SonyUi backdrop dependency supplies the real host menu while the
fixture Activity keeps all local state isolated.

`fontProbe.png` is a diagnostic drawing rather than a product screen. It uses
the original regular typeface and `Input_text` color over the native input art,
with no caret, status or labels. Five `A` glyphs start at x11: sizes22/23/24/25/26
have baselines70/110/150/190/230 respectively. The stream records each size's
advance and font bounds. The probe composes in ARGB8888 and receives the same
final integer RGB565 floor conversion as the native compositor before PNG
encoding. Parent comparison against original `A` ink `[12,75,27,92)` can measure
size, alignment and antialias differences without caret interference. The probe
does not select a winning size or claim an exact firmware font match.

Symbol palette source equality and opaque icon placement do not prove the whole
palette is exact. LF and U+2029 cells deliberately remain visually blank until
their original display-glyph mapping is recovered; their literal data is
retained. PUA selection shows an unavailable notice and never inserts private
characters into a transport message. Later pages and unsupported emoticon
transport conversions are not invented.
