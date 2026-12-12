# Integrated Sony shell device runner

`dev.k770.nativeui.SonyShellDeviceTest` is a plain `android.app.Instrumentation`
runner compiled as Java 8 against Android API 35. It needs no AndroidX or JUnit.
The root integration owns runner registration, APK builds, installation and device
control. Run the registered test component on a disposable Android emulator:

```text
adb shell am instrument -w dev.k770.launcher.test/dev.k770.nativeui.SonyShellDeviceTest
```

This command runs the project's test runner; it is not a recipe for interactive
device control. Use the connected Device panel for interactive inspection.

## Fixture and safety contract

The shell must not hold the phone or SMS default role. Call, send, contacts,
call-log, SMS, microphone, camera and media read permissions must be denied, and
no real SAF folder may be enrolled. The runner checks these preconditions and
fails without granting/revoking permissions, changing a default role, clearing
application data or changing system settings. Use a fresh disposable install;
do not make a personal device conform by removing its roles or permissions.

An `ActivityMonitor` is installed before launching the shell. Only the explicit
own-package `NativeLauncherActivity` may launch; every other activity is canceled,
including permission/role/settings screens and the app's native camera, browser,
photo and call activities. Imaging coverage checks the native activity boundary
and shell render, not hardware activity behavior. The monitor stays installed
through cleanup. The suite never invokes a real Call, Send, Record, Play, alarm
save, contact save/delete, file write or settings-write action. In particular,
the held-Menu check uses the real messages actions page with Send selected and
requires that it stays on that page, with `sending == false` and no new intent.

App-only `sony_messages` and `sony-organizer-ui` preferences are copied before
launch and restored after Activity destruction, so test drafts/session changes
do not replace previous local data. Default phone/SMS packages and the checked
permissions are compared again during cleanup. Cleanup errors fail the run.
No SMS/contact provider or system-setting fixtures are written. Service/provider
fixtures and granted-role end-to-end flows belong to separate root-owned tests.

## Assertions

- Wait on the instrumentation worker for `originalView` to attach, for at most
  60 seconds; never block resource loading on the Android main thread.
- Require exactly nine concrete modules in order: phone, messages, RSS, imaging,
  media, Code memo, organizer, files, settings. A swallowed reflection/constructor failure
  cannot pass as a partial installation.
- Preserve the original 12 desktop IDs/order, initial Messaging cell 4, all 48
  directional transitions, all selected/unselected original icon pixel checks,
  and all 38 original inline menus. Icon expectations use recovered constants
  independently of production geometry and compare opaque RGB565 pixels.
- Open menu-backed native module surfaces, verify `appId`, reject the generic
  unimplemented fallback, and compose their native 240×320 frames without
  resource errors. Exercise actual main-menu routes as well as direct entry
  routing. Wait for settings workers before checking their completed surface.
- Render phone role-denied/permission-denied notices, SMS read-denied status,
  media denied-access/result status and the unenrolled SAF-folder surface.
- Physical MENU 82 and BACK 4 use paired events with a common nonzero downTime.
  Short Menu opens native Calls on standby and sends one LSK inside an app;
  the dedicated right softkey performs contextual actions. Back and Escape
  navigate without a hold threshold; Menu at 650 ms opens launcher options. Held
  Menu down/repeat/release must never execute the selected messages Send action.
- Exercise editor multi-tap cycles/commit/timeout, direct alpha/accents, cursor
  insertion/deletion, complete supplementary Unicode movement/deletion, numeric
  mode and Bundle restoration including committing transient multi-tap state.
- Decode actual `sony/fs/tpa/preset/system/language/en.lng`, compare every unique
  resource against fast `englishSlot` lookup and the lowest duplicate slot,
  check known UI words through native chrome, and reject non-exact/missing text.
  Elapsed lookup time is diagnostic, not a device-speed-dependent pass threshold.
- Recreate the Activity with a nested original route and with an unsaved native
  message draft. Require retained route/focus, active module, composer page,
  recipient, Unicode body and cursor. A HOME intent clears active app/options/
  pending input/route and returns to standby.
- Reject legacy Android DIAL/SENDTO/CALL redirects; require observed imaging
  boundaries to target explicit own-package native activities.

## Results and screenshot exports

Instrumentation returns `checks`, `failures`, `screenshots`, and a `stream` log
with each group and assertion. A failure in a test group is recorded while
independent groups continue; setup and cleanup failures also fail the result.
Process-level crashes remain instrumentation crashes, not successful assertions.
Each screenshot is composed on the main thread and PNG-encoded on the worker:

```text
/sdcard/Android/data/dev.k770.launcher/files/native-shell-phone.png
/sdcard/Android/data/dev.k770.launcher/files/native-shell-messages.png
/sdcard/Android/data/dev.k770.launcher/files/native-shell-music.png
/sdcard/Android/data/dev.k770.launcher/files/native-shell-settings.png
/sdcard/Android/data/dev.k770.launcher/files/native-shell-files.png
/sdcard/Android/data/dev.k770.launcher/files/native-shell-tools.png
```

The result includes the actual external-files paths, which can vary by device.
PNG exports establish renderability, not exact original text raster, complete
animation/firmware predicate fidelity, physical-handset key timing, or real
hardware/service integration. Those require separate evidence.

## Validation status

Root's saved pre-enrollment device run passed1,589checks before Code memo/RSS
were added. The updated nine-module runner compiles in the combined app/test
build; its denied-role fixture was not rerun after enrolling the existing AVD
as default phone/SMS. Separate SMS, Code memo and RSS runtime outcomes are in
`../docs/native-validation.md`; they do not imply this updated surface suite
was executed against its required denied-role baseline.

The runner source compiled successfully with the installed JDK 17 compiler,
Java 8 source/target, API-35 `android.jar`, and the native-shell debug production
classes. The source/target invocation reported only javac's expected missing
Java-8 bootstrap-path warning. The final Java-8 release compilation is also
checked independently of Gradle. Representative command (PowerShell; output
directory is a fresh temporary directory):

```powershell
javac -encoding UTF-8 --release 8 -Xlint:all -classpath "$env:ANDROID_SDK_ROOT\platforms\android-35\android.jar;artifacts\android-launcher\native-shell\intermediates\javac\debug\compileDebugJavaWithJavac\classes" -d $runnerCompile android-launcher/native-shell/src/androidTest/java/dev/k770/nativeui/SonyShellDeviceTest.java
```

All 23 known-word fixtures also occur in the existing decoded original LNG
evidence (8,898 rows / 6,563 unique strings); the runner independently verifies
the actual compressed asset on-device. Device execution and final APK/build
outcomes remain root integration work. Source compilation does not establish a
passing device run.
