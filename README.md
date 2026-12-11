# K770 Launcher for Android

A native Android HOME launcher inspired by the Sony Ericsson K770, designed for physical keys and D-pad phones such as the Qin F22. Runs on Android 8.0/API 26 and later. No firmware, emulated phone body or software numeric keypad is packaged.

## Features

- Standby clock/date, battery and connection status, greeting, blue/emerald themes, larger text and 12/24-hour clock.
- Twelve-icon main menu: Entertainment, Internet, Camera, Messaging, Media player, File manager, Organizer, Contacts, Radio & audio, Calls, Applications and Settings.
- Installed-app drawer with name/T9-prefix search, favourites, app information and refresh. Apps launch by their exact Android component, including multiple entry points from one package.
- Dialler, call history, contacts/create contact, SMS inbox/composer, camera, media/gallery, browser, calendar, alarms/timer, recorder, email and Android settings redirects. A missing handler gives a fallback or explanation.
- Scoped folder browser, file opening/sharing, new folders/text documents, rename and confirmed deletion, using Android's Storage Access Framework.
- Persistent notes, expression calculator, stopwatch with laps, unit conversion and keypad help.

Calls and messages are completed in the installed Android phone/SMS app. This shell does not replace Android's incoming-call screen, SMS service, lock screen or hardware input method. FM radio requires a compatible installed app and handset tuner. Media playback and camera operation use installed Android apps. App discovery covers the current Android user/profile's visible launcher activities.

## Physical controls

| Location | Controls |
| --- | --- |
| Standby | Centre/Enter: menu; up: favourites; down: contacts; left: messaging; right: apps |
| Standby number keys | Start a number, then choose **Open dialler**; Android asks the user to place the call |
| Main menu | D-pad wraps through the 3×4 grid; centre opens; `1–9`, `*`, `0`, `#` select the twelve entries |
| Lists and dialogs | D-pad moves focus; centre/Enter selects; Back returns |
| Softkeys | Left: Calls at standby, app options in drawer, Home elsewhere; right: Contacts at standby, Back elsewhere |
| Call / End keys | Call opens dialler; End returns to standby if the handset forwards the key to the app |
| App drawer | Type a name or T9 digits; Options manages favourites, app info, search and refresh |
| Settings → Hardware softkeys | Map OEM-specific left/right keys; system, D-pad and numeric keys remain reserved |

Bottom labels also accept touch. Text fields default to physical input; app-search Options can show the installed input method. A numeric keypad still needs the handset's Android T9/input method for text. Android/OEM firmware may consume Home, End, call or vendor keys before a launcher receives them. Validate mappings on the actual handset.

## Build and install on Windows

Uses the machine's existing Android SDK platform 35, JDK 17+ and Gradle 9.5 distribution. Android Gradle plugin 9.3.1, with no external app libraries, native code or NDK requirement. Build outputs/cache go under the existing ignored `artifacts/android-launcher/` directory; SDK/AVD configuration is untouched.

Run these commands from the directory containing this README:

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\Build-Launcher.ps1
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\Test-Navigation.ps1
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\Install-Launcher.ps1 -Serial YOUR_DEVICE_SERIAL
```

APK: `../artifacts/android-launcher/app/outputs/apk/debug/app-debug.apk` relative to this directory (debug signed development build). In the original emulator workspace this is its existing `artifacts/` directory. Open **K770 Launcher**, then **Settings → Set as home launcher**, or use Android Settings → Default apps → Home. Keep another launcher installed while validating handset keys. Return to that setting to switch back; uninstalling removes the launcher and its local notes/preferences but not documents in granted folders.

Private distribution: [GitHub Releases](https://github.com/szakala-maka/sony-ericsson-launcher/releases). APKs are compiled locally and uploaded as release assets; this project has no GitHub Actions workflow. Log into the authorized GitHub account to download private release assets.

On a disposable emulator, `Install-Launcher.ps1 -Serial SERIAL -Tests` installs the test APK and runs the dependency-free instrumentation regression runner. Its output must say `PASS`; `INSTRUMENTATION_CODE: -1` is Android's normal successful finish code. Build/lint, host tests, device results and limitations are recorded in [validation.md](docs/validation.md).

The original Windows firmware emulator remains independent. [Design and provenance](docs/design.md), [utilities](docs/utilities.md), and [task ownership](docs/swarm-plan.md). The standalone source repository contains the Android port only. References in the design notes to emulator evidence identify private source-workspace material rather than bundled assets.
