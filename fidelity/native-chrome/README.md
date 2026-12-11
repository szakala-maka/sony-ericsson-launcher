# Original native screen chrome

`NativeChrome.java` draws over the parent's original 240x320 background and owns
only the status row (`y=0..28`) and softkey text (`y=290..320`). Optional
`drawTitle` is a desktop-title helper using the recovered WFX header geometry.
It uses no Android widgets, emulator runtime, replacement font, generated icon,
hand-drawn battery, or synthesized battery fill.

## Integration API

```java
NativeChrome chrome = new NativeChrome(context, artwork); // throws IOException
chrome.drawStatus(canvas, standby, System.currentTimeMillis());
chrome.drawSoftkeys(canvas, chrome.text("Calls"), null, chrome.text("Menu"));
chrome.drawTitle(canvas, artwork.resources.text(originalTitleSymbol));
```

`drawSoftkeys` and `drawTitle` accept **already decoded** strings. `text(String)`
and the alias `originalText(String)` find an exact, case-sensitive text value
among all 8,898 original English LNG slots and return that original slot's
decoded string. There is no English replacement dictionary, trimming, aliasing,
capitalization repair or punctuation repair. Missing text throws
`FileNotFoundException`/`IOException`. Duplicate identical strings use the lowest
original slot; this does not assert a semantic original symbol for that slot.
Calls ->2164, Menu ->2223, Select ->2270, More ->2232 are the first exact matches;
all duplicate slot IDs are retained in `verification.json`.

Required shared dependencies are `NativeArtwork.resources`, `.regular`, `.bold`,
`.color(String)`, `OriginalResources.language()`, `.textSlot(int)` and `.icon(int)`.
All 19 numeric icon IDs below must be in the parent's original resource pack.
Construction fails if an original is absent or has changed dimensions/offsets;
there is no replacement artwork. Call on the UI thread after drawing the
background; no receiver registration or explicit close lifecycle is needed.

## Exact original assets and geometry

Original MAIN SHA256:
`86ff41bfca28fdee6ae1289341cdd5681fbfcf6df7844e507cd1617327013f52`.
The source pack is `artifacts/android-launcher/resource-linker/linked-v2/`.
The bank is original `ICON_16BIT_V2` at `0x458f4fe4`; its original name-hash
descriptor is `0x458bc36c`, table `0x458b84c4` with 2,005 records. Every used ID
has been verified directly against its original eight-byte hash/ID table record
and its exact MAIN image record. `verification.json` records addresses, hashes,
original dimensions and table hashes for all 19 IDs.

| Original IDs | Original art | Draw origin / size |
| --- | --- | --- |
| 58772 | Empty battery | (200,2), 39x24 |
| 58773 | Red low battery | (200,2), 39x24 |
| 58775 | Yellow battery | (200,2), 39x24 |
| 58776..58782 | Increasing original green fill graphics | (200,2), 39x24 |
| 58774 | Full green battery | (200,2), 39x24 |
| 58771 | Original lightning/charging graphic | (200,2), 39x24 |
| 58807..58812 | Plain signal graphics, zero through five bars | (1,2), 29x24 |
| 60171 | Original radio-prohibited graphic, with zero bars | (1,2), 29x24 |

Literal status symbol names have **not** been recovered. Do not invent names or
claim that a guessed string hashing to a table entry establishes its original
name. Numeric IDs, original table entries, image bytes, and observed placement
are proved independently. The decoded original inspection sheet
`status-bank-sheet.png` shows these assets and neighboring signal variants;
its tiny numeric labels are inspection annotations and never enter Android.

Original `layout.xml` `StatusRow` declares Height28, FontE_16B and clock rectangle
`[114,195,7,23]` (x1,x2,y1,y2). Its sixth-through-tenth icon records include the
signal rectangle `[1,30,2,26]` and battery/charging rectangles `[200,239,2,26]`.
The original SoftKeys declaration supplies YPos290, Height30, TopOffset2; its
layout1 variant supplies FontE_24R (default declaration is FontE_25R).

The original full-battery graphic58774 has 666 opaque pixels. Radio graphic60171
has300; zero-bars58807 shares130 of its opaque pixels and is consequently only a
partial match for the flight-mode frame. The full60171 composite is used.
All966 opaque pixels match within8 channel levels in each of three independent
source frames: standby0006, menu0007 and settings0008, 2,898 checks total.
No partial-alpha equivalence is claimed. Fixed positions were subsequently
checked against the original XML rather than inferred solely from frame pixels.

As already established for the desktop bank, the development original LCD oracle
requires red/blue reversal relative to decoded RGBA records. Chrome makes this
icon-only reversal explicit. Theme colors retain standard original RGB.
Physical-handset color interpretation remains unqualified. Chrome's numeric
bitmap cache uses this measured interpretation independently of any later
`NativeArtwork.setOracleIconChannels` call.

## Android state adaptations and unresolved fidelity

Battery reads the actual sticky `ACTION_BATTERY_CHANGED` snapshot and its scale.
The Android percentage selects the nearest decile among the original assets,
in order `58772,58773,58775,58776..58782,58774`. These Android percentage
thresholds are an adaptation; the original firmware threshold/state policy is
not recovered. The bolt appears only for Android `BATTERY_STATUS_CHARGING`.
Its placement agrees with the distinct overlapping XML battery/charge fields,
but the original charging animation and overlay state policy remain unproved.
An unavailable/absent battery displays `?` instead of a fabricated charge state.

Only actual `Settings.Global.AIRPLANE_MODE_ON` enables60171. Otherwise API28+
`TelephonyManager.getSignalStrength()` supplies Android0..4 and selects original
0..5 bars by rounding `level*5/4`; this yields0,1,3,4,5. That mapping is explicitly
an Android adaptation. It does not claim original RSSI thresholds, radio type,
roaming state, or original GPRS/EDGE overlays. API26/27 or unavailable/denied
signal reads use actual Android active-network transport text instead. That
text (`Wi-Fi`, `VPN`, `Mobile`, `Ethernet`, `Connected`, `Offline`, or unavailable
`?`) is an adaptation and never goes through the original English resolver.
`Offline` means no active Android network and does not assert no cellular voice
service. `ACCESS_NETWORK_STATE` enables transport reporting; phone-state access
may be denied, and this class never asks for permissions or invents a reading.
Status snapshots refresh at most once per second using monotonic Android time.
No Android service-state/device behavior was tested by this worker.

The actual original regular and bold TTFs are used, with hashes and sfnt hhea
metrics in `verification.json`. Theme properties are exactly
`Softkey_text_left`, `Softkey_text_right`, `Statusbar_clock`, and
`Desktop_title_text`. Center-softkey text reuses the original left color because
this theme has no center declaration; center alignment is a host helper policy.
The caller supplies original softkey/background artwork; chrome adds no strip,
shadow, pressed state, frame or gradient.

Nominal draw choices are regular24 softkeys at baseline314 and edge anchors2/238,
bold16 status clock at baseline20/right edge195, and regular22 desktop title at
baseline51/center120. The desktop's source font descriptor E_22R and header36
come from `OriginalDesktopGeometry`. Android/Skia anti-aliasing is enabled,
subpixel text is disabled, optional kerning/ligatures are disabled. Original
font-descriptor-to-em mapping, baselines, hinting, glyph advance/raster behavior,
softkey center/collision policy, and title raster alignment remain **unproved**.
These are explicit integration choices, not a pixel-identical typography claim.
The small clock is hidden on standby (the body owns its original large clock).
It uses the supplied wall-clock time with Android's24-hour preference;12-hour
mode omits AM/PM to keep the original small clock rectangle.

## Verification

From the project root, no installs:

```powershell
.venv/Scripts/python.exe -B android-launcher/fidelity/native-chrome/verify_chrome.py
.venv/Scripts/python.exe -B android-launcher/fidelity/native-chrome/inspect_chrome.py --sheet
```

The optional longer `inspect_chrome.py` scan compares small zlib/RGBA bank icons
against the top row, including both channel orders, to preserve discovery
evidence. It does not claim an exhaustive PNG-format image search. It writes
only this directory and does not launch a guest or touch original inputs.

API35 Java8 compilation, using the existing JDK and Android SDK, passed:

```powershell
javac -source 8 -target 8 -Xlint:all `
  -cp "$env:LOCALAPPDATA/Android/Sdk/platforms/android-35/android.jar" `
  -sourcepath android-launcher/native-shell/src/main/java `
  -d android-launcher/fidelity/native-chrome/compile `
  android-launcher/native-shell/src/main/java/dev/k770/nativeui/NativeChrome.java
```

Only the existing Java8 bootstrap warning and the shared NativeArtwork Movie
deprecation warning appeared. Original-resource verification passed19 assets,
three source frames,2,898 opaque pixel checks, layout rectangles and English
slot checks. No full APK build, device interaction, Android runtime validation,
memory edit, manifest edit or original-source mutation was performed here.
