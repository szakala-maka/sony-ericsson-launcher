# Contact media host checks

From the repository root with JDK 17 and Android SDK platform 35 available via
`ANDROID_HOME` or `ANDROID_SDK_ROOT`, run

```powershell
.\.venv\Scripts\python.exe -B android-launcher/fidelity/contact-media-tests/verify.py --original
```

Omit `--original` without the private LCD captures. Both 240 × 320 captures in
`artifacts/native-offline-exhaustive/pim-followup-01` (steps 950 and 959) show
the Picture thumbnail at x=169–223, y=103–147 inclusive. Android destination
bounds are `Rect(169, 103, 224, 148)` (55 × 45). The check measures the cyan
backdrop in the Picture row. The helper keeps the thumbnail's aspect ratio
and caps the longest side at 54 pixels.

The script compiles production ContactMedia and its actual PhoneData dependency
against API 35. It runs that bytecode on the host with synthetic provider rows,
a four-byte image size header, and editor candidates. Checks cover worker use,
identity changes, cursor and stream closure, size limits, sampling, ringtone
labels, and explicit system editor selection. The doubles do not verify device
codecs, package visibility, OEM Contacts behavior, or UI integration. No live
contact data or device is used.
