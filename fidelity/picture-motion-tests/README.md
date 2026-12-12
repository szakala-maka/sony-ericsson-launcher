# Picture grid and viewer checks

Run from the repository root with JDK 17 and the Android API 35 SDK.

```powershell
$ui = 'android-launcher/native-shell/src/main/java/dev/k770/nativeui'
$test = 'android-launcher/fidelity/picture-motion-tests'
$out = New-Item -ItemType Directory -Path (Join-Path ([IO.Path]::GetTempPath()) ([guid]::NewGuid().ToString()))
javac --release 8 -encoding UTF-8 -Xlint:all -d $out "$ui/OriginalPng.java" "$ui/OriginalIcon.java" "$ui/files/PictureMotion.java" "$test/PictureMotionTest.java" "$test/PictureArtworkTest.java"
java -cp $out dev.k770.nativeui.files.PictureMotionTest
java -cp $out dev.k770.nativeui.files.PictureArtworkTest
javac -source 8 -target 8 -encoding UTF-8 -classpath "$env:ANDROID_HOME/platforms/android-35/android.jar" -sourcepath android-launcher/native-shell/src/main/java -d $out "$ui/files/PictureCanvas.java" "$ui/files/SonyFilesApp.java"
```

The local run passed 21 motion checks, 2,072 icon samples across ten placements and API 35 compilation. Javac warned about the source 8 bootstrap class path. The artwork check reads the packaged ICN files via OriginalIcon and compares pixels with alpha at least 250 against the original LCD, allowing eight units per channel. Only the host test reads captures. It checks bank assets and expected coordinates independently of Canvas. It does not measure rendered Android output.

## Capture evidence

- `artifacts/native-offline-files/second/05-stock-pictures.png` shows the heading and phone icons. Bank 60014 at (2,62) matches all 236 opaque samples. The prior 59952 is a different size.
- `artifacts/native-offline-exhaustive/files-deep-a` steps 023 and 100 show the second row at y=167 and a folder at (95,121). Steps 031, 032 and 037 show the white outlined text over photos, arrow banks 58884 and 58885, and badges 60415 and 60411. In landscape the right softkey moves to the top right of the rotated surface and the resolution badge moves down. The extra size mappings use the numerals in the bank icons and lack independent capture verification. The zoom indicator is omitted because zoom is unavailable here.
- `artifacts/android-launcher/files16/focus` and `focus2` show the new border with the previous name at 46–47 ms and the updated caption at 265–281 ms. The implementation uses 120 ms. There is no evidence for interpolating the border position.
- `files16/grid` shows empty 72×54 outlines at 468 ms and progressive image arrival at 593, 687, 828 and 968 ms. On return, `retreat` shows outlines at 594 ms, the focused picture at 734 ms, then the others at 766, 813 and 859 ms. The 120 ms first delay and 65 ms increments approximate these samples from first grid draw. Actual file access may delay a cell further.
- `retreat` frames 009–016 show the focused GIF advancing. `adjacent` shows direct replacement and playback in the viewer. The grid requests a single session-owned animated thumbnail, and the viewer uses the session's decoded GIF with the UI clock. Frozen grid draws use the still page, bypass delay and leave live transition state untouched. No Android device or firmware was launched for these checks.


## Android and original guest comparison, v0.16.0

Run `python -B compare_device.py <files16> <frames>` in the research checkout with
NumPy, Pillow, original guest PNGs and unscaled PictureDeviceChecks exports.
The Android-only repository omits guest runs. The test converts the isolated
Canvas outputs to LCD RGB565 before comparing them. These exports do not include
the launcher status strip. The GIF crops that strip and adds reading pauses.

- All six folder icons on All files and In phone match every opaque bank pixel.
  The missing-card exclamation (60939) matches all 1,735 opaque pixels at (22,116).
  Tab icon overlaps mask 102 and 9 opaque samples in two states in both renderers.
  The visible masks agree. Full body crops differ on 12,666, 13,063 and 7,601 of
  62,880 pixels respectively. The folder contents, scrollbar, text and background
  rendering are not identical.
- The guest hourglass matches 3,041 opaque pixels of bank 60246 at (87,127).
  Files uses this icon during loading. The previous screen shown behind it
  varies with the request and is not retained across access loss.
- The original four-row More panel first appears at (124,217), then (76,187),
  (50,171), (35,162) and finally (28,157), with the bottom right corner fixed.
  The first and last samples were 172 ms apart. Back removed the panel in one
  observed frame. A similar growth appears in the six-row picture menu.
  The Android approximation applies to shared More panels.
- Android sampling recorded 10 distinct frames out of 12 for row entry, seven of
  seven for More, eight of eight for a tab switch, five of ten for progressive
  grid loading and twelve of fifteen for the focused GIF. These are sample counts
  on a deterministic clock. Host load, storage latency and physical display
  cadence can change the number seen in real time.

The device fixture uses six private temporary directories and one 3,072-byte
synthetic file for category totals. It exercises both menu orientations,
pause/resume, hide/show, Back, GIF playback and direct/SAF PhotoDJ intent
construction. It does not enroll storage, test a real card or grant, launch
PhotoDJ, write an edited picture, or wait through a complete timed slideshow.
The focused GIF decoder retains only one animation outside the viewer.
