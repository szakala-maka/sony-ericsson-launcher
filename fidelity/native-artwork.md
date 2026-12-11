# Native original artwork adapter

`NativeArtwork` uses the actual bundled VanillaGlow theme,
`sony/custom/Theme_Sony Ericsson_6024.1.thm` (SHA256
`759cf1a913209efead410c931f3f8c4c907926ce392b1b0e2a5186d111c84a2a`).
`OriginalTheme` reads the original TAR/XML; `OriginalResources` resolves original
symbol tables and verified icon records; `OriginalIcon`, `OriginalPng`, and the
pure Java `OriginalGif` decode original pixels. Missing resources, changed required bindings, unsupported image
formats, or missing fonts fail with `IOException`, without replacement artwork.

| Original property | Original member | Native dimensions |
| --- | --- | --- |
| `Background_image` | `navigation.png` | 240x320 |
| `Desktop_image` | `standby.png` | 240x320 |
| `Standby_image` | `standby+AF8-animation.gif` | 240x320 |
| `Desktop_higlight_image` | `2gif+AF8-36.png` | 91x69 |

The original `higlight` spelling is intentional. Theme PNG samples and colors use
standard RGB, without implicit gamma/profile conversion. No source bytes change.
All bitmaps use `DENSITY_NONE`; drawing disables filtering, dithering and antialiasing
and preserves native coordinates. The caller controls final screen scaling.

The exposed `regular` and `bold` typefaces load the actual
`Sans-Serif_Europe_Reg.ttf` and `Sans-Serif_Europe_Bd.ttf`. Typeface.Builder has no
system-font fallback. The adapter does not invent text sizes or baselines; the
renderer must apply the recovered original E22 title metrics.

## API and ownership

```java
NativeArtwork(Context context) throws IOException;
public final OriginalResources resources;
public final OriginalTheme theme;
public final Typeface regular, bold;
Bitmap background(boolean standby, int timeMs);
void drawBackground(Canvas canvas, boolean standby, long elapsedMs);
Bitmap icon(String originalSymbol) throws IOException;
Bitmap themeImage(String property) throws IOException;
int color(String property) throws IOException;
void setOracleIconChannels(boolean enabled);
Bitmap indexedFrame(int index);
int standbyFrameCount();
```

Use the adapter on the UI thread. `standby=true` selects the original animated
`Standby_image`; `standby=false` selects `Desktop_image` for the main-menu desktop.
Use `themeImage("Background_image")` for navigation screens. Background resources
are checked during construction, so background rendering has no checked exception.

`drawBackground` is preferred. `OriginalGif` decodes all original GIF frames using
bounded LZW, global/local palettes, interlacing, transparent indices, frame
rectangles, and disposal 0/1 (retain), 2 (background), and 3 (restore). Frames are
composed at their original offsets into the full logical screen. The actual
resource contains 51 frames, all with encoded delay zero and disposal 1; image
rectangles vary in height and vertical offset, including 240x319 rectangles on the
240x320 logical screen. The bottom row is composed exactly, rather than stretching
partial-height rectangles to fill the screen.

**Playback timing is an assumption:** `ZERO_DELAY_FRAME_MS=50` supplies 20 fps
only for frames whose original delay is zero. Nonzero delays are honored unchanged,
and the original metadata always retains zero. The actual resource has a Netscape
infinite-loop extension; the resulting assumed cycle lasts 2550 ms. This timing is
not established handset behavior. Negative elapsed times select the first frame.
`indexedFrame(0..50)` bypasses timing for exact original-frame comparisons;
`standbyFrameCount()` reports 51. The caller schedules redraws; there are no timers.

One reusable bitmap and pixel buffer serve background and indexed rendering,
without per-frame allocation or Android Movie behavior. GIF parsing caps input at
16 MiB, logical screens at 4096 per side/4 Mi pixels, frames at 256, and total
composed frame pixels at 16 Mi (64 MiB of sample arrays). It rejects malformed
LZW, truncated blocks, palette errors, out-of-bounds rectangles, reserved disposal,
and unsupported rendering extensions. Frame controls retain raw delay, disposal,
transparency, offsets, interlace, and user-input flag; user-input waiting is not
implemented by the playback scheduler (the actual resource never requests it).

`background` returns the cached desktop or the reused standby frame. A later
standby render changes that same bitmap: copy it when a stable snapshot is needed.
`themeImage` caches by original member; GIF properties return a separate first-frame
bitmap. Callers must not mutate or recycle cached bitmaps. Icon offsets remain
available through `resources.icon(symbol).xOffset/yOffset`; this adapter does not
apply offsets to the bitmap's pixel data.

## Icon channel qualification

`setOracleIconChannels(true)` is the default. It explicitly swaps only red and
blue in a copy of each decoded icon's ARGB samples, preserving alpha and green.
This matches the development original-LCD oracle interpretation supplied for this
task. It does not establish physical handset color fidelity. Set it to `false`
for the decoder's standard RGB interpretation during handset comparison. Switching
mode invalidates the icon cache; previously returned bitmaps stay valid. Theme
images, GIFs, theme colors, original decoders, and packaged bytes are unaffected.

## Validation

Android 35 API compilation **PASS** (2026-12-11), compiling NativeArtwork and its
source dependencies with the existing JDK 17 compiler:

```powershell
javac -encoding UTF-8 --release 8 -Xlint:all -cp C:/Users/Admin/AppData/Local/Android/Sdk/platforms/android-35/android.jar -sourcepath android-launcher/native-shell/src/main/java -d <temporary-output> android-launcher/native-shell/src/main/java/dev/k770/nativeui/NativeArtwork.java
```

The integrated NativeArtwork/OriginalGif compile passes without warnings. The
earlier Movie implementation compiled but failed device initialization: Android
Movie reported zero duration for the all-zero-delay original GIF. It has been
replaced with the explicit decoder and qualified timing policy above.

```powershell
python android-launcher/fidelity/verify_gif.py C:/Users/Admin/SonyEricssonEmulator
```

**PASS 230 GIF checks.** All 51 composed ARGB arrays (3,916,800 pixels) match the
pre-existing independent decoded PNGs under
`artifacts/android-launcher/fidelity-customization/decoded/containers/tpa/preset/custom/Theme_Sony Ericsson_6024.1.thm/standby+AF8-animation.gif/`.
Comparisons cover every pixel including row 319, zero-delay metadata, disposal 1,
and indexed scheduling. Synthetic checks additionally cover disposal 2/3,
rectangle offsets, transparent initial/preserved pixels, local palettes,
interlacing, original nonzero delays, loop controls, immutable samples, and
malformed/truncated input. Tests use temporary output and leave original evidence
and packaged bytes unchanged.

This verifies Java/API compilation, not a full APK or device render. Device
animation, font rasterization, and physical handset color fidelity require
separate runtime qualification.
