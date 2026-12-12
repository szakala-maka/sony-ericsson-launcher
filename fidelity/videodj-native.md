# VideoDJ

The original VideoDJ menu opens the full-screen timeline. Bank image 62283
supplies the empty background. The original discovery step 250 provides the
reference for the preview and rail. See the retained original-background-study.json
under artifacts/android-launcher/videodj-study.

The timeline owns the status strip. Forms use the ordinary launcher chrome.
A loading overlay previously reduced the opacity of subsequent bitmap draws.
IntegratedAppsDeviceTest checks all 5,016 pixels of the preview above y28
against the RGB565-expanded source both after loading and after Add / Back.

## Verification

Run `python android-launcher/fidelity/videodj-native-tests/verify_videodj.py`
from the workspace root. The host suite passed 5,075 checks. On a disposable
Android device with both APKs installed, run the codec fixture separately.

```powershell
adb -s <serial> shell am instrument -w dev.k770.launcher.test/dev.k770.nativeui.videodj.VideoDjDeviceTest
```

On API 36 the fixture exported a 13-second three-clip project with 195 samples,
decoded representative frames from each clip and checked timestamps. It
verified collision protection, cancellation and cleanup, then transcoded the
video with another text clip to 15 seconds and 225 samples.

Output is silent AVC in an MP4 container at 176 by 144 and 15 fps. Reopening
an imported video gives a flattened clip. Editable project recovery uses a
private Android format. Original 3GP interchange, soundtrack editing and
Qin hardware codec performance remain unverified.
