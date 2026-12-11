# Native Android boundary

`native-shell/src/main/java/dev/k770/nativeui/NativeAndroidBridge.java` is a
self-contained Java 8 / Android API 26+ handoff layer. It imports Android SDK and
Java platform classes only. It does not execute firmware or use QEMU. It does
not replace original menu labels, images, fonts, layout, navigation, visibility,
or replacement predicates. The original-resource shell owns those concerns.

## Host API

```java
NativeAndroidBridge bridge = new NativeAndroidBridge(activity);
List<NativeAndroidBridge.App> apps = bridge.apps();
// App: public final String label, packageName, componentId;
//      Drawable icon(); boolean launch();
boolean opened = bridge.open(originalEntryId, originalInternalHook);
boolean dialerOpened = bridge.dial(number);
boolean composerOpened = bridge.compose(recipient, body);
int battery = bridge.batteryPercent(); // 0..100; -1 means unavailable
boolean charging = bridge.isCharging(); // false also when unavailable
String network = bridge.networkLabel();
```

Create one bridge per Activity instance and discard it with that Activity. Its
`App` objects retain that bridge. Call action methods on the main thread. Refresh
the app list and status on resume; snapshots do not register ongoing listeners.
`componentId` is the flattened `ComponentName`, not a display label. Multiple
launcher activities in the same package remain separate; duplicate components
are removed. The list excludes this APK, non-exported, disabled, suspended, and
permission-protected activities inaccessible to this host, and sorts by locale
label with component identity as a tie breaker. `launch()` rechecks availability
and reports a disappeared/restricted app with a toast. Icon loading falls back
to the Android default activity icon after removal. Android icons belong only
in the Android application catalog, never in place of original Sony menu art.
The catalog covers the current user, not other users or work profiles.

The host must handle the original `Applications` and, if deliberately adopted,
`Games` entries as native catalog navigation using `apps()`. The bridge does not
own catalog UI or classify games. Calling `open()` for these IDs reports an
unsupported feature. Intercepting them must not bypass unresolved menu
visibility/replacement logic or imply a reconstruction of Sony's Java catalog.

`true` means an activity accepted the handoff or a picker opened. It does not
prove a call, message, alarm, setting change, or file operation happened. Every
unsupported action or exhausted handler chain returns `false` and shows a clear
toast; intermediate failed fallbacks do not toast. Picker cancellation is normal.

## Original IDs and deliberate adaptations

Source: `native-shell/src/main/assets/sony/fs/tpa/preset/system/menu/menu.ml`.
All 57 mapped IDs below occur as exact `element id` values with a direct
`<link type="internal"/>`. Those links have no named target text. Accept
`null`, empty/whitespace, or `"internal"` as the second `open()` argument.
An unknown nonempty hook is rejected; it is never interpreted as an Android
action, package, URL, or replacement ID. IDs are case sensitive with no aliases,
prefix matching, or whitespace normalization. These mappings are explicit
Android adaptations, not recovered firmware handler implementations.

The shell must resolve original navigation/visibility first and call `open()`
only for an activated leaf. A raw declaration is not evidence that the leaf
should be shown or enabled. In particular, the dynamic
`DesktopCallListLink_Hook_Id` is not treated as an alias for `Calls`.

| Exact original entry IDs | Android handoff / limitation |
| --- | --- |
| `Calls` | Call-log `ACTION_VIEW`; falls back to dialer if unavailable. No call-log reads. |
| `Phonebook` | Contacts `ACTION_VIEW`, then contacts app category. No contact reads. |
| `Msg_WriteNew` | `compose("", "")`: SMS `ACTION_SENDTO` with `smsto:`. |
| `Msg_Inbox` | Default SMS app launcher or messaging category. This opens the app; no portable inbox-folder selection exists. It never silently opens a new-message composer instead. |
| `Msg_Email_WriteNew` | `ACTION_SENDTO` with `mailto:`; user composes/sends. |
| `Msg_Email_Inbox` | Email app category; folder selection belongs to that app. |
| `Camera` | Still-camera app; image-capture intent fallback. No embedded camera or camera permission. |
| `InternetServices` | Browser app category, without inventing a Sony/carrier URL or opening a search site. |
| `MediaPlayer` | Music app category, legacy music-player action, then audio document picker. |
| `MediaPlayer_Video` | Video collection `ACTION_VIEW`, then video document picker. |
| `SoundRecorder` | Android record-sound activity; recording belongs to that app. |
| `FileManager` | Same-APK optional file activity, system `ACTION_VIEW` with `resource/folder`, then an explicit file-picker boundary described below. |
| `Menu_CalendarMain` | Calendar app category, then current-time calendar `ACTION_VIEW`. No calendar reads. |
| `MenuItem_SetTemporaryAlarm` | Show Android alarms. No alarm is silently created. |
| `Menu_Timer` | Show Android timers; timer editor fallback omits duration and sets `EXTRA_SKIP_UI=false`. Host needs normal `SET_ALARM` permission for the editor on enforcing clock apps. |
| `Application_Calculator_Id` | Same-APK optional calculator utility, then Android calculator app category. |
| `Menu_ViewNotes` | Same-APK optional notes utility; clearly unavailable without it. |
| `Menu_StopWatch` | Same-APK optional stopwatch utility; clearly unavailable without it. A timer or alarm list is not substituted. |
| `MenuItem_Clock_SetTime`, `MenuItem_Clock_SetDate`, `MenuItem_Clock_SetTimeZone`, `MenuItem_Clock_SetDST`, `MenuItem_Clock_Nitz` | Android date/time settings for user action; no automatic clock edits. |
| `Settings_SetLanguage_Id` | Android locale settings. |
| `Settings_InputLanguage_Id` | Android input-method settings. |
| `Settings_Sounds_RingVolume_Id`, `Settings_Sounds_SetRingSignal_Id`, `Sound_SetSilentMode_Id`, `Settings_Vibrator_Id`, `Settings_Sounds_SetMessageAlert_Id`, `Settings_KeySound_Id` | Android sound settings; these do not reproduce the individual Sony editors or toggle sound directly. |
| `Settings_Brightness_Id`, `Settings_ClockSize_Id` | Android display settings; no exact clock-size editor is promised. |
| `Settings_Background_Id` | Android wallpaper selection. Host canvas/theme handling remains independent. |
| `Settings_ScreenSaver_Id` | Android dream/screensaver settings. |
| `Settings_AutoKeylock_Id`, `UIPhonelock_Id`, `UISecurity_Certificates_Id` | Android security settings. No PIN, certificate, or lock state is read or changed. |
| `FlightMode_Id` | Android airplane-mode settings; no direct toggle. |
| `MenuItem_Bt_Activation`, `MenuItem_Bt_Visibility`, `MenuItem_Bt_MyDevices`, `MenuItem_Bt_Connected`, `MenuItem_Bt_Handsfree`, `MenuItem_Bt_PhoneName` | Android Bluetooth settings, without direct pairing, renaming, discovery, or adapter access. |
| `UINW_NET_NEW_SEARCH`, `UINW_NET_SELECT_NET`, `UINW_NET_SEARCH_MODE`, `UINW_NET_PREFERRED_LIST` | Android network-operator settings; no direct radio operation or guaranteed preferred-list editor. |
| `UINW_NET_SYSTEM_MODE_SWITCH` | Android mobile-network/roaming settings; user chooses available options. |
| `InternetAccount` | Android APN settings; credentials are not inspected. |
| `UINW_PS_DATA_COUNTERS` | Android data-usage settings. |
| `Settings_Synchronisation` | Android sync settings; no accounts are read. |
| `USB_Mass_Storage` | Android storage settings; does not enable legacy USB mass storage. |
| `Settings_Battery_Id` | Android battery-saver settings; does not reproduce Sony service information. |
| `Settings_Status_Id`, `Fota_Discovery_Id` | Android device/about settings. There is no portable public system-update action; update entry points depend on the device. |

Settings handoffs fall back to general Android settings if the specific action
has no permitted handler, including on older API levels or OEM variants. This
is a navigation fallback, not proof that the original option exists there.
Other application handoffs report unavailable if their documented fallbacks fail.

All other IDs remain unsupported unless the host implements original navigation
itself. In particular there is no invented action for Sony PlayNow/TrackID,
carrier web pages, RSS, SIM toolkit, FM radio, Java games, VideoDJ, PictureEditor,
MusicDJ, Code memo, tasks, hidden latest-photo selection, accessory/debug hooks,
voice control, reset, SIM locks, call forwarding/barring, or firmware-specific
message folders/settings. Unsupported does not authorize removal from the
original menu; the host must represent capabilities honestly.

## Files and optional same-APK utilities

No installed prototype package is assumed or queried. Optional reuse happens
only when the following class is loadable **inside the host APK** and is an
enabled Activity declared for the host package:

| Class | Contract |
| --- | --- |
| `dev.k770.launcher.FilesActivity` | Explicit same-package launch, no extras. |
| `dev.k770.launcher.ToolsActivity` | Explicit same-package launch, `"tool"` string extra: `"calculator"`, `"notes"`, or `"stopwatch"`. |

The parent chooses whether to compile these activities and their dependencies
as a library/source integration and declare them non-exported. The native module
has no Java/build dependency on them. Their Android utility UI is an adaptation,
not evidence of original Sony rendering. Existing file/activity code may provide
actual file operations, but the bridge itself only hands off.

The `resource/folder` MIME intent is a system-file-manager convention, not a
guaranteed Android SDK file-manager API. When it has no handler, `FileManager`
opens `ACTION_OPEN_DOCUMENT`, `CATEGORY_OPENABLE`, `*/*` and explicitly toasts
`Android file picker: select a file to open`. This is a picker boundary, not a
file manager with rename/delete/copy functionality. `ACTION_OPEN_DOCUMENT_TREE`
is deliberately not launched as a pretend file-manager implementation.

The audio/video fallback uses the same result route. Reserve request code
`NativeAndroidBridge.REQUEST_OPEN_DOCUMENT` (`0x7701`) and forward results:

```java
@Override
protected void onActivityResult(int requestCode, int resultCode, Intent data) {
    super.onActivityResult(requestCode, resultCode, data);
    bridge.handleActivityResult(requestCode, resultCode, data);
}
```

`handleActivityResult()` returns false for another request code. For its own
successful result it requires a `content:` URI, determines the provider MIME
type, and sends `ACTION_VIEW` with read permission and ClipData. No URI permission
is persisted, no storage contents are enumerated, and no document is modified.
Cancelled/null results are consumed without an error. Missing viewers or revoked
grants produce a toast. The host must recreate its bridge before forwarding a
result after Activity recreation. Without forwarding, picker selection cannot
open the document, so result forwarding is part of the integration contract.

## Manifest guidance for the parent

The parent owns manifest/build changes. For Android 11+ package visibility,
include this narrowly scoped catalog query; without it `apps()` can be incomplete
even though direct implicit intent launches still work:

```xml
<queries>
    <intent>
        <action android:name="android.intent.action.MAIN"/>
        <category android:name="android.intent.category.LAUNCHER"/>
    </intent>
</queries>
```

For default-SMS package lookups on filtered devices, the host may also declare
`SENDTO`/`smsto` and `DIAL`/`tel` intent queries, matching the existing app
manifest. The implementation starts intents directly and catches missing or
restricted handlers, avoiding `resolveActivity()` false negatives. It does not
request `QUERY_ALL_PACKAGES`. A HOME role does not remove the need to verify
the app catalog on the target device.

`android.permission.ACCESS_NETWORK_STATE` is an optional normal permission for
`networkLabel()`; without it status is unavailable. The label reports active
transport/connectivity and portal/limited states, not signal strength or carrier
identity. Battery uses the sticky battery broadcast and needs no permission.
`com.android.alarm.permission.SET_ALARM` is a normal permission for the timer
editor. No call, SMS, contacts, calendar, camera, microphone, Bluetooth, broad
storage, or location runtime permission is requested by this bridge. Handler
apps own their own permissions and confirmation UI. `dial()` uses `ACTION_DIAL`;
`compose()` uses `ACTION_SENDTO` and never sends directly.

## Verification

Compile against the existing API 35 SDK with Java 8 source/bytecode settings:

```powershell
$bridgeClasses = Join-Path (Get-Location) 'artifacts/android-launcher/native-bridge-classes'
New-Item -ItemType Directory -Force -Path $bridgeClasses | Out-Null
& "$env:JAVA_HOME\bin\javac.exe" -source 8 -target 8 `
    -bootclasspath "$env:ANDROID_HOME\platforms\android-35\android.jar" `
    -d $bridgeClasses `
    android-launcher/native-shell/src/main/java/dev/k770/nativeui/NativeAndroidBridge.java
```

The source audit checks each switch case against a recovered XML element with a
direct internal link (57 IDs, zero unknown IDs) and verifies absence of direct
call/SMS APIs and the tree-picker shortcut. API 35 compilation and this audit
establish source/type correctness, not Android activity resolution, behavior of
installed handlers, resource fidelity, or API 26 device execution. Parent/device
validation must cover catalog enumeration/relaunch, DIAL/SENDTO confirmation,
missing handlers, picker result forwarding/cancellation, optional utility absence,
and the original UI's navigation and rendering independently.
