# Native settings implementation

`dev.k770.nativeui.settings.SonySettingsApp(SonyUi)` implements `SonyApp`, with
`appId() == "settings"`. `supports(String)` identifies the exact entries below.
It uses the common 240x320 original-font/theme `SonyUi.list`, `message` and
`editor` primitives. Original leaf titles are resolved from the actual
`sony/fs/tpa/preset/system/menu/menu.ml` labels and packed original resources;
additional Android control/status labels describe adaptations explicitly.
The existing five-tab menu and its tab geometry remain owned by the launcher.
These are native Android implementations under the original visual shell, not
recovered firmware implementations of the individual settings applications.

## Connections, Bluetooth and answering

The launcher registers dedicated modules before the settings fallback.
[Bluetooth](bluetooth-native-tests/README.md) provides paired, connected
audio and handsfree lists plus visibility status. Android owns pairing.
The [answer module](answer-native-tests/README.md) stores call preferences.
[Light](light-native-tests/README.md) lives under Organizer.

The connections module maps 35 exact menu IDs to the original titles,
contextual help, read-only reports and explicit system actions. The
[status reader](network-snapshot-tests/README.md) uses existing grants and
runs off the UI thread. A generation counter rejects late results after
leaving a report. A restored report refreshes without reopening settings.

Call forwarding, barring, waiting and caller ID all go to Android call
settings. There is no direct network command. Allowed callers points to
Do Not Disturb interruption rules. USB information covers charging and host
devices. The USB notification may be the only way to choose file transfer.
SIM toolkit targets system launchers in the Android STK packages. Vendor
variants may be unavailable. Other destinations include Android account
sync, data access points, mobile networks, tethering, security, device
management, update information and voice commands. Some use a related
parent page if the specific action is absent. New connection actions
resolve exported system handlers with no number, subscription or command
extras. Status and action descriptions are in English.

On an isolated Android 16 AVD, `ConnectionsDeviceTest` exercised all 35
routes and intercepted system launches before dispatch. It checked the
actual package resolver for 13 system destinations. Use the Android
mobile network list for SIMs. The SIM preference action opens onboarding
on that image. USB preferences, voice command and SIM toolkit handlers
depend on the device. Only synthetic reports and Bluetooth data appear
in the walkthrough.

The original reference run shows the Connectivity menu at steps 055-067.
Several entries were disabled in Flight mode. These Android pages are
adaptations using the shared Sony layout. The reports, service listings
and Android-specific rows are new.

## Setup wizard, phone language and startup mode

The original menu exposes Settings download, Basic setup and Tips and tricks.
The first opens an explanation and explicit Android links. No request goes to a
legacy Sony server. The middle entry opens the measured five-stage wizard
after language selection. Set a time or date with the existing keypad editor.
Save brings up a separate Android write confirmation. Back cancels the draft.
Rotation restores the editor and drops pending confirmations. The SIM step
offers Android Contacts for a user-directed import. It reads no SIM records.

The original reference run in artifacts/android-launcher/setup14 used the
offline compatibility image, synthetic SIM and physical input. Both source
hashes were unchanged. The burst named question caught the final language
rows appearing and then the first progress strip. The frame called returned
shows the completion message after the Clear lesson. Capture labels during
a transition can lead the displayed state. Compare their pixels before
assigning a screen. Retained native-offline-settings-followup/first frames
068 through 077 supply the settled wizard and frames 090 through 094 show
the startup preference. See [the animation study](setup-art-tests/README.md).

The D-pad controls the Phone language selector from Basic setup or Language.
The separate Language entry also retains the Android app locale via More.
[Original language packs](language-native.md) cover nested menu names, help,
resource-backed softkeys, wizard prompts, Tips and status labels. Tips rewrap
translated paragraphs and recalculate scrolling and icon centres. The layout
retains the original physical left and right softkeys. Full RTL mirroring,
input dictionaries and translation of every Android adaptation remain open.
The extra Azerbaijani pack is present in the filesystem and absent from the
six captured choices. According to SIM approximates language using Android's
SIM country code with English fallback. The launcher checks it on selection
and a cold resource load. The default stays English.

General > Flight mode stores a launcher preference. Its default is off.
The first fresh MAIN launch in a process may display the Start phone screen.
Restoration, an incoming intent or queued user input takes priority. The
original research/home-startup/templates/chooser.ppm places the 60 by 45
bank icons 60170 and 60169 at (4,71) and (4,135). Android signal, battery
and mode determine live status. Selecting the opposite state requires an
explicit settings handoff. No launcher start writes a radio setting.
More on the preference screen retains the previous explicit radio controls.

[Phone status](status-native.md) now owns Settings_Status_Id before the
generic settings controller. Its Settings action keeps the former controls.

## Time and date on a keypad

Open Settings > General > Time & date. Left and Right select a field. Up and Down step its value. Type two digits per field, including the numeric month, and four digits for a full year. In 12-hour mode use Up or Down to switch am and pm, or enter 1 for am and 2 for pm. The right softkey opens Format. Time format follows Android initially. The launcher can use 12 hours or 24 hours independently. The date picker offers 13 patterns. Choosing a format changes the launcher immediately, including standby, clock preview and status time. It does not write Android settings.

Save opens a separate Android clock confirmation. The hash key opens automatic time and access options. The region picker groups Android IDs by their current GMT offset. Select a region to see the proposed local time before confirming. Repeated confirm keys are ignored and a saved draft never replays a pending write. Nonexistent or ambiguous local times at daylight-saving transitions are rejected. Daylight saving shows the actual state and explains the region rule. Android controls the transition.

Original settings/first frames 010 and 011 and settings/second 005 through 014 show the Input2 sheet at y64, a 110 by 80 icon at (10,80), field selection and Format. The clock uses bank 60204 and the calendar uses 60203. Comparing Android LCD exports with the captured 13:47 and 02-Dec-2026 drafts matched all 2513 and 3079 opaque icon pixels respectively. The full 240 by 96 upper artwork strips matched 22146 and 22048 of 23040 pixels. Text rasterization, exact focus timing and translucent edges remain approximate. Date patterns come from original English slots 2184 through 2190, 2230, 2231, 2292, 2295, 2297 and 2298. Choice order and the Android default entry are adaptations.

Run `python android-launcher/fidelity/settings-native-tests/verify_settings.py` from the full project for the API 35 compile and host checks. The DisplayDeviceTest instrumentation saves and restores launcher format choices and cancels all Android write prompts. Actual Android clock changes and privileged service availability are unverified.

## Native controls

| Original entry ID | Operation and actual readback |
| --- | --- |
| `Settings_Sounds_RingVolume_Id` | Android ring stream volume, actual device min/max range; `getStreamVolume` after `setStreamVolume`. |
| `Sound_SetSilentMode_Id` | Android normal/vibrate/silent ringer mode, read after setting. DND restrictions can require explicit access enrollment. `SelectProfile_Id` now routes first to the dedicated [seven-name Profiles module](profiles-native.md); the older settings handler is a secondary fallback. |
| `Settings_Sounds_SetRingSignal_Id` | Android ringtone catalog through `RingtoneManager`; normal Android API changes the default ringtone, including silent, and reads the default URI back. Requires Modify system settings. |
| `Settings_Sounds_SetMessageAlert_Id` | Same catalog/readback for Android's default notification tone. Individual app/channel notification sounds can override this default. |
| `Settings_Vibrator_Id` | Actual ring-vibration setting, haptic-feedback setting, and vibrate-only ringer mode. OEMs may ignore legacy ring-vibration policy. |
| `Settings_KeySound_Id` | Android `sound_effects_enabled`, read after write; Android UI effects policy does not install firmware keypad audio. |
| `Settings_Brightness_Id` | Native controls for brightness 1..255 and auto-brightness, with related screen timeout and global rotation options. Automatic/OEM brightness can override the stored level. |
| `Settings_ScreenSaver_Id` | The idle module owns the screen saver. Its Screen timeout option opens Android sleep duration controls from 15 seconds to 30 minutes. |
| `Settings_AutoKeylock_Id` | The separate [standby keypad guard](keypad-native.md) handles On and Off. This only blocks accidental launcher keypad actions. |
| `UIPhonelock_Id` | Real Keyguard configured/locked state and secure lock delay 0..30 minutes after screen off. Shizuku is required for the secure setting. Does not remove, configure or bypass credentials, and device policy may override the delay. |
| `MenuItem_Clock_SetTime` | Field editor with a separate format picker. Explicit confirmation and Shizuku are required to change Android time. Automatic time must be off. |
| `MenuItem_Clock_SetDate` | Field editor in the selected order. A confirmed change preserves local time and validates calendar dates, DST transitions and the 2000 to 2099 backend range. |
| `MenuItem_Clock_SetTimeZone` | Select a current GMT offset and then a region. The confirmation shows the region ID and proposed local time. Shizuku verifies the change with persist.sys.timezone. |
| `MenuItem_Clock_Nitz` | Automatic time zone Off or On, with a separate confirmation. More also offers automatic time and access settings. |
| `Settings_SetLanguage_Id` | Original phone language selector. More retains the separate Android 13+ per-app locale via `LocaleManager`. |
| `FlightMode_Id` | Startup menu preference. More retains Android airplane mode status and the Shizuku toggle with a separate confirmation. |
| `MenuItem_Bt_Activation` | Real adapter state and Bluetooth on/off. Normal Android API before Android 13 where permitted; Shizuku otherwise. Nearby devices consent is explicit on Android 12+. |
| `MenuItem_Bt_PhoneName` | Sony multi-tap editor and public Bluetooth adapter rename. Reports request acceptance and the immediately observed name separately because adapter changes can be asynchronous. |
| `UINW_PS_PREF_SERVICE` | Actual default-subscription mobile-data status/toggle and network information. Shizuku toggle, explicit confirmation. No SIM-specific policy is invented. |
| `InternetAccount`, `WAP_ProfileSettings` | Access points opens Android settings. Account status shows a read-only count from the APN provider where permitted. Falls back to a fixed Shizuku query of APN IDs only. Permission denial, unreadable provider output and output limit are reported; no credentials or APN writes. |
| `Settings_Status_Id` | Actual build/model/API/security patch, uptime, effective Android app locale, time zone and battery. Native links to Wi-Fi, mobile data, Bluetooth, airplane mode, global rotation, screen timeout and access setup. |
| `Settings_Battery_Id` | Actual sticky battery broadcast: percentage, Android status/plug type, temperature and voltage. |

The `Settings_Status_Id` Wi-Fi control uses public APIs on Android 8/9 and
Shizuku on Android 10+. Global rotation exposes both auto-rotate and the stored
0/90/180/270-degree user rotation. The original LCD keeps its portrait layout;
Android and individual apps may override global rotation.

## Native information and honest limitations

These original IDs are handled as read-only information or explicit limitations:

| Original entry IDs | Displayed behavior |
| --- | --- |
| `MenuItem_Clock_SetDST` | Current real zone and DST state; Android derives DST from its zone rules and has no separate supported DST switch. |
| `Settings_InputLanguage_Id` | Actual Android default input-method component and explanation that the bundled Sony multi-tap groups are independent. |
| `Settings_Sounds_IncreasingRingSignal_Id` | No supported Android public/shell equivalent; no synthetic saved switch. |
| `MenuItem_Bt_Multilink` | Adapter state and unsupported Sony power policy. |
| `UINW_PS_SMS_PREF_BEARER`, `JavaSettings`, `Streaming_MediaPlayer` | Network information only. Bearer selection and Java or streaming profiles are unavailable. |

Unknown IDs return `false` from `open`; no unrelated apps or original call/SMS
settings are swallowed by a broad prefix match. The launcher route `ShellSetup` remains available.

## Access and lifecycle

`ShellSetup` is a native Access list. Only explicit user selection opens
Android's required consent panels: Modify system settings and Do Not Disturb
access. Nearby devices and phone-state access use runtime permission requests.
The connection screens also offer the Android destinations described above.

Request codes: `7720` Nearby devices, `7721` special access activity result,
`7722` Shizuku's own permission callback, `7723` phone state. The launcher must
forward `activityResult`, `permissionResult`, resume/pause/destroy, and saved
state to the active `SonyApp`. Opening a screen does not request permissions.

Backend reads, provider queries, mutations and Shizuku Binder work run on
dedicated single workers. Rendering and physical-key editor changes run on the
UI thread. Logical LSK/SELECT activates, RSK/BACK goes back, and UP/DOWN
navigates/scrolls. Raw Qin keycodes are owned by the launcher. Native result
screens show actual readback or Android's error; radio changes additionally
require a separate Yes/Back Sony confirmation and distinguish requested state
from observed asynchronous adapter/modem state. All pending actions stop being
interactive while their worker runs. Returning to a control refreshes it.
Date/time and Bluetooth-name drafts survive saved-state recreation; writes and
confirmation actions are never replayed on restore.

## Privileged boundary

Official Maven dependencies, verified against Maven Central metadata:

```groovy
implementation 'dev.rikka.shizuku:api:13.1.5'
implementation 'dev.rikka.shizuku:provider:13.1.5'
```

The parent enables AIDL and AndroidX annotation support and registers the official
`rikka.shizuku.ShizukuProvider` with `${applicationId}.shizuku`, exported/enabled,
`multiprocess=false`, protected by `android.permission.INTERACT_ACROSS_USERS_FULL`.
`SettingsUserService` is a Shizuku-loaded Binder class, not an exported Android
Service. It needs no service manifest entry. There are no intent-supplied
commands. The optional service uses non-daemon mode; Activity cleanup unregisters
listeners and detaches only that client. It does not kill a service another
Activity is using. Shizuku owns process cleanup when the application dies.
Connections time out after12seconds, offer Retry, and reject late callbacks
from an expired attempt. A connection change arriving while a settings page
loads is queued for refresh rather than dropped. User-service version2 refreshes
the previously cached version1 implementation. It requires Shizuku server API 12+;
permission and service connection begin only after explicit Allow/Connect.

### OEM compatibility connection (v0.3.2)

If the separate user service fails or does not bind within12seconds, the app
tests a direct settings connection using the already-authorized Shizuku Binder.
It sends only validated settings get/put operations to Android's `settings`
service using the framework shell-command Binder protocol. It does not launch
ADB, `app_process`, `settings`, `cmd`, or a new privileged application process.
The handshake reads brightness only; connecting never changes a setting.

This mode supports the existing11-key `SettingsPolicy` allowlist: brightness/
mode, screen timeout, auto-rotation/user rotation, key sounds, haptic feedback,
ring vibration, automatic time/time zone, and secure lock delay. It checks real
readback after each write. Android/OEM policy may still reject individual changes.
Manual clock/time zone changes, privileged radio toggles and APN queries return
an explicit unsupported result in this mode. Normal public-API controls remain
independent. Successful compatibility mode is labeled in the native status page.

Calls are off the UI thread, bounded to5seconds each, with two transaction
workers and8KiB output. A timed-out Binder call cannot be assumed canceled on
the server; the error asks the user to check the current value before retrying.
Late callbacks from the failed user service cannot replace or disconnect the
working compatibility connection.

Rationale: [upstream Shizuku13.6 issue1171](https://github.com/RikkaApps/Shizuku/issues/1171)
documents authorized clients whose user-service startup fails under OEM/MediaTek
framework changes. This is a plausible explanation for the reported F22, not a
confirmed handset diagnosis. Protocol reference: [Android11 BinderProxy.shellCommand](https://android.googlesource.com/platform/frameworks/base/+/refs/tags/android-11.0.0_r1/core/java/android/os/BinderProxy.java)
and [SettingsService](https://android.googlesource.com/platform/frameworks/base/+/refs/tags/android-11.0.0_r1/packages/SettingsProvider/src/com/android/providers/settings/SettingsService.java).

`DirectSettingsDeviceTest` passed17checks on API26 with the same Shizuku13.6
manager: actual direct read/write/readback, independently confirmed brightness
change and restoration, invalid setting/value rejection, explicit unsupported
operations, and a deliberately stalled user-service connection recovering through
the real direct Binder. Existing recovery28checks also pass. No authorization
or role changes were requested; no radio/manual-time/APN action was performed.
The runner's initial foreground/Binder-delivery precondition was corrected; a
successful API26 test does not establish F22/Android11 execution.

`ISettingsService.aidl` uses explicit IDs for every method, including the
Shizuku-required destroy transaction:

| AIDL method | Explicit ID | Allowed operation |
| --- | --- | --- |
| `readValues()` | 0 | Read only the fixed settings allowlist. |
| `writeSetting(name,value)` | 1 | Validate namespace, key and numeric range, write, then compare actual provider readback. |
| `setRadio(radio,enabled)` | 2 | Only `wifi`, `bluetooth`, `data`, `airplane`; fixed Android service command/arguments. Returns actual provider state, which may lag. |
| `setClock(epochMillis)` | 3 | Only 2000..2099, auto-time must already be off; fixed `cmd alarm set-time`; verify actual clock. |
| `setTimeZone(zoneId)` | 4 | Only a real `TimeZone.getAvailableIDs()` member, auto-zone must already be off; fixed `cmd alarm set-timezone`; verify actual property. |
| `apnCount()` | 5 | Fixed read-only `content://telephony/carriers` query projecting `_id`, count actual result rows or report denial/limit. |
| `destroy()` | 16777114 | Exit only this dedicated user-service process, as specified by Shizuku. |

The setting allowlist is `screen_brightness` (1..255),
`screen_brightness_mode` (0/1), `screen_off_timeout` (15000..1800000),
`accelerometer_rotation` (0/1), `user_rotation` (0..3),
`sound_effects_enabled`, `haptic_feedback_enabled`, `vibrate_when_ringing`,
`auto_time`, `auto_time_zone` (all 0/1), and
`lock_screen_lock_after_timeout` (0..1800000). System/secure writes explicitly
target Android's current user. Global radio/time state remains device-wide.

Every command uses fixed absolute executables and argument arrays via
`ProcessBuilder`; no `sh`, `su`, command interpolation, arbitrary executable,
arbitrary provider URI or arbitrary setting namespace/key is accepted. Each
subprocess has a four-second limit and an 8 KiB output limit. Output drains on
a separate thread; truncation fails rather than producing a partial APN count.
`readValues()` can require up to eleven bounded reads. Shizuku authorization is
not treated as proof that an OEM permits a given operation. Root versus shell,
carrier rules, device management and Android releases can reject individual
controls, and those failures remain native messages.

## Validation and remaining qualification

Run without touching a device:

```powershell
python android-launcher/fidelity/settings-native-tests/verify_settings.py
```

Confirmed locally: all 43 original IDs exist in the actual asset; real AIDL
generation succeeds against the installed API 35 framework; owned Java and the
necessary actual Sony UI/resource dependencies compile with Java 8 source/target,
API 35 and the existing official Shizuku 13.1.5 AARs. The standalone classpath
omits optional AndroidX annotations, producing annotation/bootstrap warnings;
the parent Gradle build owns the complete dependency graph. The host test passes
2,276 assertions, including forbidden settings/commands, numeric boundary values,
null/control/unicode/injection inputs, radio names, real zone IDs and clock limits.
Temporary compile outputs are removed by the test script.

No device actions, radio changes, permission requests, phone/SMS role changes,
or actual privileged writes were performed during this work. APK integration,
rendered-device UI, Qin physical input and real OEM/Shizuku operations require
parent validation. A safe first device pass can inspect status/control pages
without granting access or selecting mutation options; compile success is not
device-operation proof.

Official references consulted:

- [Shizuku API guide and UserService lifecycle](https://github.com/RikkaApps/Shizuku-API/blob/master/README.md).
- [Official Shizuku API source](https://github.com/RikkaApps/Shizuku-API/blob/master/api/src/main/java/rikka/shizuku/Shizuku.java).
- [Official provider manifest example](https://github.com/RikkaApps/Shizuku-API/blob/master/demo/src/main/AndroidManifest.xml).
- [Maven Central API metadata](https://repo.maven.apache.org/maven2/dev/rikka/shizuku/api/maven-metadata.xml).
- [AOSP Android 12 alarm shell implementation](https://github.com/aosp-mirror/platform_frameworks_base/blob/android-12.0.0_r1/apex/jobscheduler/service/java/com/android/server/alarm/AlarmManagerService.java), confirming `set-time` and `set-timezone` arguments. OEM command availability remains subject to device checks.

## Time & cost

The menu follows settings-deep-b steps 265 and 271. It lists Call timers,
Messages counter and Data counters. The XML also declares Call costs,
absent from those two captures, so the profile omits it. The first two
entries use the [history counters](counter-tests/README.md).

The Data counters panel follows steps 272 and 273, with two scroll
positions. Android TrafficStats reports sent and received bytes across
mobile interfaces since boot. The upper group subtracts readings taken
at page entry or at the last in-page reset. Closing and reopening starts
a new sample. The time values measure elapsed time, including sleep.
No modem session history or billing data is inferred. Unsupported or
decreasing readings show Unavailable. More also offers the Android
data usage screen when the OS exposes it.

Run the integrated test on a disposable Android emulator with the paired
debug and instrumentation APKs installed. Use
`adb -s $serial shell am instrument -w dev.k770.launcher.test/dev.k770.nativeui.CallsDeviceTest`.
It runs the real controller and renderer with synthetic call, SMS and MMS
metadata, exercises stale and denied reads and checks draft handoffs.
It opens the production Data counters panel, reads totals and returns
without launching Android settings. No phone or SMS roles are enrolled.
