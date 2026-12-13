# Native Android validation

## File search and folder navigation

Use a disposable ranchu emulator with both debug APKs installed. Run this separately from the other File manager and vCard tests. They share the synthetic DocumentsProvider.

```sh
adb -s SERIAL shell am instrument -w dev.k770.launcher.test/dev.k770.nativeui.files.FindFilesDeviceTest
```

The runner uses a temporary read grant on its fixture tree, checks cleanup and blocks outgoing launches. It exercises the More menu, Star, keypad spelling, multi-tap, cancellation, pause and draft restoration, empty results, Information, wrapped selection, a same-name file outside the search folder, verified navigation and Back through both parent folders. Deleting a synthetic result before Go to must leave the original folder in place. The debug application writes 240 x 320 frames to `files/display-checks/find49-*.png`.

Host checks in `fidelity/file-name-match-tests`, `fidelity/file-tree-search-tests` and `fidelity/find-label-tests` cover matching, traversal limits, changed identities and translations. The scan limits are 20,000 rows, 1,024 folders including the start, 24 levels, 2,097,152 metadata characters and 100 retained matches. The scan budget is eight seconds. A separate nine-second UI timeout discards late answers. A blocked provider call can still occupy one of two worker slots until Android returns. These checks cannot distinguish a replacement with identical identity and metadata.

## Music search and playback

Use a disposable ranchu emulator with both APKs installed, empty music settings and no audio-library grant. Run the following separately. Disable emulator audio output and mute the media stream before the playback test.

```sh
adb -s SERIAL shell am instrument -w dev.k770.launcher.test/dev.k770.nativeui.TrackSearchDeviceTest
adb -s SERIAL shell am instrument -w dev.k770.launcher.test/dev.k770.nativeui.PlaybackDeviceTest
```

The search test supplies 10,001 synthetic rows and blocks provider access, external activities and service launches. It checks access to the last row from a worker, keypad and multi-tap input, no matches, cancellation, Information, page navigation, restoring a bundled result by URI and Back. Look in the debug application's `files/display-checks` directory for `music48-*.png`.

The playback test needs API 29 or later for the private MediaStore cases. It inserts a temporary pending MP3 with a generated cover. The same file is the second of two identically titled search hits. The test briefly holds the service worker during two Centre presses and checks the pending selection and actual playback. A second fixture places the MP3 near the end of 10,003 matching titles with long Unicode tags. The test blocks the bookmark writer until playback and pause have succeeded, then checks all 2,000 saved queue identities, tries an inaccessible next file, then presses Previous. The surrounding rows are synthetic. Restore the original media volume after stopping playback.

See [matcher checks](../fidelity/track-search-tests/README.md) and [original LCD and language evidence](../fidelity/track-search-label-tests/README.md).

## Radio

Use a disposable ranchu emulator with both APKs installed, empty Radio preferences and the Zinnia K770 launcher fixture. Run separately from the other instrumentation suites.

```sh
adb -s SERIAL shell am instrument -w dev.k770.launcher.test/dev.k770.nativeui.RadioDeviceTest
```

The test enters Entertainment with the D-pad and steps through the visible entries to FMRadio. The Android profile includes two conditional rows above Radio. The original offline flight-mode screen starts at Radio. The picker filters for the test package using 946642. Only the exact fixture component may launch, once. Android Back returns to the Radio panel. The test restores the recent-apps setting and clears the temporary Radio data.

Check the captured `radio47-*.png` files in the debug application's `files/display-checks` directory. The test covers repeated OK, cancellation, recreation, editing, duplicate frequencies, two spaces from two # presses, restoring a station draft, rejecting confirmation swipes and tapping the left softkey. A vendor tuner and physical headset still need device tests.

To verify the panel geometry, copy the five Radio frames named home, selected, saved, returned and removed to one directory. Keep their `radio47-` prefixes. Pass the directory to `fidelity/radio-label-tests/compare.py` with Python, Pillow and NumPy. It composites the original bank records over the factory background, applies LCD color conversion and checks the scale ticks, pointer and digits. This verifies the Android rendering against the supplied artwork. The original handset screen layout remains unverified.

Run the host checks from the directory containing the launcher source tree. Adjust the prefix if using the standalone checkout.

```sh
python -B android-launcher/fidelity/radio-app-tests/check.py
python -B android-launcher/fidelity/radio-channel-tests/check.py
python -B android-launcher/fidelity/radio-label-tests/check.py
```

## Screen redraws

Use the isolated factory Android 16 emulator with the normal clock, animations enabled and an unlocked standby screen. Install the application and test APKs. Run the tests separately.

```sh
adb -s SERIAL shell am instrument -w dev.k770.launcher.test/dev.k770.nativeui.RedrawDeviceTest
adb -s SERIAL shell am instrument -w -e continuous yes dev.k770.launcher.test/dev.k770.nativeui.TrackIdDeviceTest
```

The first test observes Android drawing passes on the live window. It lets each screen settle for 1.5 seconds and counts passes for approximately five seconds. It presses Centre, Left and Back, verifies the destination screens and opens TrackID without starting the microphone. The listener observes the whole window and does not request frames. The time to the next draw callback excludes presentation on the display.

The second test freezes comparison artwork but leaves the launcher timer enabled. It decodes the bundled AAC through Android. The same test APK sources ran against each build for the [v0.46.0 comparison](release-0.46.0.md). The results describe one emulator and do not establish energy savings.

For the menu timing checks, run these commands from the launcher directory with a JDK and an empty output directory.

```sh
javac --release 8 -d out native-shell/src/main/java/dev/k770/nativeui/MenuMotion.java fidelity/redraw-tests/RedrawTest.java
java -cp out dev.k770.nativeui.RedrawTest
```

The host test checks the next requested redraw during entry, repeated pulses, D-pad motion, label scrolling, overlays and resume.

## SMS search and number review

Use an isolated Android emulator without the SMS role. Leave SMS, call and contacts permissions denied. With both APKs installed, run

```sh
adb -s SERIAL shell am instrument -w dev.k770.launcher.test/dev.k770.nativeui.MailActionDeviceTest
```

The test dispatches physical keys through the launcher using private drafts, synthetic conversations and intercepted routes. It checks scope, focus, multi-tap, editing, search cancellation, changed messages, underlined numbers, a disabled overlong number, review, app pause and recreation. It checks the recipient and empty composer body, then opens the real launcher dial and new contact editors with the same test numbers. It verifies the prefilled state and returns Home without calling, sending or saving.

Use `fidelity/mail-number-tests/check.py`, `fidelity/mail-action-label-tests/check.py`, the Java test under `fidelity/mail-search-tests`, `fidelity/message-reader-tests/check.py --api35` and `fidelity/messages-native/verify_messages.py` for the host checks. The additional LCD evidence scripts use the emulator research checkout.

On Android 16, 320 checks passed across 43 captured screens. Three synthetic 192-digit draft views were compared with the K770 before selection, on selection and after scrolling to the last line. All 24 line spans matched, starting at x=1 with vertical positions from y=120 to 288 at 24-pixel intervals. The final line covers 132 pixels and the others cover 220. Over the full reader body (y=96 through 289), mean absolute RGB differences per channel were 3.96, 3.65 and 3.47 out of 255 respectively. The glyphs still differ.

## Startup and factory artwork

Run `python fidelity/startup-tests/check.py PATH_TO_LAUNCHER_APK` from the launcher directory with Python 3 and a JDK. It compares both original symbol tables, all 1,926 icon digests, the exact collision entries and the generated index. It checks all 51 standby frames in nonsequential order, the three static images, timing boundaries and rejection of damaged data. The build host uses the same OriginalTheme, OriginalPng and OriginalGif classes as the decoder checks.

With both APKs installed on a disposable Android emulator at default standby, run

```sh
adb -s SERIAL shell am instrument -w dev.k770.launcher.test/dev.k770.nativeui.StartupDeviceTest
adb -s SERIAL shell am instrument -w -e early yes dev.k770.launcher.test/dev.k770.nativeui.StartupDeviceTest
adb -s SERIAL shell am instrument -w -e profile yes dev.k770.launcher.test/dev.k770.nativeui.StartupDeviceTest
adb -s SERIAL shell am instrument -w dev.k770.launcher.test/dev.k770.nativeui.OriginalResourceDeviceTest
```

The startup runner starts a fresh process for each invocation. It opens the activity explicitly, checks that the launcher modules are present, dispatches Centre, checks the main menu, moves Right and returns with Back. The early variant sends Centre before the Sony view attaches. The optional profiler samples Java stacks and adds overhead. Exclude both variants from the three normal runs.

The first Sony frame is timed from activity creation to a posted callback after the first drawing traversal with the native view attached. The operating system can display a blank window earlier. The measurement excludes process creation and physical screen presentation. It does not cover the optional startup picture or flight-mode prompt.

| Cold start in ms on one Android 16 AVD | First Sony frame | Centre to menu |
| --- | --- | --- |
| v0.43.0 | 28309, 25764, 28437 | 448, 385, 313 |
| v0.44.0 | 10872, 9300, 8530 | 369, 395, 344 |

Both versions used the same test APK code. The runs used fresh processes in sequence on a running emulator with no storage-cache flush. These are small samples. The separate early Centre tests reached the main menu at 25400 and 7796 ms from activity creation respectively.

## File manager sounds

Use a disposable ranchu emulator with speaker output disabled, music volume muted and a fresh Music player queue. Run the file tests sequentially because they share a temporary provider. With the matching test APK installed, use
`adb -s SERIAL shell am instrument -w dev.k770.launcher.test/dev.k770.nativeui.files.SoundDeviceTest`.

The runner builds a temporary Sounds directory with two copies of the packaged Wonderful alarm, a text file and a corrupt audio file. It dispatches physical key events to the launcher. Android opens actual descriptors and decodes the files. The test checks elapsed time, pause, five-second seeks, track changes, Play all, loop, return selection, failure and cancellation. It verifies that the Music player service and saved queue remain untouched. It also checks a replaced document before and after the listing is updated. The test controls access to the temporary provider. It does not enroll a folder through the system picker or require access to personal storage.

Host checks from the launcher source directory use Python 3, JDK 17 and Android SDK 35.

```text
python -B fidelity/sound-source-tests/test_sound_source.py
python -B fidelity/sound-label-tests/check.py
python -B fidelity/file-list-view-tests/check.py --api35
```

These cover file types, descriptor validation, original labels and the storage tab layouts. Physical audio routing, sound quality, OEM key handling, real removable volumes and third-party providers still require hardware testing.

## Local TrackID

On an isolated emulator with the matching test APK installed, use
`adb -s SERIAL shell am instrument -w dev.k770.launcher.test/dev.k770.nativeui.TrackIdDeviceTest`.
The fixture freezes the clock and animation phase. By default it redraws on
state changes and explicitly renders each captured frame. Add
`-e continuous yes` before the component name to keep the launcher's
50 ms redraw timer running. Both modes use the same 20-second limit
per transition. The test reports wall time in milliseconds for the
initial decode and each example.

In v0.45.0 on the Android 16 AVD, both examples passed with redraws on demand
(13.19 and 10.75 seconds). Continuous redraws exceeded the 20-second
test deadline on the first example, including a repeat with the same APK.
In v0.46.0 both examples also passed with the launcher timer enabled.

The test decodes the packaged Wonderful alarm to PCM, compares offset
excerpts, checks ambiguous and invalid inputs and exercises a temporary
private index. The UI fixture substitutes MediaStore rows, microphone
callbacks, permission results, the document picker and the playback binding.
It covers T9 filtering, indexing, focus loss, an unusable sample, result
history, a stale track and both erase actions. No real microphone, external
music file or loudspeaker is used.

From the launcher root, run `python -B fidelity/song-print-tests/run.py`
and `python -B fidelity/song-decoder-tests/run.py`. Use `check.py` in
`song-index-tests`, `track-id-label-tests` and `track-id-view-tests`
under `fidelity`. On Windows run
`powershell.exe -NoProfile -ExecutionPolicy Bypass -File fidelity/song-mic-tests/Test-SongMic.ps1`
for recorder cancellation, deadlines and microphone guards.

## Contacts options

With the matching test APK installed, run
`adb -s SERIAL shell am instrument -w dev.k770.launcher.test/dev.k770.nativeui.BookOptionsDeviceTest`
on an isolated API 31+ emulator. The Android 16 run passed 148 checks and
saved 29 frames under `files/display-checks/book41-*.png`. The test uses
temporary private card storage and preferences, an injected contact source,
two simulated SIM slots and sample service and emergency numbers. It checks
the menu order, private card persistence, cancellation, number validation,
rapid keypresses before rendering the copy and save prompts, field selection
without Contacts access, delete confirmation, SIM details, a reviewed copy
into the fake provider, counts and preferences. Android call settings,
physical SIM data, provider sorting and hardware keys need separate verification.

From the launcher root, run `python -B fidelity/sim-book-tests/check.py`.
Repeat with `my-card-store-tests`, `emergency-number-tests` and
`book-option-label-tests` for storage recovery, passive number lookup
and the original language packs.

## Business card checks

On an isolated emulator with the matching debug and test packages use
`adb -s SERIAL shell am instrument -w dev.k770.launcher.test/dev.k770.nativeui.VCardDeviceTest`.
Run it separately from FileManagerDeviceTest. They share the disposable
document provider, reset its test tree and remove the temporary grant.
The business card test briefly persists read access to that fixture
tree only, opens Amy.VCF with Centre in File manager and checks the
folder on return. It releases access in a finally block.
The test exercises the Contacts menu, checked fields, review, Android
read-only contact provider, save cancellation, file round trip, multiple
contacts, permission loss and new contact editor. The Android chooser
and document picker are intercepted. The test substitutes a contact
source and never saves to the actual Contacts provider.

Host evidence covers the [codec](../fidelity/vcard-codec-tests/check.py),
[sharing grants](../fidelity/vcard-provider-tests/check.py),
[checklist](../fidelity/vcard-field-tests/README.md) and
[original labels](../fidelity/vcard-label-tests/README.md).

## Message alert checks

On a disposable Android 16 AVD with audio output disabled, install the matching launcher and test APKs. Run `adb -s SERIAL shell am instrument -w dev.k770.launcher.test/dev.k770.nativeui.messages.MessageToneDeviceTest`. This runner creates and removes a uniquely named test notification channel. It verifies Android's stored URI without posting a notification or requesting a role. It decodes eight original clips to PCM in memory. It uses isolated preferences for the picker and restores the list from a saved review without committing the choice.

- [Original label and audio evidence](../fidelity/message-tone-label-tests/README.md)
- [Radio icon geometry](../fidelity/message-tone-view-tests/README.md)
- [Message settings and notification behavior](../fidelity/messages-native.md)

The host preview test uses a playback spy. Speaker playback, actual message receipt, vibration, Android channel sound overrides and vendor restrictions need hardware tests.

## Android app shortcuts

The separate test APK publishes two static shortcuts on the Zinnia K770 launcher entry. The second icon, Zinnia Notes, points to the same activity without publishing shortcuts. Only use these tests on a disposable emulator with a fresh launcher profile.

1. Install the matching debug and Android test APKs. Run `adb -s SERIAL shell am instrument -w dev.k770.launcher.test/dev.k770.nativeui.AppActionDeviceTest` while the system launcher is Home. Confirm the explanation and cancellation checks.
2. On a separate disposable emulator choose K770 as Home. Repeat the runner. Require both the **My notes** screen and the returned search checks. The runner never changes Home. Keep personal profiles out of this test.
3. Run **AppCatalogDeviceTest** separately for ordinary app launch and return, favourites, grid and folder navigation. **AppEventsDeviceTest** checks the existing alerts option.

[Host checks](../fidelity/app-actions-tests/README.md) cover dynamic and pinned rows, publisher changes, disabled targets and lost access with simulated data. The real Android launch check uses a static shortcut. The D-pad hold duration is a launcher choice.

## Music playback on a muted emulator

The **PlaybackDeviceTest** instrumentation runner starts Android's real playback service and MediaPlayer. Run it on a disposable emulator with a fresh launcher queue. The earlier **MusicDeviceTest** remains a separate check for passive navigation without starting playback.

1. Use a project-only emulator with audio output disabled, no personal data and a muted music stream. Confirm the music stream volume is zero. Install the matching debug app and Android test APKs.
2. Run `adb -s SERIAL shell am instrument -w dev.k770.launcher.test/dev.k770.nativeui.PlaybackDeviceTest` with that emulator's serial.
3. Check for `PASS` lines confirming elapsed time, pause, resume, next, natural completion, previous and stop. Read the Android crash buffer if instrumentation stops before reporting a result.

The runner requires a ranchu emulator and checks music volume before playback. It temporarily marks the notification prompt as already shown and uses only the supplied Sony audio. On Android 10 and newer it creates two pending, unpublished MediaStore files. The first is a Sony MP3 with a generated 1024-pixel JPEG cover. The runner inserts the pending row into the Tracks list without requesting broad storage access, presses the Play softkey with the service stopped, checks the clock and cover, pauses and deletes the file. It retries the missing track before starting bundled music. The second file tests a direct service request for a MediaStore AAC track. Only the test's own rows are deleted. It removes the test queue and restores the prompt flag in cleanup. A process crash can prevent cleanup, which is why the test requires a disposable fixture.

Run `python -B fidelity/media-native-tests/check_art.py` from the launcher root with Android SDK 35. This host test compiles the production artwork code against the SDK, then substitutes framework classes that simulate thumbnail, source, decode and cleanup errors. It checks the byte limit before extraction, cleanup and a successful thumbnail retry. No actual memory exhaustion is needed.

On Android 16, v0.42.0 passed 64 playback checks. The cold start via Tracks showed the expected cover, advanced the playback clock and paused. Retrying the removed file displayed an error and playing the next bundled song succeeded. Audio output was muted. The test does not identify the original handset exception or measure audible playback.

On an Android 9 emulator, pressing Centre on the first bundled song in v0.36.0 terminated the Sony audio thread with an `IllegalStateException` in `MediaPlayer.native_enableDeviceCallback`. The same test passed 37 checks on v0.37.0 after moving routing registration into the prepared callback. On Android 16 both builds passed all 41 checks, including playback from a pending MediaStore row.

These tests exercise app and platform state. They cannot establish sound quality, Bluetooth routing or OEM audio effects.

For v0.10.0, [clock checks](../fidelity/settings-native.md) cover all minutes of the day, field order, leap years and daylight-saving transitions. DisplayDeviceTest checks partial-entry recovery, the local format preferences, canceled Android changes and physical pressed-softkey feedback. [ShellImprovementsDeviceTest](../fidelity/shell-improvements-device-tests.md) exercises the synthetic phonebook and recipient workflows. The synthetic rows do not exercise Android contact access or live messaging.

For v0.9.0, see [Activity menu](../fidelity/activity-native.md), [Demo tour](../fidelity/demo-native.md), [Display](../fidelity/display-native.md) and [File manager](../fidelity/files-native.md). ActivityDeviceTest and DisplayDeviceTest export synthetic fixtures to private activity-checks and display-checks directories. The storage category example uses six temporary folders. The popup test supplies focus and event samples. The browser test intercepts all three outgoing routes.

For v0.8.0, see [standby shortcuts](../fidelity/shortcuts-native.md), [picture controls](../fidelity/files-native.md), [theme imports](../fidelity/thm-import.md) and [wallpaper framing](../fidelity/display-native.md). Run DisplayDeviceTest on a disposable emulator. The fixture temporarily changes one standby assignment and the Android app layout preference, restores both in a finally block and intercepts the external app launch.

For the v0.7.0 Display and wallpaper checks see [Display validation](../fidelity/display-native.md). The single Back navigation introduced in v0.6.0 supersedes earlier held-Back behavior in the historical reports below.

## Integrated local build, 2026-12-12

This debug APK retains the preview version label. Identify it by SHA-256
`13ebd0d6b9c5c6b6753a7fbba66e1cb5a4a87875a004ef215f4d334ff1aa0c27`.
Gradle 9.5 assembled the app and instrumentation APKs offline. Lint reported
zero errors and 39 warnings. APK v2 signature verification passed. All eight
prepared Java ME files matched their APK entries.

K770_verify36 booted on API 36. The existing API 26 AVD failed during vendor
policy initialization and was preserved. Device panel attachment timed out.
Project instrumentation receipts are under artifacts/android-launcher/device/api36-*.
Install both APKs on a disposable emulator with no default roles or granted
sensitive permissions. These tests can create local drafts and caches.

```powershell
adb -s <serial> shell am instrument -w dev.k770.launcher.test/dev.k770.nativeui.IntegratedAppsDeviceTest
```

| Runner | Result |
| --- | --- |
| IntegratedAppsDeviceTest | VideoDJ timeline twice, MusicDJ insertion, Email accounts, MMS settings and composition, SMS conversion with text and recipient, Games and Applications |
| SonyShellDeviceTest | 1,654 checks on the final run, zero failing groups, including held Menu on displayed Send review |
| ShellImprovementsDeviceTest | 527 checks, zero failing groups |
| OriginalResourceDeviceTest | 408 checks, including independent standby pixels |
| jme.JmeStartupDeviceTest | All four packaged suites produced frames and accepted Down and Select through the runtime |
| videodj.VideoDjDeviceTest | Silent export, transcode and cleanup passed during integration before the final UI changes |

See individual fidelity notes for fixture boundaries. No real call,
carrier message or external email was sent. The source census and these
bounded tests cannot establish whole-screen or complete menu parity.

## Historical validation, 2026-12-11

This covers the native original-resource application in `native-shell`. The old widget/artwork prototype is historical and its tests do not establish original fidelity.

## Firmware-guided application corrections, v0.4.0

The owner confirms Shizuku **settings compatibility mode** connects on the Qin
F22/Android11. This is connection feedback, not verified handset write/readback.
The owner then reported almost all native screens inaccurate and explicitly
required studying the original running firmware. The development oracle was
replayed through physical keys; the native Android product still executes no
firmware. Original run05 closed normally with unchanged source flash,98 captures
and79 recorded actions. A queued extra key accidentally selected Send inside
the original Flight-only guest: its original UI queued Outbox(1). No Android or
carrier message was sent; the guest was discarded without a successor image.
This attempt is retained rather than described as zero Send attempts.

Recovered behavior now replaces the generic SMS composer: four-choice Write
new, body first, Send to, Phone number, Send message review, the six-entry
T9-Off More panel, three-choice exit, and the first visible7x7 symbol page.
Exact original panels/context/mode/popup/palette assets and source tables are
used. Thirty-seven literal symbols insert;12 private pictograms remain guarded
until transport conversion is proved. Original # begins with SPACE; the initial
newline interpretation was disproved and corrected. See the [firmware study](../fidelity/editor-firmware-study/README.md).

Actual isolated API26 `ShellImprovementsDeviceTest` passes **530 checks,
zero failing groups**, with ten synthetic native240x320 PNG diagnostics.
It covers wrapped/Unicode/sentence-case/separator input, exact original icon
positions, popup and More background/blank-softkey recovery, safe composer and
exit/review/palette restore, local SMS settings, read-only injected Profiles,
and empty local playlist workflows. Personal roles/permissions/preferences are
preserved. No Android Send, Save-draft/discard, profile Apply, playback or
permission/role enrollment is selected. This runner does not qualify carrier
or hardware operation, real media playback, real profile writes, or Android11.

Earlier test failures remain in receipts:243checks/one failed group exposed
generic caret24 vs intended21;520checks/five failed raster groups exposed the
fixture composing directly into RGB565 instead of final ARGB conversion. The
fixture was corrected using independent raw THM pixels and actual exported
values. Subsequent528 and final530 runs pass. The product also clears original
softkey background before popup labels to remove an underlying Back label.

Host checks pass:735 Messages checks (including exact98-byte palette source),
118 Profiles checks,63735 media-model checks,34764 original-document assertions
and3404 navigation checks. App/test assembly and lint pass with0 errors and32
warnings. Warnings are retained, not suppressed.

Final API26 regressions additionally pass28 Back/Shizuku recovery checks,
9 callback/provider SMS checks without modem dispatch, and408 original-resource
checks. Existing Shizuku authorization and phone/SMS roles are retained.
Final APK v2 signature verifies; SHA256:
`45b33fdf582bc4d79b4b4b408aa7c3cb51ba1fcf8220819723cc5663f9fcbf31`.

Direct exported-frame comparison in `fidelity-improvements-04/comparison.json`
finds62598/62880 exact blank SMS body pixels; the full Aa indicator and blank
caret probes match. Typed-A body has62515/62880 exact pixels. A caret-free
original-font probe supports size25/x12/baseline92 over the prior placement;
native raster edges remain different. The Name field/caret region improved to
4549/4752 exact pixels after size25 label correction. Comparisons exclude actual
Android status/time where stated, and synthetic text/caret blink differences
remain explicit. These are bounded observations, not whole-screen1:1 acceptance.

Receipts: `artifacts/android-launcher/device/shell-improvements-0.4.0-final.txt`,
`messages-firmware-host.txt`, `navigation-0.4.0.txt`, `build-0.4.0-final.txt`, and
`fidelity-improvements-04/` under the project Android artifacts directory.
Shared corrections, firmware provenance and limitations are in
[shared-ui-corrections.md](../fidelity/shared-ui-corrections.md). Seven named
profiles, app-local SMS settings and persistent playlists are functional subsets;
complete firmware defaults, MMS/email, T9, editor submenus/contact lookup,
MusicDJ/VideoDJ and original Java applications remain incomplete.

## Direct settings compatibility patch, v0.3.2

User confirms v0.3.1 still times out on the Qin F22/Android11 despite Shizuku
running and authorization granted. A separate service process is now optional
for the validated stored-setting operations. After service startup failure or
timeout, the app probes Android's settings Binder through Shizuku and identifies
a successful settings-only compatibility connection. This bypasses ADB/command
executables and custom process startup. It does not bypass Android/OEM policy.
Manual clock, privileged radio and APN operations remain unsupported in this mode.

Actual API26 checks with Shizuku13.6.0.r1086.2650830c:

- **17 direct settings checks passed**: read actual brightness, reject invalid
  names/values, actual direct privileged change, independent Android API readback,
  original-value restoration, honest unsupported actions, forced stalled service
  startup recovering through the real direct Binder, and stale callback rejection.
- **28 existing recovery checks passed**: physical short/held Back timing, retry,
  connection lifecycle and busy-page recovery.

Both runners finish with `INSTRUMENTATION_CODE:-1`. App/test assembly and lint
pass; APK v2 signature verifies. Direct test changes only one disposable brightness
step and restores it in finally. It requires existing Shizuku approval; the first
test precondition failed before the app was foregrounded and was corrected to
wait for normal foreground Binder delivery. No role/radio/manual clock/APN changes.

APK SHA256: `1342747d50959d5d7ecbe7011e4c5a40503422911ff6858a735ebc524e9863b2`.
Receipts: `artifacts/android-launcher/device/sony-direct-settings-final.txt` and
`sony-shell-recovery-compat.txt`. F22/Android11 behavior remains unverified.
See [compatibility details](../fidelity/settings-native.md).

## Back and Shizuku recovery patch, v0.3.1

User report: Qin F22/Android11, Shizuku13.6.0.r1086.2650830c; stuck connection
text and difficult menu exit. Held Back now dispatches logical Back at650ms
while still down, suppresses the short RSK action and suppresses repeat/release
duplicates. The common handler is used in launcher/phone/imaging/video and
cancels on pause/focus loss.

Shizuku changes no longer disappear while a settings page is busy. Binding has
a12second deadline, Retry, attempt identity checks for late connect/disconnect,
and recoverable null/invalid Binder handling. Activity cleanup detaches only its
connection rather than removing the shared user-service process. User-service
version2 replaces cached version1 code.

`ShellRecoveryDeviceTest` passed **28 checks**, `INSTRUMENTATION_CODE:-1`, on
the existing API26 AVD with the exact reported Shizuku version. It tests short
and held Back before release in a native number editor, repeat/cancel behavior,
missing/late/disconnected/null binding, retry, the busy-page race, real approved
Shizuku binding, live Binder response and preservation of a replacement client
after old-client destruction. No settings values, permissions, phone/SMS roles,
calls or sends were changed. Initial runner failures were synthetic Binder
descriptor and API26 test-interface issues; final fixture uses a real descriptor
and invokes its own null-binding handler without requiring Android28.

Final app/test assembly and lint pass (0errors/32warnings); APK v2 signature
verifies. APK SHA256:
`2153f2c5ebb594d87b0484d3599426ab3bb189b10710e812a6aa8ec49afa6144`.
Receipt: `artifacts/android-launcher/device/sony-shell-recovery-final.txt`.
The updated app was opened through the Device panel; key/timing/failure tests
run in the project instrumentation runner. Actual Qin/Android11 qualification
is still open. Earlier app availability and fidelity gaps remain unchanged.

## Native application integration, 2026-12-12

The current working source adds native phone, SMS, imaging/browser, media,
organizer, scoped files, settings/Shizuku, Code memo and RSS applications. Qin short
Menu maps to LSK and short Back to RSK; hold Menu opens launcher options and
hold Back navigates back. Actions occur on release to protect held Send/Call.
The public v0.2.0 preview predates these changes.

The saved integrated shell runner passed **1,589 checks, zero failing groups**
on the disposable API26 AVD before phone/SMS role enrollment. It intercepts
outgoing activities and checks denied-permission surfaces, original resource
rendering, editor/key behavior, routes and recreation. It does not test real
application functions; it must not be rerun on a configured personal phone by
revoking roles or permissions to meet its fixture assumptions.

Separate direct tests on the same isolated virtual modem enrolled the default
phone and SMS roles through Android consent. Native InCallService/CallActivity
handled incoming ring, answer, hold/retrieve and End; native outgoing dialing
reached the virtual modem and disconnected. Inbound injected SMS appeared unread
in the native inbox and opened with its exact body and Read state. No external
call or carrier message was placed.

The first outbound SMS exposed a bug: reading BroadcastReceiver.getResultCode()
after goAsync() loses the broadcast result and produced a false failure (0).
The receiver now captures the result before detaching. Native composer Send
then produced a successful virtual-modem callback, and native Sent messages
showed the exact fixture body with **Sent; delivery unconfirmed**. Carrier
delivery remains unproved. A dedicated callback-only instrumentation test also
checks real PendingIntent multipart aggregation and provider state without
dispatching any modem message. Its initial cleanup URI failure was a test
fixture issue. Final rerun passed **9 checks**, including deletion of only the
synthetic fixture and tracking, with `INSTRUMENTATION_CODE: -1`.

Code memo passed **70 device checks** using the real AndroidKeyStore wrapper
and isolated ciphertext paths: create/unlock/save/passcode change, corruption
preservation, atomic-write failure, native lifecycle locking, stale-worker
cancellation and host entry/exit screenshot protection. Existing vault files
were untouched; the fixed app keystore alias was retained. Full Activity
recreation of the restored host's screenshot flag and exact visual fidelity
remain untested.

Native RSS was exercised through physical keys against a loopback-only feed:
subscription save, explicit refresh, two exact articles, read markers, cached
reading after process restart with server stopped, failed-refresh cache
preservation, Delete No and Delete Yes. The own-browser article link exposed
a missing WebView provider on this AVD. Browser startup now shows a usable
native unavailable screen; that screen and Back return passed on-device.
Web page rendering was not tested because the provider is absent. Test feed,
server and ADB reverse were cleaned up. Host RSS tests passed62 checks.

Final app/test APK assembly, lint(**0 errors/32 warnings**) and v2 signature
verification passed. Final original-resource runner passed **408 checks**.
Local development APK SHA256:
`075aefa2f353bc8864412b4ec2ac620e600706cd95d453cbc8854baee99226c7`.
This build is the candidate for `v0.3.0-shell-preview`; the older
`v0.2.0-native-preview` predates the native application integration.

Official Shizuku manager 13.6.0 with API/provider13.1.5 was enrolled explicitly.
The native settings service ran as shell UID; brightness changed from102 to13,
actual system readback was13, and restoration requested102. Radio/time/APN
mutations, root access and OEM compatibility are not established by this test.

Receipts: `artifacts/android-launcher/device/sony-shell-02.txt`,
`sony-native-services.json`, `sony-sms-status-regression-final.txt`,
`sony-codememo-01.txt`, native RSS/SMS PNGs,
and `artifacts/android-launcher/shizuku-device-test/verification.json`.
Phone audio/DTMF sound, locked-screen behavior, real carrier services, actual
Qin controls, complete app command coverage and original pixel fidelity remain
open. See the [application census](../fidelity/app-scope/README.md).

## Local build

JDK17.0.21, installed Gradle9.5.0, AGP9.3.1 and SDK35. `Build-Launcher.ps1` builds only `native-shell`: debug APK, instrumentation APK and lint. No runtime libraries, native libraries, executable firmware or GitHub Actions.

The earlier resource preview had zero lint errors and20 warnings. Current native application-shell build/lint status and local APK hash are recorded above. The APK is debug signed for development distribution.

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
