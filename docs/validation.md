# Android port validation — 2026-12-11

## Confirmed

- `powershell.exe -NoProfile -ExecutionPolicy Bypass -File android-launcher/Build-Launcher.ps1`: `assembleDebug`, `assembleDebugAndroidTest`, and `lintDebug` passed using JDK 17.0.21, Gradle 9.5.0, AGP 9.3.1 and SDK platform 35. No external runtime app libraries or native libraries.
- Android lint: **0 errors, 15 warnings**. Remaining warnings concern deliberately older compile/target APIs and English strings/localization. Deprecation notes also remain.
- `powershell.exe -NoProfile -ExecutionPolicy Bypass -File android-launcher/Test-Navigation.ps1`: **2,825** grid/search/component-identity checks and **44** calculator checks passed. Calculator cases include precedence, exponentiation, functions, zero divisors, domain errors, scientific/Unicode input and size/depth limits.
- `apksigner verify --verbose app-debug.apk`: APK signature verifies with v2 signing. This is a debug-signed development APK, not a Play Store production release.
- Independent static review identified stale app-option dialog handling, editor recreation and main-menu footer focus issues. Root fixed the first two, added device regression cases, and made standby/menu footers touch controls with equivalent physical-key commands. Keypad Menu opens app options.
- The visual worker compiled/linked its original artwork against API 35. No Sony firmware/artwork is bundled.

APK SHA-256: `821841340d911e88ad74b6809d5a2726072f2dce003781c5b80ad701815a2709`.

## Device testing limitation

Device panel startup failed twice: `Agent tools did not start within 30000 ms`.
The user explicitly authorized direct Android tooling afterward. Existing SDK,
system images and configured AVDs were discovered without changing their saved
configuration. Android 36 was attempted read-only. Emulator 37.3.10 did not reach
a usable Android package service; forced software CPU mode exited with Windows
access violation `0xC0000005`.

For diagnosis, Google's archived emulator 35.6.11 was downloaded separately and
verified against the archive's published SHA-256
`0865071aecf3d90a5b967cb6cb0cd48bea0a58a26ef4953b32037671c129b7e9`.
The installed SDK/emulator was not replaced. Archive source:
<https://developer.android.com/studio/emulator_archive>.

A project-isolated API 26 AVD with emulator 35.6.11, one CPU core, WHPX and
SwiftShader reached ADB, radio/media services and ART startup. At the test cutoff,
`service check package` still returned `not found`, and `sys.boot_completed` was
empty. The attempted APK installation therefore failed before app execution.
Software CPU runs also failed. These are host/emulator observations, not proof
that the app runs or that a specific host setting caused the failure. No host
drivers, virtualization, security policy or existing AVD state were changed.

**The device regression runner compiled but has not passed on a running device.**
It covers HOME registration, keypad navigation, app discovery/launch, dial/SMS
intents, dialog recreation, tool screens and file-manager entry. Visible layout,
real SAF provider operations, handset key mappings and Android-version runtime
compatibility remain unverified. Calls/SMS delivery and incoming-call behavior
require a physical handset/SIM and the installed Android phone apps.

## Distribution

The Android source is published separately in the private
<https://github.com/szakala-maka/sony-ericsson-launcher> repository. Version 0.1.0
is an initial preview, built locally and distributed through GitHub Releases.
No GitHub Actions workflow is included. Original firmware, extracted assets,
emulator research, tool downloads and signing keystores are excluded.

Physical-device follow-up: install the APK, select it as Android's home app,
exercise D-pad/softkeys, app launching and settings, then test phone intents and
a disposable granted document folder. Run the included device test runner on an
emulator with a working package service before treating runtime checks as passed.
