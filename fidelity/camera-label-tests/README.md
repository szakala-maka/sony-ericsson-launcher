# K770 camera labels

From the repository root, run `.venv\Scripts\python.exe android-launcher\fidelity\camera-label-tests\check.py`.
The check uses JDK 17 with `--release 8` and the Android 35 platform under
`ANDROID_HOME` or `ANDROID_SDK_ROOT`. It compiles the resolver with the real
launcher sources, then uses a host stand-in for the path to `PhoneLanguage.slot`.
The real `OriginalLanguage` decoder reads the six bundled packs under
`native-shell/src/main/assets/sony/fs/tpa/preset/system/language/`.

The test reuses one resolver across en, tr, ru, ar, uk and az. It checks 90
English keys against the corresponding resource ID and decoded text in each
pack, plus three aliases, two composed strings, and unchanged fallback for
unknown keys, missing data and lookup exceptions. It covers label resolution
only. Camera hardware, rendering and key dispatch are outside this check.

## What the embedded help establishes

The numbers are zero-based LNG resource IDs. They identify text, and do
not establish the menu order or which options were enabled on the K770.

| ID | Original English text or evidence |
|---|---|
| 7326 | Camera quick keys |
| 7325 | Use the camera button to capture an image. |
| 7341 | Shift between picture and video mode with navigation keys up/down (in horizontal position). |
| 7324 | Adjust brightness with navigation keys left/right. |
| 7353 | Zoom in and out with the volume buttons. |
| 651 | Press 0 for help |
| 650 | Auto focus uses a half press until the dot and frame are green, then a full press to capture. |
| 758, 667 | Light help mentions the star key. Separate flash help describes repeated presses for flash modes. The shared pack alone cannot establish which variant applies. |
| 804, 805 | Zoom can be unavailable in the current mode or at the current resolution. |
| 8172 | Select a large or small video clip size. Use key 1 as a shortcut. |

## Wording choices

The switch in `CameraLabels.java` lists each mapping. Camera 641, Settings
790, Send 788 and View 803 use the camera block. Switch to video camera 732
pairs with Switch to still camera 8186. Video actions use 8193–8197 and
8200. Normal 691 is the picture quality variant. Auto 752 is the white
balance variant, identical to flash Auto 666 across these packs. Saved 7008
agrees with camera 782 wherever that entry has text. Azerbaijani 782 is
one space, while 7008 reads “Saxlandı”.

| Launcher key | Source and handling |
|---|---|
| Capture | 1440 “Take picture” |
| PhotoDJ | 3696 “PhotoDJ™”. The separate edit action is 648 “Edit in PhotoDJ™”. |
| 2 seconds | 7980 “2 sec.”, including the Arabic dual form |
| 10 seconds | The original series ends at 7987 “9 sec.”. The launcher substitutes 10 for the leading 9, retaining each pack’s abbreviated unit and the Arabic plural. |
| Reset settings? | 6175 “Reset settings” with a question mark added by the launcher, using “؟” in Arabic |

The two timer delays and camera reset confirmation are launcher choices.
The camera block has “Turn off self-timer” and “Turn on self-timer” at
746–747, and “Reset file no.” at 780. The latter would describe a different
action. The standalone keys “Self-timer”, “Video camera”, “Front camera”,
“Main camera” and “Grid” have no exact standalone match and remain unchanged.
Likewise the Camera2 options “Posterize”, “Aqua”, “Shade”, “Twilight” and
“Warm fluorescent” and Android-specific status messages pass through.
