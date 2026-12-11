# Native Android validation — 2026-12-11

This covers the native original-resource application in `native-shell`. The old widget/artwork prototype is historical and its tests do not establish original fidelity.

## Local build

JDK17.0.21, installed Gradle9.5.0, AGP9.3.1 and SDK35. `Build-Launcher.ps1` builds only `native-shell`: debug APK, instrumentation APK and lint. No runtime libraries, native libraries, executable firmware or GitHub Actions.

Integrated build/lint passed; latest final-build status and release hash are recorded in the release notes. Lint reports zero errors and20 warnings (compatibility API constant fallback, target API, localization and development component warnings). The APK is debug signed for public development distribution.

## API26 Android emulator

The user explicitly authorized direct existing Android tools after the Device panel failed twice with “Agent tools did not start within 30000 ms.” The project-isolated existing `emulator-5584` is used. No existing SDK, host virtualization, protected workloads or other AVD configurations were replaced.

Actual integrated runs:

- **1,209 native launcher checks passed**: original 12-cell order and Main4, all 48 arrows,24 original icon variants and their opaque pixels at original rectangles, original labels/menus, five Settings tabs, numeric accelerators,38 inline declaration renders, apps/catalog/filter, HOME/End handling and real Activity recreation with preserved stack/focus. Outgoing activities were intercepted: this suite validates Android intent boundaries, not completed calls/SMS.
- **408 original-resource checks passed**: all 300 original menu label lookups,102 original icon lookups/pixel arrays, actual Sony TTF loading and all 76,800 pixels of original Clarity standby rendering.
- **56 SAF checks passed**: real test DocumentsProvider queries/navigation/create UTF-8/rename/delete, read-only/failure cases, open/share intent/grants,200,003-byte Copy, verified Cut, failed/corrupt destination and refused deletion retention, deterministic cancellation during blocked readback, in-flight recreation and exact directory restoration. Fixture data stays private and disposable; the production APK has no fixture provider.

Commands after installing the application and test APKs:

```powershell
adb -s SERIAL shell am instrument -w dev.k770.launcher.test/dev.k770.nativeui.NativeLauncherDeviceTest
adb -s SERIAL shell am instrument -w dev.k770.launcher.test/dev.k770.nativeui.OriginalResourceDeviceTest
adb -s SERIAL shell am instrument -w dev.k770.launcher.test/dev.k770.launcher.FilesProviderSmokeTest
```

Require the runner's `PASS` stream and no assertion failure; Android's success finish code is `INSTRUMENTATION_CODE: -1`.

The first native boot exposed Android Movie's inability to schedule the zero-delay original GIF. The native bounded GIF decoder fixes this and preserves the 51 frames. Host comparison passes 230 checks and all 3,916,800 pixels against independently decoded originals. The file suite initially failed an outdated empty-directory assertion after transfer tests populated the fixture; the corrected test requires all eight exact sorted entries before/after recreation. No production file-manager fix was necessary.

## Fidelity evidence and limits

Independent original-source decoding/lookup/geometry evidence is linked from the README. Native source/menu/layout models preserve unknowns instead of asserting that XML declarations resolve original runtime predicates.

The native main-menu icon pixels and settled geometry pass. Overall original-frame comparison still shows font raster and translucent-compositing differences; exact raw-asset checks are not complete-screen equivalence. A measured one-pixel title baseline correction is included. Original 51 GIF frame delays are all zero: 50 ms scheduling is an explicit assumption. Other themes' Flash/ActionScript playback, transition timing, original editors, list-type details, dynamic menu visibility and unsupported internal hooks are not complete.

Remaining device qualification: actual Qin hardware key mapping/colors, Android versions beyond API26, real system picker/persisted grants/reboot, third-party viewers/sharing, cloud-provider durability, real calls/SMS delivery and incoming-call UI. Cut validates destination bytes at readback time; concurrent edits and remote durability remain provider limitations.

Cold-launch regression: a separate uninstrumented launch hit a no-focused-window startup ANR under host load while original resources decoded synchronously. Resource preparation now runs on a dedicated worker after publishing a window, is cached across Activity recreation, and verifies the ten proven chrome LNG slots directly rather than expanding all8,898 strings at startup. Final cold-launch measurements are recorded in the release evidence.

The user subsequently authorized public distribution. The repository and existing native preview release are public; builds remain local and workflow count remains zero.
