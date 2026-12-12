# THM skin animation host checks

Run from the repository root with JDK 17 in PowerShell.

```powershell
$test = 'android-launcher/fidelity/theme-animation-tests'
$ui = 'android-launcher/native-shell/src/main/java/dev/k770/nativeui'
$out = New-Item -ItemType Directory -Path (Join-Path ([IO.Path]::GetTempPath()) ([guid]::NewGuid().ToString()))
javac --release 8 -encoding UTF-8 -Xlint:all -d $out "$ui/OriginalGif.java" "$ui/display/ThemeAnimation.java" "$test/Bitmap.java" "$test/ThemeAnimationTest.java"
java -cp $out dev.k770.nativeui.display.ThemeAnimationTest
```

The test uses a two-pixel GIF with transparency and background disposal.
It compares playback with OriginalGif.frameIndex at delay boundaries, after
skipped frames, and on rewind for absent, infinite and finite loop extensions.
The host Bitmap double checks full writes, buffer reuse, unchanged frames,
and nearest-neighbor scaling. Android generation IDs and renderer cache
invalidation require Android checks.

Call ThemeSkin.advance(elapsedMs) once on the UI thread before composing the
skin, with absolute elapsed playback time. The first frame is ready at import.
Each changed frame replaces all pixels of the same bitmap, including transparent
pixels. A desktop that inherits the background shares that bitmap. Standby_image
remains under WallpaperArt. Zero-delay frames use its 50 ms default.

In addition to the existing still-image budget, each skin permits up to 64
animated tags and 3,145,728 ARGB pixels (12 MiB) across decoded animation
frames, source buffers and any scaled buffers. This excludes decoder temporaries
and object overhead. Each tag uses the remaining budget in descriptor order.
The existing Android still is used for single-frame GIFs, unsupported animation
data, or exhausted budgets. An image that also fails static decoding still
fails import.
