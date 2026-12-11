# K770 Native Launcher

Native Android HOME launcher for physical-key phones such as the Qin F22. The Sony interface uses the original K770 resources and recovered behavior in a 240×320 Canvas, scaled with its aspect ratio preserved. No phone bezel, software numeric keypad, QEMU, executable firmware or PC connection is required.

The earlier v0.1.0 artwork/widget prototype was rejected. `native-shell` is the active application; the retained `app` directory supplies the Android file-manager and utility adapters and historical prototype sources.

## Included

- Original VanillaGlow theme TAR, 51-frame standby GIF, wallpapers, purple selection frame, TrueType fonts, menu XML and compressed English LNG.
- Original MAIN symbol lookup tables and image records: all 300 menu label symbols and 102 menu icon symbols resolve to actual original resources. The complete 1,926-record icon bank also supplies status images.
- Recovered twelve-cell menu order, initial Messaging focus, exact settled icon rectangles, linear horizontal wrap, vertical stride and numeric accelerators.
- Original nested menus and five Settings tabs, saved navigation/focus, physical softkeys and original information text.
- Android dialer, messaging, contacts, camera, media, calendar, alarms and settings handoffs at original menu boundaries. Calls/SMS are completed in the installed Android apps.
- Android apps catalog with component-specific launching, name/T9 filtering, favourites and app information.
- Android adapter screens for scoped file browsing, create/rename/delete/share, Copy/Cut/Paste with destination readback verification and cooperative cancellation; notes, calculator and stopwatch.

The Android app catalog, utility screens and Android service activities are deliberate platform adaptations. This version does **not** establish complete 1:1 fidelity: original font rasterization, translucent compositing, transitions, dynamic visibility predicates and some original internal actions remain incomplete. The original GIF stores zero delays; the current native animation assumes 50 ms per frame. See [validation](docs/native-validation.md) and [the fidelity contract](fidelity/README.md).

## Physical controls

| Screen | Keys |
| --- | --- |
| Standby | Centre or right softkey: original main menu; left softkey/Call: Android calls; digits: number entry |
| Main menu | Arrows: original wrap rules; centre/left softkey: select; `1…9,*0#`: original cell selection and activation; Back: standby |
| Lists | Up/Down: selection; centre/left softkey: open; Back: previous menu |
| Settings tab pages | Left/Right: original tabs; Up/Down: rows; right softkey: original Info when present; Back: main menu |
| Android apps | Type name/T9 digits: filter; centre: launch; right softkey: favourites, info and refresh |
| Anywhere | Menu: explicit Android launcher options; End: standby; F1/F2 or Soft Left/Right: softkeys |

Standby Right opens Android apps; Left opens Android messaging; Down opens contacts; Up opens launcher options. These shortcut assignments are Android adaptations. Options can map vendor-specific physical softkeys and open Android's default Home selection. Android may consume Home, End, call or vendor keys before a launcher receives them; verify the actual Qin handset. There is no software keyboard emulating the phone buttons.

Bottom labels and menu entries also accept touch. Original phone screens retain their LCD geometry instead of reflowing into Android widgets.

## Build and install

Android 8/API26 minimum; SDK35, JDK17+, installed Gradle9.5 and AGP9.3.1. No external runtime libraries or native libraries. Uses the machine's existing SDK/toolchain; local build only, no GitHub Actions.

From this directory:

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\Build-Launcher.ps1
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\Install-Launcher.ps1 -Serial YOUR_DEVICE_SERIAL
```

APK: `../artifacts/android-launcher/native-shell/outputs/apk/debug/native-shell-debug.apk`. Open **K770 Native Launcher**, press Menu → Choose Home launcher, and select it. Installed application ID is `dev.k770.launcher`; the development APK updates the old prototype when signed with the same local debug key.

Use `Install-Launcher.ps1 -Serial SERIAL -Tests` on a disposable Android emulator to install and run the native regression suite. Separate resource and disposable SAF fixture runners are documented in [validation](docs/native-validation.md).

## Download and provenance

[GitHub Releases](https://github.com/szakala-maka/sony-ericsson-launcher/releases) contain locally compiled, debug-signed APKs and SHA-256 sums. The repository and release downloads are public.

[Original resources](fidelity/resources.md), [symbol linkage](fidelity/resource-linker/report.md), [desktop geometry](fidelity/desktop-behavior/README.md), [native navigation](fidelity/native-navigation/README.md), [artwork/GIF](fidelity/native-artwork.md), and [Android boundary](fidelity/native-bridge.md) describe source identities, recovered formats and limitations. Original resource bytes and provenance manifests are bundled in `native-shell/src/main/assets/sony/`. Executable firmware, the emulator, signing keys, SDKs and research device data are not included.
