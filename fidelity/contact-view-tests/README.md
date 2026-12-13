# Contact forms and reader

Run from the repository root with Python 3, JDK 17 and Android SDK platform 35.
Set `ANDROID_HOME` or `ANDROID_SDK_ROOT` to the SDK.

```powershell
python -B android-launcher/fidelity/contact-view-tests/check.py
python -B android-launcher/fidelity/contact-view-tests/check.py --lcd
```

Both commands compile ContactCardView against the production SonyUi and API 35,
then build the same view with a Java2D canvas and the production ICON, PNG and
THM decoders. They verify clipping bounds, selection geometry, scrolling,
softkey arguments, and opaque icon pixels in the host raster. Temporary classes
stay under the test directory. No Gradle, device or provider is involved.

The optional `--lcd` pass also requires the local original captures under
`artifacts/native-offline-exhaustive/`. It quantizes the host raster to the
capture's RGB565 expansion, compares every opaque pixel for the listed icon
placements, and reports mean absolute RGB channel error on a 0–255 scale for
the 240 × 262 area from y28 through y289. Each frame must stay below 5.
Status and softkey rendering belong to the shared shell.

| Captures | Evidence |
| --- | --- |
| pim-followup-01 steps 772, 779, 799, 806, 941 | Empty and populated name, numbers and final add row |
| pim-deep-01 steps 036, 043 | New email, saved email and web address |
| pim-followup-01 steps 943, 951 | Picture, ringtone, voice command on a 64-pixel grid |
| pim-followup-01 steps 819, 831, 855, 879, 885 | Address fields on a 57-pixel grid, work/home boundary and bottom scroll |
| pim-deep-01 step 059 and pim-followup-01 steps 986, 1006 | Info and birthday with filled and cleared values |
| pim-followup-01 step 895 | Reader with a name icon and six 31-pixel detail rows |

Step 950 shows the picture while tabs and rows are moving. Step 951 is settled.
The comparison excludes the controller's 55 × 45 thumbnail area at (169,103)
on step 951 only. Host checks also cover empty and overflowing readers.

These are settled-frame layout checks with the bundled regular Sony font and
VanillaGlow. Java2D text and alpha blending approximate Android rendering.
The highlight opacity, long-list scroll positions and long text clipping are
adaptations. These tests do not establish device, animation, or provider behavior.

## Android frames

On an isolated test emulator with the debug launcher and test APK installed,
run the instrumentation below. It uses synthetic names, numbers and routes.

```powershell
adb -s $serial shell am instrument -w dev.k770.launcher.test/dev.k770.nativeui.PhonebookDeviceTest
```

Copy the resulting `book26-*.png` files from the debug app's
`files/display-checks` directory to a local folder using `adb exec-out`
and `run-as dev.k770.launcher`. Use a binary-safe pipe or Python subprocess
for the PNG data. With Pillow installed, pass that folder to
`python fidelity/contact-view-tests/check_android.py <folder>` from the
launcher directory. The script checks 20 placements and 12,807 opaque
icon pixels against the packaged bank. It excludes text, transparency,
animation timing and provider behavior.
