# Native Sony phone application

`dev.k770.nativeui.phone.SonyPhoneApp(SonyUi)` implements `SonyApp`, with
`appId() == "phone"`. `Calls` opens the Android call log, `Phonebook` opens the
Android contact provider, and `Dial` accepts a `Bundle` string `number` as
prefill only. `CallList` and `Contacts` are aliases. `NewContact` and
`Phonebook_NewContact` accept an optional `number` string through
`PhoneLogic.dialable`. They start an unsaved name editor with that number
ready for Next. Save requests access if needed. Granting it does not save.
Alarm entries are deliberately left to the organizer.
All UI is Canvas at 240×320 using the shared original Sony font, theme,
highlight and status/softkey chrome. Android dialer/contacts activities are
not the primary phone or contact UI.

## Answering settings

The answer module owns Answering mode and Play caller name. Both are local
preferences. Any key adds fresh presses of digits, star and direction keys.
Pound silences the ringer. End, Busy and Back retain their existing behavior.

The call service supplies a name only for a single ringing call with a
presentation-allowed number, a current matching contact lookup and Contacts
access. Silencing suppresses pending lookups for that call. The speech
controller checks the default dialer, lock, DND, ringer, presentation,
voice availability and name before playback. It rejects numeric labels,
requires an installed offline voice and stops on state changes. See the
[synthetic speech and resource checks](answer-native-tests/README.md).
Hardware key timing, audio routing and real Telecom calls remain untested.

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

## Settings > Calls > Speed dial

The original menu entry is `Settings_CallInfo_Id` > `SpeedDial`
(`HPB_SPEED_DIAL_TXT`). Retained firmware LCDs in
`artifacts/native-offline-exhaustive/settings-deep-b` show Calls (503),
Add (504), Contacts (505–506), the assigned grid (507–508), More
(509–510), the deletion question (511) and the empty grid (512–513).
The empty digits use bank IDs 60293, 60301, 60299, 60289, 60287, 60297,
60295, 60285 and 60291 at (5,110) with a 75×57 pitch. Slot 1 uses
60284 under 60294 when occupied. The remaining small digit pairs are
inferred from the bank. The warning is 60939 at (22,66).

Use the arrows or 1–9 to highlight a slot. Add opens Contacts. Select
copies one number and returns to that slot. For multiple numbers the
picker offers one row per usable number, preferred first. View shows the
full assignment. More offers View, Replace and Delete from list. Back
from the picker keeps the old value. Delete from list or Clear asks for
Yes or No. Recreation returns to the grid without replaying an action.
The inactive Call label and Send message row in the captures become View
here. The Call key is ignored in these settings. Navigation wrapping,
multi-number layout, header color and borders are adaptations.

The private `phone_speed_dial` preferences store a snapshot of the name,
normalized telephone number and Android number type. Later provider edits,
contact deletion and permission changes leave that copy intact. Replace
or remove it explicitly. Only picking needs READ_CONTACTS. The public
`SonyPhoneApp.speedNumber(Context,int)` returns a prefill string or an
empty string for unassigned, invalid or out-of-range slots. The original Tips page 2 shows a digit followed by Call. In standby,
enter one assigned digit and press Call to open Dial with that number.
This port requires another deliberate Call to place the call. Holding
the first Call does not repeat it. No assignment changes Contacts. A
held digit is a separate phonebook shortcut on the original phone.
From New contact in the list, Options offers Speed dial, following
Tips 079. Back from that grid returns
to Contacts. Direct entry through Settings still exits to Settings.

## Contacts, call history and keys

Contacts and call logs are queried on `PhoneData`'s single background executor;
cursors are closed before delivering rows to the main thread. Contact lists
include contacts with no number and every stored phone-number row. Content
observers refresh visible lists; observers/listeners/timers stop on pause and
executors shut down on destruction. Incoming caller-name lookup also runs on a
service-owned background executor when `READ_CONTACTS` is granted.

### Contact cards, groups and search

Select New contact for a blank card. On a saved row Left and Right cycle
numbers for this visit. The left softkey calls the displayed number.
Centre opens the reader. Choose More > Edit contact for the tabbed form.
Move between tabs with Left and Right. Up and Down select fields. OK
accepts one field. A phone number then gets a Mobile, Home, Work, Fax
or Other label. Hold 0 at the beginning for +. C on a filled field asks
before clearing it. Dates take DDMMYYYY, with an underline for the cursor.
An existing birthday without a year stays yearless if only day and month
are changed. Save submits the card. Back asks whether to save changes.

The reader can start a draft for the selected number or email address.
The email app requires a configured account. Website and address rows
show the stored text. The system Contacts editor handles picture and
ringtone changes after confirmation if Android offers a handler. The
Picture row shows a bounded thumbnail. Voice tags remain unavailable.

The store writes a new local raw contact or targets one writable raw
contact. It checks the lookup key, raw identity and version in the same
batch as the data changes. Only modified data rows are written. Additional
emails, websites and other rows outside the displayed fields are preserved.
Merged and read-only records offer a limited reader and Android editor.
Deletion has a separate whole-contact confirmation and can affect synced
accounts. A failed lookup asks the user to refresh.

Five-tab edits survive ordinary pause. Full recreation drops unsaved
fields and asks the user to check Contacts if a write was pending.
Permission grants never replay a write. The quick name and number dialog
remains available from a dialled number and call history.

Highlight New contact and use Options > Groups for private lists of
contact references. Group changes stay local to this launcher. A missing
member can be removed. Group messaging is disabled. Options > Advanced > Search
accepts one digit per letter, initials and number fragments. Selecting
a match returns to the corresponding Contacts row.

Run PhonebookDeviceTest with the test APK on an isolated emulator. It uses
an injected provider and router and uniquely named preferences. See
contact-card-tests, contact-field-tests, contact-view-tests,
contact-media-tests and contact-group-tests for host verification.

### Phonebook keypad and local default

Tips 078 in `artifacts/native-offline-settings-followup/first` describes
holding 2 through 9 in standby. Pass an integer `initialDigit` in that
range to Phonebook. One search runs on the first current provider result.
While waiting, another printable key replaces it and navigation cancels it.
Held repeats do neither. Pausing discards late results. Recreation retains
the pending search or the selected contact ID. Reordering follows the ID.
Removal, a miss on entry, an empty phonebook and invalid digits leave
New contact selected. Denial and query failure cancel the pending search.
Entry never invokes Call, edit, Save or speed dial assignment.

The empty list in `artifacts/android-launcher/keys13b/digit` first shows
the Contacts title with Add and Options at 1484 ms. New contact appears
by 1531 ms and the divider settles at y=139 by 1656 ms. The port approximates
this with a 47 ms row fade and 125 ms divider movement. These are sample
intervals in the offline run. They do not establish a handset hold threshold.

Retained LCDs in `artifacts/native-offline-exhaustive/pim-followup-01`
show 3 selecting E with D in the title (930) and 2 returning to A (936).
The magnifier is 60334 at 2,35. Steps 931 and 937 restore Contacts. The
key group's first letter replaces the title for one second, an inferred
duration. Navigation, pause and reload clear it. Back exits directly.
Keys 2 through 9 use Latin
keypad groups plus literal digit initials. Fresh presses cycle with wraparound,
skipping New contact. Letter keys match directly. Misses leave selection alone.

Step 796 identifies Mobile 60268, Home 60259, Work 60305, Fax 60258 and
Other 60272. Android Phone.TYPE maps work mobile to Mobile, company main
to Work, all fax variants to Fax and unmapped types to Other. New numbers
still default to Mobile. The selected row expands to show its preferred
number (904, 936). Default number uses radio icons 58914 and 60983 (903).
Changing the local choice keeps provider order. Open highlights that row.

More opens over the contact list using the shared side panel (938).
The first six actions for a contact with several numbers follow
steps 900 and 938. Open contact, Make video call, Send message,
Edit contact, Send contact and Default number precede Delete contact
and Options. The four name-only actions follow pim-recovery-01 step
362. The selected number supplies the video editor and the SMS or
picture message draft. Android video support varies. The reference
video action is dimmed, while the port enables a valid number for review.

Send contact has a submenu in the original. The three choices and
checklist in this build are adaptations. As text message opens
Msg_WriteNew with the name and preferred number in the editable
body. No recipient is supplied. Share vCard offers a temporary
read-only content URI. Save to file uses ACTION_CREATE_DOCUMENT.
The chooser only receives the checked fields after a drawn review.
Incoming cards use a new draft without source or phone row IDs.
The user chooses Save in the ordinary editor. An interrupted picker
or recreated activity can lose the draft. Copied contact fields and
pending exports are excluded from saved instance state.

In the 0.40.0 Android 16 capture, the six visible More labels matched
the original step 900 positions. For each of the six 31-pixel rows
starting at y=101, the best binary ink-mask alignment in x=30..214
was (0,0) after changing the Contacts origin from x=45 to x=33.
The shared Messaging origin stays at 45. The selected label starts
left of the highlight as in the original, which reduces its contrast.
This comparison measures position. Font edges, arrows, overlay and
scrollbar still differ.

The business card checklist uses the original checkbox art. Across
23 placements in the initial, marked, unmarked and file import
frames, all 5,996 opaque pixel samples matched the same controls
in pim-followup-01 steps 238 and 240 after RGB565 conversion. These
reference frames are from MMS settings. The checklist layout itself
is a launcher adaptation.

See [business card formats and controls](../docs/release-0.40.0.md)
and [evidence](vcard-label-tests/README.md).

## Contacts options in 0.41.0

Options has the six rows captured in pim-followup-01 step 1012. The
Android 16 Options, Groups and Advanced selections were compared with
that frame and pim-deep-01 steps 017 and 023. The six row bounds in
each pair were within one pixel using light or dark foreground masks.
The divider spans x=57..174 at y=266 in all three pairs. Status icons,
font edges and highlight blending differ.

The Memory status border matches step 021 at x=6..231 and y=69..283.
The five lines start within one pixel of the reference. The panel fill
is opaque on Android. Counts come from the provider and SIM records,
with no fixed capacities. The sample handset limits have no equivalent
in Android Contacts.

The [menu tables and help references](book-option-label-tests/README.md)
supply the saved personal card and Special numbers order. View is an
extra action. The editor skips media and voice fields for private cards.
My numbers displays locally entered numbers. Advanced retains Default
contacts, Memory status, Copy from SIM and Sort order. Search and Import
vCard are launcher additions. Use * and # from Options for direct access.
SIM writes, bulk changes and Memory Stick backup are absent. One SIM
record can be copied into an editable new contact. See the
[walkthrough](../docs/release-0.41.0.md).

Only explicit selection stores a private Android preference keyed by contact
ID with the phone-data ID as value. No phone text is copied, no provider
write or call occurs, and Android's own default is unchanged. The preference
follows edits to that row. A missing row or changed contact ID falls back to
provider order. Recreation closes the menu. Check on a disposable device
contact by switching 000 to 001, reopening, cancelling, restoring 000 and
removing a preferred row. Also check read denial and an empty phonebook.

### Call lists and number actions

The standby Calls key opens a permission explanation before requesting
call-log access. A denial, provider error or pending query never masquerades
as the original empty-list message. See [the popup evidence](call-history-label-tests/README.md)
and [tab evidence](call-history-view-tests/README.md). Only the empty
message is verified against a call-list LCD. The five visible rows,
expanded timestamp and More menu are adaptations. Call timers are
documented [separately](counter-tests/README.md).

The history controller fetches each filter independently. A new request
invalidates older responses. Switching tabs drops the previous rows.
An in-place refresh blocks number actions while waiting and follows the
provider ID. Losing that ID or a change to the number or presentation
closes an open action menu. Back dismisses one panel. Pausing discards
rows, retaining the current tab and ID per tab. Withheld caller data is
discarded at the cursor. Service strings, Android negative sentinels,
SIP addresses and sequences with post-dial instructions cannot be used
as callback or message targets. A contact draft or number editor returns
to the history selection on cancellation. SMS opens the existing native
composer with only the address supplied. Send still needs review.

Call history displays the latest 500 records per filter, including cached name/number,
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
call. Busy rejects it. During a connected call, LSK or End disconnects,
the right softkey opens More, and digits send short DTMF tones.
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
are directed to the Android lock-screen Emergency button. Video calls,
conference management and SIM-card contacts remain outside this subset.

## Voice call screens and carrier requests in v0.24

See [original artwork evidence](incall-art-tests/README.md) and
[localization and hardware controls](incall-label-tests/README.md).
The handset uses five 195 by 94 frames in each direction. Wired and Bluetooth
routes use the six-frame headset sets. The renderer interprets each 300
timing field as milliseconds. It uses 62233, 62235 and 62245 through 62247
for audio state, 62234 behind the identity rows and a single outlined clock.
The identity panel starts at y219. Timer placement, softkey sides, mapping
wired routes to headset art and the 3.2 second end screen are inferred.
There is no captured live K770 call to establish exact geometry.
The Android 16 synthetic run matched 92,703 of 92,711 opaque artwork
pixels over 21 placements after the launcher's channel mapping and RGB565
expansion. This includes all ten handset frames and both final headset
frames. The eight differences are at x157-159, y194-196 beneath the clock
in the active and speaker views. This measures rendering of known bank
assets at the chosen coordinates, independent of the placement inference.

The launcher listens to Telecom callbacks. A change to call identity or
available controls invalidates the displayed menu. Hold Clear to toggle
mute. During ringing press # or a volume key to silence or double-press
the same volume key within 450 ms to reject in NativeCallActivity.
Restricted numbers bypass contact lookup.
The Android 15 [TelecomManager source](https://raw.githubusercontent.com/aosp-mirror/platform_frameworks_base/android-15.0.0_r1/telecomm/java/android/telecom/TelecomManager.java)
documents the default phone role as sufficient for silenceRinger even
though the permission annotation only names MODIFY_PHONE_STATE. The
adapter checks the role immediately and handles vendor denial. DTMF digits stay off screen.

UssdPanel uses Android 8+ sendUssdRequest on the selected subscription.
Enter *102# or a numeric multipart request, choose the SIM if needed and
press Send. Review long codes by scrolling. Only use known carrier codes.
Phone permission approval never sends automatically. A reply is read-only.
After 60 seconds the UI stops waiting. A timeout does not establish
whether the network processed the request. Reopening or recreating a
panel does not replay a request. Run fidelity/ussd-tests/check.py and
the InCallDeviceTest instrumentation with simulated subscriptions.


## Validation

Completed without launching an emulator, changing a role, granting permissions,
changing a real contact, or placing any telephone call:

```powershell
python android-launcher/native-shell/src/main/java/dev/k770/nativeui/phone/tests/test_phone_domain.py
```

**PASS — 206 checks.** Covers standby digit validation, keypad group labels,
pending key replacement, cancellation and consumption, selection by ID,
divider timing, speed dial bounds, grid navigation and number filtering,
keypad jumps, default row lookup, number normalization and malformed-input rejection,
post-dial characters, length limits, number/service-code classification,
duration boundaries, history-type classification, and random one-shot
notification capabilities across distinct/equal-valued call identities,
forged tokens, consumed tokens, removed calls, and service teardown.

Run the adjacent `tests/test_phone_icons.py` with Pillow and NumPy and
the retained captures present. All 26 placements passed visible opaque-pixel
comparison after bank channel conversion and LCD quantization, excluding
silhouette pixels covered by the small assigned digit. This checks
asset attribution. Rendered alpha, typography and device behavior remain
unverified. Device checks should include 2/3 transient title, Back during
feedback, Send contact with and without a preferred number, and an empty
recipient. Leave the draft without sending. MotionDeviceChecks on API 36 exercised the standby digit and Call
with a temporary slot, verified the number in Dial and restored the old
value without calling. Speed dial still needs checks for permission denial
and retry, assignment and restart, replacement and cancellation, and
deletion confirmation.

Direct Java compilation of all phone sources and their shared-source
dependencies with `javac -encoding UTF-8 --release 8`, installed Android API 35
`android.jar`, and `native-shell/src/main/java` as sourcepath: **PASS**.
Compatibility calls such as pre-27 lockscreen flags, `Call.getState()`, and
pre-34 `setAudioRoute()` produce expected API 35 deprecation warnings. A
separate `-Xlint:all` pass before the final small lifecycle changes reported
deprecation warnings only.

The API 36 shell fixture used a synthetic two-number contact, a local permission
stub and isolated preferences. It checked the E match, mobile and
home rows, a preferred-number change and the editable SMS handoff with an
empty recipient. Real provider and role behavior still need handset testing. Meaningful device checks include user-denied
and approved role/permission flows, create/edit/add-number/cancel-delete/
confirm-delete on an explicitly disposable contact, presentation-restricted
history, process/activity recreation, no-SIM feedback, locked/unlocked incoming
calls, and audio/hold/DTMF controls using an authorized isolated test call.
Those outcomes are **not established by the domain tests or compilation**.
No external test call has been placed.

On a disposable provider, check a new card after viewing another contact,
a conflicting change to a saved phone row, and permission loss during
editing. Confirm that no write is replayed after recreation. Verify that
the installed system editor opens the chosen contact.
