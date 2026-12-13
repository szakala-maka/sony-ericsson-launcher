# Native Java ME suites

Run from the repository root on Windows with Python 3.12 and JAVA_HOME pointing to JDK 17. Preparation uses the installed Android 35 platform and build-tools 36.0.0 under %LOCALAPPDATA%/Android/Sdk. Pass --sdk and --java-home to override those paths.

```powershell
python jme-native-tests/inspect_originals.py
python jme-native-tests/prepare_originals.py
python jme-native-tests/check_startup.py
```

Preparation verifies all four original JAR digests, rewrites classfile references to the local MIDP, Nokia, messaging and System adapters, checks symbolic member resolution including inherited methods on the JVM, and uses D8 at minimum API 26. The application logic and resources come from the supplied JARs. The resulting archives contain one classes.dex and the original non-directory resources, including the unmodified manifest. D8 can report absent EnclosingMethod metadata in legacy classes.

Only package `artifacts/android-launcher/jme-study/prepared-assets` as an assets root. It contains `jme/<app>/suite.jar` and `metadata.properties`. All generated artifacts, class directories, reports and relocated JARs stay under the study directory. The test doubles in `jme-native-tests/headless` must stay outside the APK. For a reproducibility check, repeat preparation with `--output artifacts/android-launcher/jme-study/repeat` and compare preparation-report.json plus the eight output files.

## Integration

Register SonyJmeApp(sonyUi,menuPins,bridge) in the native application list.
Android apps > More can add the selected launcher activity to Applications,
Games or both. AppMenuPins stores ordered component IDs separately for
each menu. The list resolves them against installed launcher activities on
resume. A missing component remains removable. Its position never authorizes
launching a different activity. More on a pinned row offers Remove shortcut
and App info. AppCatalogDeviceTest uses the isolated Zinnia fixture to
check independent membership, recreation, launch, return and removal.

 Games opens FotoQuestFishing or Solitaire 4 Pack. Applications opens FaceWarp or Photo Mate. Its third row hands off to the Android app drawer with Back returning to that row. More shows suite details and permissions. Declare dev.k770.nativeui.jme.JmeActivity non-exported in a dedicated :jme process with portrait orientation and keyboard configuration changes handled. The host accepts four fixed asset identifiers and loads a private read-only copy with DexClassLoader. Finishing the activity terminates the dedicated process after cleanup to stop original timers and game threads. This is a trusted bundled-code adapter, not a sandbox for downloaded software.

The LCD uses 240 × 320 pixels. Use the D-pad, center or Enter, configured launcher softkeys or F1/F2, digits, star, pound and Clear. Menu operates the left softkey. F2 or the configured right softkey operates the right softkey. Press Back or Escape to exit. RMS snapshots and virtual file roots live in internal storage per suite. Record IDs survive deletion and reopening. HTTP, SMS, MMS, camera capture and platform requests are blocked. No external storage, camera or messaging permission is needed by the adapter.

## Evidence and limits

The four original suites contain 114 classes and 338 non-directory resources. Linkage checks cover 5,696 member references. The startup test executes the relocated original constructors and startApp in separate desktop JVMs, waits for a frame and injects Down and Select. It substitutes headless drawing and media calls, decodes images through ImageIO and exercises the real adapter storage. It checks startup control flow only. It cannot verify Android ART, visual fidelity, timing, media playback, real hardware keys or complete game progression.

All four suites reached frames and accepted the test input on the desktop JVM. All eight final packaged files matched a separate preparation byte for byte. Storage reopen, record ID persistence, traversal rejection and blocked connection tests passed.

Photo Mate requires two installer values missing from the supplied manifest. The runtime defaults MODULECOUNT to 3 based on module_0 through module_2 and selects dynamic navigation because static mode requests navBackground.png and navRing.png, absent from this JAR. Original manifest values take precedence. These defaults are inferred. Its original index and module files are installed in the suite's private virtual filesystem. On first run Photo Mate logs a missing preferences.ini before offering language selection. Its original timer starts before a background worker finishes initializing the navigator. The suite-specific Timer adapter waits for that field before scheduling the original animation task. This depends on the pinned class names and field layout.

Camera-dependent paths and downloadable content remain unavailable. Local media playback depends on Android codecs. Embedded video display, exact handset fonts, full MIDP form layout and command menus, live RMS enumerations, vibration and backlight control are incomplete. Full handset compatibility remains open.

## Android startup test

Run this fixture once per suite on a disposable device. Replace solitaire with
fotoquest, photomate or facewarp for each subsequent invocation.

```powershell
adb -s <serial> shell am instrument -w -e suite solitaire dev.k770.launcher.test/dev.k770.nativeui.jme.JmeStartupDeviceTest
```

All four passed on API 36. Each run uses the production read-only DEX loader,
a temporary private directory and a test frame sink. It checks 240 by 320
frames and dispatches Down and Select. This exercises Android rendering and
the suite input callbacks. It does not check the visible Activity lifecycle,
key mapping on a Qin, or the meaning of the resulting screen.
