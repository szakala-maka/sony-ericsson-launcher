# Native launcher device instrumentation

Runner: `dev.k770.nativeui.NativeLauncherDeviceTest extends android.app.Instrumentation`.
It uses platform APIs only, with no AndroidX/JUnit runner dependency. The parent
build must declare this second instrumentation runner in the test APK manifest;
the existing `OriginalResourceDeviceTest` runner remains available.

Invoke after the parent builds and installs both native-shell debug APKs:

```powershell
adb -s emulator-5584 shell am instrument -w dev.k770.launcher.test/dev.k770.nativeui.NativeLauncherDeviceTest
```

Success is `INSTRUMENTATION_CODE: -1`, a `PASS ... native launcher checks` stream,
and no assertion/cleanup failure. Failure uses `Activity.RESULT_CANCELED` (0)
and includes the complete assertion stack. `checks` is also returned as a bundle
integer. Do not equate APK compilation with device execution.

The runner checks:

- Actual Activity/Main4 initial Messaging focus, exact 12-cell source order,
  all48 horizontal/vertical arrow transitions using down/up Activity key dispatch,
  Back to standby and warm selection retention.
- All12 normal and all12 selected desktop icon variants against opaque samples
  decoded from original icon resources, using independently specified recovered
  rectangle constants, original icon red/blue channel transport and RGB565 integer
  expansion. Normal samples exclude the selected highlight rectangle; alpha
  blending is deliberately outside this comparison. The resource transport runner
  separately pins original decoded icon hashes against extraction expectations.
- Exact Messaging and nested Email entry identities, English labels and left-icon
  symbols; real nested Email routing and retained Drafts/parent focus.
- Settings auto-entry to its General child, left/right traversal of all five
  original tab children and Back directly to the main Settings cell.
- All38 reachable inline menu declarations in the current explicit Android profile,
  rendering every selectable row and checking `renderError()`. This decoder/render
  walk uses `NativeNavigation.openChildMenu()` directly, so TabMenu declarations
  are exercised independently of the Activity's interactive tab auto-entry.
- All `123456789*0#` main-menu shortcuts to their inline menu or blocked Android
  boundary. The original unresolved PlayNow entry remains selected without an
  invented action. Explicit browser, camera, SMS-composer and dialer intent shapes
  are checked; dial uses `ACTION_DIAL`, SMS uses `ACTION_SENDTO`/`smsto`.
- Original Applications/Games entries opening the explicit Android app catalog,
  with Back retaining their original parent focus. Installed/exported/enabled
  app components in the Android catalog, custom app
  options, filtering, selected-component launch, launcher options and settings
  handoff. No favourites, key mappings or Android settings are written.
- End-key/HOME transient reset and the `ACTION_MAIN` HOME callback. The callback
  is invoked directly in-process; this does not prove system default-HOME role
  assignment or real hardware HOME delivery.
- Real `Activity.recreate()` with the replacement instance detected through
  `Instrumentation.callActivityOnResume()`, a bounded wait on the instrumentation
  worker and exact saved-route/focus/back-stack assertions. The UI thread never
  waits for recreation.

An unconditional platform `ActivityMonitor.onStartActivity()` interceptor blocks
all outbound activities after the launcher itself starts, including explicit
components, selectors and start-for-result paths. It returns a canceled result
without launching a receiving activity. The original launcher remains active;
no outgoing call, sent message, camera capture or settings mutation is performed.
The test demonstrates the intent boundary, not receiving-app execution. It does
not set the launcher as Android's default HOME.

Four actual native Canvas captures are written at 240x320 under target external
files, with wall time frozen to `1796983500000` milliseconds and animation time0:

```text
/sdcard/Android/data/dev.k770.launcher/files/native-validation-menu.png
/sdcard/Android/data/dev.k770.launcher/files/native-validation-home.png
/sdcard/Android/data/dev.k770.launcher/files/native-validation-messaging.png
/sdcard/Android/data/dev.k770.launcher/files/native-validation-settings.png
```

These are validation outputs, never UI assets. Locale, time format, radio/network,
battery and device status remain real device inputs, so the fixed time alone does
not make the entire screenshot identical across devices.

Exact original text raster, full animation timing, firmware dynamic predicates,
all original hook semantics, physical-handset colors/keys and complete1:1 visual
fidelity remain unproved. Original artwork samples do not establish whole-screen
pixel equality. Default-home role changes, destructive reset leaves, real calls,
message sending and receiving-app execution are intentionally outside this run.

Validation status: static checks passed for all12 desktop identities against the
independent desktop contract, all12 Messaging and all9 Email identities/English
labels/icon symbols against the original XML and extraction expectations, plus
source brace balance and whitespace checks. These are source checks only.
Compilation and device execution are assigned to the parent agent. This sub-agent
did not build APKs, install packages, control devices or run instrumentation.
