# Native Sony phone application

`dev.k770.nativeui.phone.SonyPhoneApp(SonyUi)` implements `SonyApp`, with
`appId() == "phone"`. `Calls` opens the Android call log, `Phonebook` opens the
Android contact provider, and `Dial` accepts a `Bundle` string `number` as
prefill only. `CallList`, `Contacts`, `NewContact`, and `Phonebook_NewContact`
are also understood. Alarm entries are deliberately left to the organizer.
All UI is Canvas at 240×320 using the shared original Sony font, theme,
highlight and status/softkey chrome. Android dialer/contacts activities are
not the primary phone or contact UI.

## Original evidence and adaptation boundary

- `native-shell/src/main/assets/sony/fs/tpa/system/layout/CallInput.xml`:
  `FontE_60R`, row height 60, top offset 3, input bounds x=4, y=55,
  width=232, height=172, no title. Number entry uses these declared bounds
  and font size, clips long numbers and shows the final two rows.
- `.../CallStatusInfo.xml`, `CallStatusCallIds`: `FontE_24R`, row height 31,
  height 71, top offset 7 and horizontal inset 11. Caller identity uses
  the original font at 24 native pixels, 31-pixel rows, and inset 11.
- The same XML's `CallStatusInfo` attributes declare `FontE_20R`, time-row
  height 24, x/y inset 5, call duration left aligned, and no title.
  The connected-call timer uses the original font at 20 native pixels,
  the left inset, and elapsed connected time, including hold time.
- `menu.ml` binds the actual `Calls` and `Phonebook` entries. The standalone
  activity uses `NativeArtwork` and `NativeChrome`, including real Android
  battery, transport and signal state where available.
- Exact English labels are first looked up through `SonyUi.text()` and
  cached. Labels absent from the decoded originals, Android role/permission
  explanations, provider errors, and new Android-specific operations are
  adaptation text. There is no replacement screenshot artwork.

The declaration XML does not fully determine the firmware window manager's
absolute placement or rasterization. Caller-state placement and the native
contact/editor/list interaction are Android adaptations; they are not claimed
pixel-identical to a live handset call. The reviewed offline sources do not
establish working cellular calls or SIM/contact synchronization (the existing
`docs/w800-alternative-route.md` also distinguishes its absent-card phonebook
adapter from working synchronization). No screenshot was used as an asset and
no live call screenshot comparison was performed in this implementation task.

## Contacts, call history and keys

Contacts and call logs are queried on `PhoneData`'s single background executor;
cursors are closed before delivering rows to the main thread. Contact lists
include contacts with no number and every stored phone-number row. Content
observers refresh visible lists; observers/listeners/timers stop on pause and
executors shut down on destruction. Incoming caller-name lookup also runs on a
service-owned background executor when `READ_CONTACTS` is granted.

Contacts support local-account creation, name and selected-number editing,
adding another number, clearing a number without deleting other numbers, and
whole-contact deletion. For a contact with several numbers, `Edit` opens a
native number picker. Writes use provider batches and expected row counts.
Read-only raw contacts are refused, provider failures are reported, and
deletion requires a dedicated confirmation that explains whole-contact and
sync effects. Deletion uses the provider's stable lookup URI. A recreated
screen after an in-flight write asks the user to check Contacts rather than
replaying the write.
Recreation resolves the original contact and phone-data IDs through a versioned
query, including after READ_CONTACTS is regranted; Save waits for resolution.
New-contact drafts retain no identity from a previously viewed contact.

### Phonebook keypad and local default

The original captures in `artifacts/native-offline-exhaustive/pim-followup-01`
(895, 903?915, 931?937) and `research/offline-deep-pim-followup/observations.md`
show 3 selecting E and 2 returning to A. Step 936 briefly shows A. The native
list jumps without a query field or transient indicator. Keys 2?9 use standard
Latin keypad groups plus literal digit initials. Each fresh press advances to
the next matching initial with wraparound, skipping New contact. This cycling
rule and the other groups are inferred. Letter keys still match directly.
Empty lists and unmatched keys keep their selection.

For a highlighted contact with multiple phone rows, the right softkey opens
More. Default number shows a checked choice, initially the provider's first
row (super-primary first). Select returns to Contacts with the chosen number
beside the name. Open highlights that row without changing provider order.
Back cancels and the Call key does nothing inside these two menus. The picker
uses text markers and the shared list layout. Long labels can clip. The
original type icons, expanded preview and unrelated More actions are omitted.

Only explicit selection stores a private Android preference keyed by contact
ID with the phone-data ID as value. No phone text is copied, no provider
write or call occurs, and Android's own default is unchanged. The preference
follows edits to that row. A missing row or changed contact ID falls back to
provider order. Recreation closes the menu. Check on a disposable device
contact by switching 000 to 001, reopening, cancelling, restoring 000 and
removing a preferred row. Also check read denial and an empty phonebook.

Call history displays the latest 500 records, including cached name/number,
presentation restrictions, call type, timestamp and recorded duration.
Left/right switches all/missed/dialled/answered; private numbers cannot be
called back. History detail and contact-number selection do not automatically
place calls. Calls originate only from an explicit Call key or Call-labelled
left softkey; when Android needs permission or role setup, the user must press
Call again afterwards. Number-entry centre/Select opens More, and the centre
softkey is labelled accordingly. Physical number keys edit the number;
holding 0 converts its initial 0 to `+`.

The independent `NativeCallActivity` maps Qin Menu to LSK, Back to navigation, and
End to reject/disconnect an actual call. Menu/LSK or Call answers a ringing
call; the right softkey rejects it. During a connected call, LSK opens native
controls, the right softkey/End disconnects, and digits send short DTMF tones.
Controls include hold/unhold, resume held call, mute, speaker route, and explicit
continuation/cancellation of post-dial waiting digits. Telecom's call-account
selection state can be resolved through More > Calling account. Call state
and capability failures are shown rather than simulated.

## Telecom ownership and manifest integration

`SonyInCallService` owns the current `Call` objects and their callbacks; the
launcher Activity does not own call lifetime. Its standalone activity can show
and control calls when the launcher is paused or absent. Telecom retains
ringtone responsibility. No call audio is recorded and phone code requests no
camera or microphone-recording permission.

The root manifest must include:

```xml
<uses-feature android:name="android.hardware.telephony" android:required="false"/>
<uses-permission android:name="android.permission.CALL_PHONE"/>
<uses-permission android:name="android.permission.READ_CALL_LOG"/>
<uses-permission android:name="android.permission.READ_CONTACTS"/>
<uses-permission android:name="android.permission.WRITE_CONTACTS"/>
<uses-permission android:name="android.permission.READ_PHONE_STATE"/>
<uses-permission android:name="android.permission.ANSWER_PHONE_CALLS"/>
<uses-permission android:name="android.permission.MODIFY_AUDIO_SETTINGS"/>
<uses-permission android:name="android.permission.POST_NOTIFICATIONS"/>
<uses-permission android:name="android.permission.USE_FULL_SCREEN_INTENT"/>

<activity android:name=".phone.NativeCallActivity" android:exported="true"
    android:launchMode="singleTask">
    <intent-filter>
        <action android:name="android.intent.action.DIAL"/>
        <category android:name="android.intent.category.DEFAULT"/>
    </intent-filter>
    <intent-filter>
        <action android:name="android.intent.action.DIAL"/>
        <category android:name="android.intent.category.DEFAULT"/>
        <data android:scheme="tel"/>
    </intent-filter>
    <intent-filter>
        <action android:name="android.intent.action.VIEW"/>
        <category android:name="android.intent.category.DEFAULT"/>
        <category android:name="android.intent.category.BROWSABLE"/>
        <data android:scheme="tel"/>
    </intent-filter>
</activity>
<service android:name=".phone.SonyInCallService" android:exported="true"
    android:permission="android.permission.BIND_INCALL_SERVICE">
    <meta-data android:name="android.telecom.IN_CALL_SERVICE_UI" android:value="true"/>
    <meta-data android:name="android.telecom.IN_CALL_SERVICE_RINGING" android:value="false"/>
    <intent-filter><action android:name="android.telecom.InCallService"/></intent-filter>
</service>
<receiver android:name=".phone.PhoneCallActionReceiver" android:exported="false"/>
```

Keep unconditional `showWhenLocked` and `turnScreenOn` off the manifest
activity. The activity enables those flags only while an actual Telecom call
exists; an arbitrary external `tel:` prefill cannot open number entry over the
lock screen. `NativeCallActivity.EXTRA_IN_CALL` is
`dev.k770.nativeui.phone.IN_CALL`, an internal UI hint with no dialing/answering
authority. External ACTION_DIAL/VIEW input only pre-fills a sanitized number.

Runtime permissions use request code **7701**. Default-phone setup uses
request code **7702**, `RoleManager.ROLE_DIALER` on API 29+, or the public
`ACTION_CHANGE_DEFAULT_DIALER` flow on API 26–28. Both require Android's
user-mediated approval. No shell grants, hidden APIs, or automatic role changes
are used. READ_CALL_LOG can remain unavailable unless Android permits the
default-phone role and its restricted permission. Permission denial is shown;
permission and role callbacks never place calls or replay a contact mutation.

Incoming calls use a high-importance call notification, with
`Notification.CallStyle` on API 31+, a private caller identity and a generic
public lock-screen version. Answer opens the activity directly, avoiding a
notification trampoline. Decline/end use a non-exported receiver. Immutable
PendingIntents carry random, one-shot, call-identity-scoped capabilities so a
forged or stale activity extra cannot answer a different call. Full-screen
intent access is checked on API 34+; API 35 PendingIntent creator background
activity start mode is declared. The bound InCallService also requests its call
activity directly; vendor/background restrictions may still refuse a launch.
More > Call notification access opens Android's user-controlled notification
or full-screen access settings. Android denial/restrictions are not bypassed.

Outgoing calls use `TelecomManager.placeCall(telUri, extras)` only after the
explicit Call action, approved default-phone role, CALL_PHONE/READ_PHONE_STATE,
and an enabled tel-capable account. Multiple accounts without a preferred
account require another explicit Call softkey in a native account list. No
enabled account/SIM produces an explanation. Emergency numbers are refused by
the native placement path and may be reviewed in Android's built-in system
dialer on API 29+; this is the sole secondary ACTION_DIAL handoff. Older devices
are directed to the Android lock-screen Emergency button. Service/USSD codes,
video-call UI, conference-management UI and SIM-card contact storage are not
implemented. Carrier/account restrictions remain Android/Telecom decisions.

## Validation

Completed without launching an emulator, changing a role, granting permissions,
changing a real contact, or placing any telephone call:

```powershell
python android-launcher/native-shell/src/main/java/dev/k770/nativeui/phone/tests/test_phone_domain.py
```

**PASS — 64 checks.** Covers keypad jumps, default row lookup, number normalization and malformed-input rejection,
post-dial characters, length limits, number/service-code classification,
duration boundaries, history-type classification, and random one-shot
notification capabilities across distinct/equal-valued call identities,
forged tokens, consumed tokens, removed calls, and service teardown.

Direct Java compilation of all phone sources and their shared-source
dependencies with `javac -encoding UTF-8 --release 8`, installed Android API 35
`android.jar`, and `native-shell/src/main/java` as sourcepath: **PASS**.
Compatibility calls such as pre-27 lockscreen flags, `Call.getState()`, and
pre-34 `setAudioRoute()` produce expected API 35 deprecation warnings. A
separate `-Xlint:all` pass before the final small lifecycle changes reported
deprecation warnings only.

Parent integration must still validate the manifest/package build and actual
provider/role/device behavior. Meaningful device checks include user-denied
and approved role/permission flows, create/edit/add-number/cancel-delete/
confirm-delete on an explicitly disposable contact, presentation-restricted
history, process/activity recreation, no-SIM feedback, locked/unlocked incoming
calls, and audio/hold/DTMF controls using an authorized isolated test call.
Those outcomes are **not established by the domain tests or compilation**.
No external test call has been placed.

Include these contact-recovery sequences in device acceptance: view an existing
contact, start New contact, recreate, and verify Save creates a distinct contact;
edit an existing number, revoke/regrant READ_CONTACTS, recreate again, and verify
Save updates the original phone-data row. These cases are code-reviewed but
not claimed as device-tested here.
