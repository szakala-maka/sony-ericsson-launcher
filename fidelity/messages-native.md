# Native Messages application

`native-shell/src/main/java/dev/k770/nativeui/messages/SonyMessagesApp.java`
implements `SonyApp`, constructor `SonyMessagesApp(SonyUi)`, `appId() == "messages"`.
It accepts the original leaves `Msg_WriteNew`, `Msg_Inbox`, `Msg_Drafts`,
`Msg_Outbox`, `Msg_SentItems`, `Msg_SavedItems`, `Msg_Templates`, `Msg_VoiceMail`.
The host retains the original Messaging menu and routes its leaves here.
It also handles `Msg_Sett_SMS`, `Msg_Sett_SMS_ServiceCentre`,
`Msg_Sett_Unified_DeliveryReport`, `Msg_Sett_VoiceMail`, and
`Msg_Sett_MessageAlert`. The existing host registration puts Messages before
the generic Settings module, so these exact IDs need no new host dispatch or
manifest wiring. Original menu declarations and duplicate IDs remain untouched.

## Local text search and number review

MailFinder searches snapshots on a worker. Cancellation interrupts scanning and stale callbacks cannot replace results. The query stays in the activity state. The finder builds no disk index. Input limits are 64 query characters, 256 for the address and 16,000 for the body, measured in UTF-16 units. The first 1,000 loaded rows in scope are eligible. Incoming rows are searched individually before conversation grouping. Sent replies join the results inside a thread. Local drafts can take up part of the loaded snapshot.

MailNumbers checks the sender or recipient and scans the first 16,384 UTF-16 units of the body for up to 16 ordinary numbers. Matching is heuristic. The reader draws underlines on supported text. Mixed direction bodies can use the number list without relying on inline positioning. A long numeric draft can display a disabled Call label. More and the Call key open the picker. Dial and NewContact receive a number to edit. The text composer starts with a blank body. Changed rows invalidate a pending number review. Deletion now compares the reviewed message type, date, address and body with the provider row.

See [reader evidence](mail-action-label-tests/README.md) for the original draft LCDs. The folder search and action chooser are launcher additions.

## Native UI and original evidence

The source menu is `src/main/assets/sony/fs/tpa/preset/system/menu/menu.ml`,
lines 175–290. Folder titles resolve the exact original `MENU_MSG_*_TXT`
symbols (`MENU_CHECK_VOICE_MAIL_TXT` for voicemail). Original menu icons remain
in the host menu; this app does not replace them with Android app icons.
Screens use SonyUi's original theme background, small-list highlight, original
typeface, title geometry and softkeys in 240×320 LCD coordinates. Standard English
labels are looked up in the original LNG through `ui.text`. New Android-specific
permission, failure and delivery explanations are explicit English adaptations.
No Android text widgets, software keypad, message app redirect or WebView is used.

### Picture templates in v0.24

New template opens a choice between text and picture messages.
The Templates list shows user text templates, private picture templates,
then Good morning and Good night. A private entry uses its unique ID and
revision. Back from a preview restores the selected template by ID.
Existing SMS insertion still lists only text bodies. See
[picture messages](mms-native.md) for stock playback and copying.

### Folders, saved drafts and templates in v0.23

Inbox groups incoming SMS by Android thread. A closed envelope indicates any
unread incoming message in that conversation. Opening the conversation shows
incoming and outgoing messages with addresses and body previews. Only opening
a specific incoming message can mark it read, and only while holding the SMS
role. Left and Right browse within the current list. Back retains the selected
message and sender by ID across a reorder. SMS setup remains available from
More and appears above the MMS shortcut when Inbox access is missing.

Drafts displays text above the recipient. Edit opens the body.
More offers Send message (also opens the editor for review), View, Details,
Save message and Delete. Save message opens Templates as a destination.
The full-screen title editor proposes up to 30 UTF-16 units from the body.
More offers Clear, Copy all and Paste in a private title buffer. Saving
creates a separate text template. Back cancels without changing the source.
The original marker and counter in the title strip are omitted because the
adapted title editor has no dictionary and allows up to 64 units.

More also offers a size display measured in UTF-8 bytes, Mark several and
deletion of the saved text drafts in the loaded list. These labels and
byte counts are adaptations. Mark several keeps the envelope, adds checkboxes
and excludes MMS and the unfinished journal. Select toggles a mark.
Mark all selects visible saved drafts. More offers Delete marked,
Mark all, Unmark all and Done. Back ends marking. A fresh confirmation
operates on the reviewed snapshot. Recreation discards marks and prompts.
Each deletion checks the original draft and its contents. Provider changes
and permission failures can interrupt a batch after earlier rows succeeded.
The app reloads the list on failure. There is no transactional undo.

Templates offers Add and Use. More opens Preview, Edit template and Delete.
Use offers Text message, Picture msg and Email. Only the text route creates an
SMS editor. The other routes pass the body to their composers. Email needs a
configured account. With no account the setup screen opens and the user can
select the template again after setup. None of these commands sends.
Add item > Templates shows titles and inserts bodies. The private template
store retains the previous body keys and supports 30 text entries.
Original multimedia templates and their audio are outside this text list.

Evidence comes from final-local-02 frames 255-286, 303-317, 335-339 and
365-367, and pim-followup-01 frames 719 and 721. See
[message lists](message-list-tests/README.md), [readers](message-reader-tests/README.md)
and [template storage](template-store-tests/README.md). List entry, moving
highlight, long-label pan and More expansion reuse MenuMotion. Exact timing,
populated Inbox spacing and scroll interpolation are inferred.
The original LCDs show a single draft and two additional stock MMS templates.
Android uses its own font rasterizer, selected date and time settings, and
a separate MMS shortcut.

The reader offers Reply, Forward, Save or Remove from saved, Details,
Save as template, confirmed deletion and Edit and resend for failed rows.
Deleting a pending outgoing record cannot cancel a modem dispatch.
A fresh press of Send on the displayed review remains mandatory.

Local Write new now opens the observed four-choice popup: Text message, Picture
msg, Voice message, Email. Picture and Voice open MmsCompose with the corresponding
voice flag. Email opens Msg_Email_WriteNew. Merely opening or canceling the
chooser, choosing another composer or
restoring chooser state does not touch the previous SMS journal. The measured
visible-equivalent popup icons are 60504, 60776, 60847 and 60749; Text and Picture
have known visually equivalent aliases, so these are not claims of unique
firmware resource identity. Shared SonyUi owns the measured popup geometry.
Selecting Text
message archives an unfinished SMS before starting a fresh body. Drafts remain
available separately; no draft-resume prompt has been invented.

SMS entry is body first. External compose prefills bypass the local type chooser
and enter body review with the supplied recipient retained. Draft, reply,
forward and template entry also begin with body review. The title-free full SMS
input profile uses the observed Continue/More softkeys. Continue opens “Send to”
with “Enter phone no.” and “Contacts look-up,” initially selecting Contacts
look-up as captured. Contacts look-up requests READ_CONTACTS on demand. The native
picker groups up to 5,000 phone rows by contact, skips invalid SMS numbers and
filters by name, keypad digits or number. A single valid number opens Send
review. Multiple numbers open a second list first. Pause discards provider
rows. Resume checks access again and reloads the list, matching a restored
number by contact and phone data IDs. Back and navigation invalidate old
queries. No choice or permission callback sends a message. Recipient uses
the observed Phone number small input profile (title “Phone number,” field
“Number:”, recovered phone context icon 60185, OK/More softkeys). Body uses physical-key multi-tap SonyEditor in the observed
T9-Off mode, with sentence-case multi-tap;
physical-keyboard Unicode input remains supported. The shared message editor
uses the measured full Input1 at (0,28), clipped above the softkeys, without a
title, with the original Aa/a mode artwork for supported T9-Off input. Its text
font fit and whole-screen pixel equivalence remain unqualified. The later
`sms-two-lines.png` capture corrected the initial # interpretation: one short #
first inserts a space, producing “A a” on one line. The earlier newline-only
interpretation was unsupported and must not be used as evidence. The opt-in
`hashSeparators` profile uses space/LF/U+2029 cycling; the three-state cycle has
now been observed in the recorded English T9-Off state. The implementation's
900ms cycle window is not qualified against original timing. Literal
physical-keyboard # remains a literal character.
The transient short-# strip follows the character just edited, without a
second tap counter. In settings-finish-ui-reference-05, sms-case-one and
sms-case-three show a 46x24 strip at (184,32). Its black frame matches
`Input_popup_frame`. The two main colors (8,0,8) and (255,255,255) match
the default THM's `Background` and `Text` after RGB565 conversion. The grey
`Input_popup` and `Input_popup_highlight` do not match these samples.
The selected space occupies x=[190,199), LF x=[196,213), y=[33,55).
The paragraph selection bounds are inferred. In Sans-Serif_Europe_Reg.ttf
the cmap entries for LF and U+2029 reference composite glyphs 716 and 719,
each with one unshifted component (692 and 136). Drawing the components
via U+21B2 and U+00B6 avoids control handling and leaves the body untouched.
These are font mappings, without proof of firmware draw calls, exact Android
rasterization or behavior under alternate themes. The preview expires with
the native 900ms cycle window, another key or pause and is never saved.
Holding # opens the Writing language picker. Writing options offers local
prediction, suggestions and My words. See [the keypad report](writing-study/README.md)
for scope and differences from Tegic. One recipient and
1–4000 UTF-16 code units are supported; pause/wait, group, URI and alphanumeric
destinations are rejected. SmsManager handles GSM/UCS-2 division. User templates
can be created, used and deleted; no unrecovered firmware templates are invented.

The current body-entry correction is based on actual original firmware captures
under `artifacts/native-offline-exhaustive/settings-finish-ui-reference-05/`:
`new-popup.png`, `sms-off-entry.png`, `sms-off-first-letter.png`,
`sms-more-again.png`, `continue-settled.png`, `phone-number-editor.png`, and
`recipient-review-settled.png`. The original firmware runs in
the recorded offline compatibility environment; these captures are not proof of
authentic hardware boot or modem behavior. The setup/flight-mode screens and its
disposable `000` SMSC are reference conditions, not native app configuration.
During the offline recipient probe an additional queued LSK reached
Send in this offline guest; the firmware research session must not be described
as having zero Send attempts. This was not an Android/carrier send and does not
change the host tests' zero-modem-send result.
Numeric OK opens the observed Send message review: the shared source-backed
review renderer shows the small input panel, original envelope 60816 and the
actual recipient under “To:”, with Send/More softkeys. Only a fresh LSK press
after rendering this review invokes Send. Select, Call, held-OK repeats and a
queued LSK before rendering do not dispatch. Pause/restore require displaying
the review again. An in-progress dispatch restores to Outbox for inspection,
because a modem handoff may already have occurred; it does not restore an
apparently unsent review or retry. The former five-action composer menu is removed; old lifecycle
state naming ACTIONS safely returns to body review while retaining content.
Send never runs merely from Continue, numeric OK, an external prefill, a message
type selection, permission/role callbacks or lifecycle restore.

Body More uses the measured side-panel renderer over the current body. The
T9-Off six-choice menu is Add symbol, Add item, To picture msg, Writing options,
Copy & paste, Info; six Down presses wrap to Add symbol in the original capture.
The earlier T9-On reference has a separate Spell word command. This version
places it inside Writing options > My words in both states. No Save-as-draft/template rows are invented here. To picture msg copies the text into a new MMS first slide and passes the number
for MMS validation. The SMS journal remains available. This is a native adaptation.
Copy & paste follows pim-followup-01 frames 583-647. Copy all, Mark & copy
and Paste use a private buffer for this Messages controller only. Mark sets
the anchor, arrows move the other end, Copy takes the exact range and Back
cancels. Paste inserts at the cursor and journals the body. Android clipboard
access is never requested. Recreation discards the buffer and selection.
The renderer clips the original line to the marked range on each visible
row, preserving wrapping, case artwork and source offsets. Frame 589 shows
the final four letters over a band at [77,119) x [68,100). Its dominant
RGB565 colors (24,0,24) and (238,234,238) match `Input_text` for the
background and `Input_marked_text` for the letters. The 32px pitch is
applied across wrapped rows. A separator alone has no visible text advance.
Blank disabled softkeys, a single More panel and an acknowledged Copied
notice still differ from the original disabled ink, nested panel and toast.
Add item follows frame 682. Templates inserts My signature or a saved text
template at the caret only on explicit selection. Unsupported EMS items
show a notice. Info explains the supported keys. Short * cycles Aa, A and a
using the indicators in frames 557, 559 and 561. Writing options describes the
supported English multi-tap mode.

The retained numeric and review frames show More on the right softkey.
The open menus below are native adaptations. Their exact SMS rows and order
are unverified. Both use the shared More panel over the current screen.

* From the body press Continue, Up, Select to enter Phone number. More opens
  Copy all, Paste and Contacts look-up. The first two follow the voicemail
  numeric editor in `pim-followup-01/step-209.png`. They share the private body
  buffer. Paste normalizes a phone number and checks the entire result at the
  caret before editing. A contact selection fills the editor for inspection.
* Press OK with a valid number to review. More opens Edit number, Remove
  recipient, Contacts look-up and Edit message. Remove clears the draft address
  and returns to Send to, keeping the body. Lookup replaces the address only
  on selection and displays the new review. Edit message keeps the recipient.
* Back closes one panel. Cancelling lookup returns to its originating menu.
  Showing a review behind More or while paused cannot enable Send. Closing
  More requires a fresh review draw and a new left softkey press. Restoring
  menu selection never executes the action or restores clipboard contents.

Add symbol opens the recovered first 7×7 page through `symbolPalette`, using the
actual shared `OriginalSymbolPalette` table: 49 UTF-16 units at original MAIN
0x45cd424c, pinned SHA256
`ebb6068627a479253ab0696b9eecaff9e83f93693509c37ee0275732a4c804ed`.
Its 37 ordinary literal symbols insert at the current caret through
`SonyEditor.insertText`, preserve remaining text and update the local journal.
The 12 private-use pictograms render with original icon IDs but give an explicit
unavailable explanation on Insert, retaining palette selection. They never enter
the outgoing body as private-use codes, substituted Unicode emoji, or guessed
ASCII emoticons. Original adjacent mapping data is not proof of the untraced
firmware insertion/transport callback.

Only the first 49 cells are available. Native navigation moves in seven columns
and stays within this page; original edge/scroll behavior and later pages are
not claimed. Back returns to the body with its text/caret unchanged. Palette
selection survives recreation without inserting. The LF/U+2029 cells retain the
exact source code units and insert literally; their palette display markers
remain blank until the original glyph mapping is recovered. Rendering the other
selected-cell borders by translation is a reconstruction, not independent
qualification of all 49 visual selection states. See the source study
in `fidelity/editor-firmware-study/symbol-palette-verification.json`.

Body Back now opens the captured “You are about to exit” three-choice overlay,
initially selecting Save message, followed by Don't save and Continue writing.
The shared `messageExit` renderer owns its exact original popup artwork and
layout. A fresh Select/LSK explicitly saves a draft (privately without the SMS
role; provider draft with the role), discards only the current unsaved journal,
or resumes the same body/cursor. Back/RSK safely continues writing. Restoring the
dialog never selects Save; an in-progress explicit provider draft save restores
as body review and never replays the write. Empty-body exit behavior has not
been observed; the native app keeps the same safe choices rather than assuming
that the original exits immediately. Existing saved/archived draft records are
not deleted by discarding current unsaved changes.

Voicemail opens the native `Dial` app via SonyUi with `number`, preferring the
saved app voicemail override. With no override, it uses TelephonyManager's
voicemail number if READ_PHONE_STATE permits; otherwise it opens an empty native
dial editor. It accepts common `*86` access codes and rejects URI, group and pause
syntax. Back, pause, destroy or opening another route cancels a pending lookup's
navigation. No automatic call or ACTION_CALL is used.

## Functional message settings subset

The original `menu.ml` declares these settings between lines 318–446 and
1327–1332. `sony/linked/menu-links.json` resolves their exact English labels:

| Original leaf | Original label | Native behavior |
| --- | --- | --- |
| `Msg_Sett_SMS` | Text message | Delivery report and Service centre subpages |
| `Msg_Sett_Unified_DeliveryReport` | Delivery report | Same persistent On/Off choice as Text message → Delivery report |
| `Msg_Sett_SMS_ServiceCentre` | Text message | Direct service-centre override page from Connectivity |
| `Msg_Sett_VoiceMail` | Voicemail number | App number or SIM/default choice used by Check voicemail |
| `Msg_Sett_MessageAlert` | Message alert | Message tone and future incoming notification controls |

The two `Msg_Sett_MessageAlert` declarations use `MENU_MSG_MESSAGE_ALERT_TXT`
and `MENU_MESSAGE_ALERT_TXT`; both resolve to “Message alert.” The two
`Msg_Sett_VoiceMail` declarations use the same original symbol. All declarations
keep their existing identity and host menu location. SMSC's original leaf label
is **Text message**, not an invented SMSC leaf ID. The internal Service centre
row is a reconstruction, as is the choice layout; firmware settings-screen
geometry and every original internal option have not been recovered.

Settings use the private `sony_messages` preferences, synchronously reporting a
failed commit. They do not require the SMS role just to edit. A dedicated numeric
settings editor prevents service-centre/voicemail input from replacing an SMS
recipient, body or draft journal. Lifecycle state preserves an unsaved settings
editor but never commits it or sends a message during restore. Settings Help and
Current setting pages expose full numbers without relying on clipped list rows.

Delivery reports default On to preserve this implementation's existing send
behavior; this is not evidence of the original firmware default. Each explicit
send takes an immutable settings snapshot. Off still allocates sent-result
callbacks and reports modem failures, but creates no delivery PendingIntents and
passes null delivery callbacks to both single and multipart SmsManager APIs.
Its sent row uses STATUS_NONE, so Off cannot be mistaken for delivered or
permanently waiting for a report that was never requested. On requests reports;
unsupported or absent carrier reports remain unconfirmed. The tracking record
persists the report choice under `<token>.reports`; later settings changes do
not reinterpret existing sends. Pre-existing records without this key retain
the previous reports-On behavior.

Service centre offers an explicit **Network default** and an **app override**.
Network default passes null as SmsManager's `scAddress`; the override passes the
validated app number to both `sendTextMessage` and `sendMultipartTextMessage`.
This never reads or updates the carrier/SIM SMSC. Android, the modem or carrier
may reject or ignore the override. No hidden SMSC API, Shizuku SMSC write, or
claim of a recovered carrier number is made.

Voicemail number opens directly in the numeric editor (pim-followup-01
185-215). Look up when empty uses the permission-gated contact picker to
fill the field. OK saves the app number. Back cancels even after clearing
every digit. More offers Copy all and Paste with number validation. Its
extra Settings softkey retains the native **SIM/default voicemail** reset.
The confirmation omits the original hold-1 call instruction. Check voicemail actually uses this choice to prefill native Dial;
saving a number does not open Dial or place a call. It does not update the SIM's
voicemail configuration. READ_PHONE_STATE remains optional for fallback lookup.

The two Messaging entries and Sounds & alerts share a picker. The stable raw resource name stays in the private preferences alongside the existing incoming notification switch. The original `sony_messages` channel remains the default. Send errors and reply prompts continue to use it. Off suppresses future incoming alerts and leaves storage unchanged. No sound uses a low-importance notification channel without a sound.

Android does not allow an app to change an existing channel's sound. A confirmed tone uses a separate fixed ID for that tone, created on demand. The launcher never deletes production channels. If the original or selected channel is blocked, new incoming alerts stay blocked. A quiet original channel keeps an otherwise audible selection quiet. App notification permission, system mode and user overrides still apply.

See the [picker walkthrough](../docs/release-0.39.0.md) for keys and limitations.

Validity period, message type, signatures, cell broadcast and WAP push
settings are not claimed functional. This app does not intercept their original
IDs or expose inert controls for them. The generic Settings module may still
show an unsupported notice for those leaves.

This reconstructs application behavior on Android storage. Exact original
Messaging editor/reader geometry, read/unread artwork, firmware pagination,
delivery strings and animation timing have not been independently recovered or
pixel-qualified. The shared source-backed chrome is not proof of entire-app
firmware equivalence.

## Host intent contract

Explicit target: `dev.k770.nativeui.NativeLauncherActivity`.

* Action: `dev.k770.OPEN_APP`.
* Extra `entry_id`: original leaf, e.g. `Msg_Inbox` or `Msg_WriteNew`.
* Extra `arguments`: Bundle with optional `message_id` long, `thread_id` long,
  `address` String, `body` String.
* Notifications target this native Activity only, with immutable PendingIntents.
* `MessagesContract.composeArguments(Intent)` parses external SENDTO/quick-response
  content as bounded, untrusted editor prefills. Nothing sends on `open`, launch,
  role change, receive, restore, or quick-response service invocation.

The host calls resume/pause/destroy, activityResult and permissionResult.
Messages request IDs are 7710 (SMS role) and 7711 (runtime permissions).

## Required manifest wiring (owned by host)

Permissions: READ_SMS, RECEIVE_SMS, SEND_SMS, RECEIVE_MMS, RECEIVE_WAP_PUSH;
POST_NOTIFICATIONS for API33+ notification visibility. READ_PHONE_STATE is
optional for voicemail number lookup. MMS uses Android telephony. Automatic retrieval needs phone-state access and separate approval for the SIM and server.
The Activity is exported and needs a SENDTO filter for sms/smsto/mms/mmsto with
DEFAULT and BROWSABLE categories. SENDTO always enters the native composer.

```xml
<receiver android:name=".messages.SmsDeliverReceiver"
    android:exported="true" android:permission="android.permission.BROADCAST_SMS">
  <intent-filter>
    <action android:name="android.provider.Telephony.SMS_DELIVER"/>
  </intent-filter>
</receiver>
<receiver android:name=".messages.MmsDeliverReceiver"
    android:exported="true" android:permission="android.permission.BROADCAST_WAP_PUSH">
  <intent-filter>
    <action android:name="android.provider.Telephony.WAP_PUSH_DELIVER"/>
    <data android:mimeType="application/vnd.wap.mms-message"/>
  </intent-filter>
</receiver>
<receiver android:name=".messages.SmsStatusReceiver" android:exported="false"/>
<service android:name=".messages.RespondViaMessageService"
    android:exported="true" android:permission="android.permission.SEND_RESPOND_VIA_MESSAGE">
  <intent-filter>
    <action android:name="android.intent.action.RESPOND_VIA_MESSAGE"/>
    <category android:name="android.intent.category.DEFAULT"/>
    <data android:scheme="sms"/><data android:scheme="smsto"/>
    <data android:scheme="mms"/><data android:scheme="mmsto"/>
  </intent-filter>
</service>
```

SMS setup is explicit and user-mediated. API29+ uses RoleManager ROLE_SMS;
API26–28 uses Telephony ACTION_CHANGE_DEFAULT with the actual applicationId.
No shell role grants, permission grants, settings writes or root access are used
by product code. The role and runtime permissions are checked again before send.
Non-role users can read if Android grants READ_SMS, maintain local drafts and
templates, and open the enrollment screen; provider writes require the role.

## Data, delivery and lifecycle

Telephony.Sms is the inbox/outbox/sent/provider-draft source of truth. A single
serial worker handles queries, writes, modem dispatch and callbacks. An Activity
ContentObserver refreshes the UI after changes and unregisters on pause/destroy.
Queries use a bounded latest-1000 snapshot; an explicit notification message ID
can additionally load an older row. Browsing older history/paging and contact
display-name lookup are remaining gaps. Thread views are within that snapshot.
Saved items are a local set of Telephony SMS row IDs, not copied message bodies.

An active SMS editor is journaled privately, including cursor in lifecycle state.
Explicit local Save archives that journal as a draft row. Provider Save clears
the journal only when it still matches the submitted text, number and prior ID.
A canceled edit leaves the previous saved version intact.
Opening another external composer/reply archives the previous local draft.
Provider drafts are saved explicitly; local archived drafts remain accessible in
Drafts when SMS permissions/role are absent. Templates and saved-ID metadata use
private preferences. Local draft writes use SharedPreferences.apply, so abrupt
power loss before the asynchronous filesystem flush is not claimed durable.

Before sending, the full message is inserted into Telephony outbox and a UUID
tracking record is synchronously persisted. Each multipart piece has a unique
explicit sent PendingIntent and, when requested, delivered PendingIntent
(URI includes UUID/phase/part).
Sent callbacks are one-shot; delivery callbacks allow intermediate reports.
API31+ FLAG_MUTABLE is necessary for Android to add modem errorCode and
delivery-report PDU extras. These mutable intents target the private explicit
SmsStatusReceiver only; notification launch PendingIntents use FLAG_IMMUTABLE.
No implicit mutable intents are created.

All parts must acknowledge success before the provider row moves to Sent.
Any failed sent part makes the message Failed and retains error information.
Raw delivery reports determine complete/pending/failure; absence of a report
remains unconfirmed. An early delivery callback is not overwritten by later
sent acknowledgements. Duplicate final callbacks are ignored, and a failure
cannot be overwritten by successful other parts. A process restart does not
retry or automatically send any queued row. A force stop, reboot before callback,
carrier limitations, ambiguous modem result or failed-part transmission can
leave an unconfirmed state; retry is an explicit user decision. Partial multipart
failure can still deliver some parts. Multi-SIM selection uses Android's current
default SMS subscription; this app has no native SIM picker.

SMS_DELIVER is accepted only while default SMS role holder; the manifest's
BROADCAST_SMS signature permission protects its exported receiver. Incoming
multipart text is assembled and persisted with unread/seen flags, thread,
timestamps and subscription metadata, then a native notification is posted.
Notification denial does not discard the stored SMS. No extra SMS_RECEIVED
listener inserts duplicate copies.

WAP_PUSH_DELIVER is protected by BROADCAST_WAP_PUSH and checks both MIME and role.
Raw `data` and optional WAP `header` are preserved as private files under
`files/mms-wap/`, with per-message receipt/subscription/transaction JSON metadata.
Inbox and Drafts always include a Multimedia messages row. Both open
MmsInbox with a drafts flag. Drafts lists private drafts and Inbox lists all
other private MMS records, including outgoing results. The WAP receiver indexes
notifications locally. Downloads require enrollment. Manual is the default. See [MMS settings](mms-native.md) for automatic retrieval.
MMS uses the Android carrier profile. Carrier interoperability and device UI
are outside these host checks.

RespondViaMessageService additionally requires SEND_RESPOND_VIA_MESSAGE. It
accepts only actual RESPOND_VIA_MESSAGE intents with an SMS-family URI and a
nonempty caller-supplied EXTRA_TEXT while default role holder. It opens a native
review composer and posts a notification as a fallback for background-launch
restrictions. It never directly invokes SmsManager.

## Validation and remaining qualification

Run the isolated host runner:

```powershell
python android-launcher/fidelity/messages-native/verify_messages.py
```

It uses the installed JAVA_HOME and ANDROID_SDK_ROOT/ANDROID_HOME, temporary
outputs, and no root Gradle/test runners. `MessageRulesTest` has 52 checks for safe recipient parsing,
blank/oversized/Unicode bodies (including separator-only LF/U+2029 messages), multipart pending/all-success/failure reduction,
and modem error descriptions. `MessageSettingsTest` has 70 checks for persisted
settings, exact route policy, rejected values, voicemail precedence, immutable
dispatch snapshots, single/multipart scAddress and callback forwarding, and
delivery status reduction. Its transport is a host spy, never SmsManager.

`MessageSettingsLifecycleTest` has 32 checks and drives the actual SonyMessagesApp and SonyEditor
with host-only repository, permission and rendering boundaries. It checks
native navigation, explicit setting saves, draft isolation, unsaved editor
restore without side effects, actual saved voicemail → Dial arguments, and
cancellation of stale voicemail navigation. MessageCopyTest covers empty
Back, explicit reset, lookup isolation, private copy/paste, mark cancellation,
forward and reverse source offsets, a supplementary character and both line
separators, draft preservation, recreation and short-# preview state. The
controller spy checks arguments only. It cannot verify Canvas pixels or the
delayed callback timing. These stubs are confined to
`fidelity/messages-native/host-stubs`, outside the Android source sets.
The runner also validates original IDs, duplicate declarations and labels against
menu.ml and the linked source text, the pre-goAsync result capture, and the
unchanged notification channel identity. `MessageTrackingTest` adds 10 checks
against the actual receiver's decoder, including the empty delivery array
persisted with reports Off and early delivery results. All checks send zero
external SMS.

`MessageComposeLifecycleTest` has 78 checks for the original four-choice popup,
MMS and Email routes, draft archiving only on actual SMS entry, body-first
external prefills, chooser/body/recipient restore, numeric input profile,
sentence-case configuration. `MessageContactsTest` exercises denied and granted
access, revocation, stale callbacks, keypad filtering, restored number selection,
review without dispatch and both MMS folder routes. `MessageSendReviewTest` has
47 checks for the captured T9-Off More rows, review rendering, no-send navigation,
legacy-state migration, interrupted-dispatch recovery and guarded explicit Send. Exactly one deliberate Send
in that host test reaches an **in-memory repository spy**, never SmsManager or
an Android device. `MessageRecipientMoreTest` adds 35 checks for numeric and
review menus, private paste, contact cancellation and selection, draft changes,
restore and Send gating with zero dispatches. `MessageExitTest` adds 33 checks for exit navigation, cursor
preservation, save/discard/cancel, restore without storage side effects and one
explicit provider-spy draft write. `MessageSymbolsTest` adds 424 checks against
the actual shared palette's 98 source bytes and SHA256, all 37 literal insertions
and 12 PUA rejections through the actual controller, cursor/journal behavior,
capacity, cancel, restore and the restricted first-page navigation. The source
bytes come from the pinned verification report, not a duplicate palette stub.
`MailboxTest` adds 22 checks for legacy titles, editing and restoring,
title copy and paste, stale edits, the unfinished journal and insertion by title.
The isolated runner passes 803 counted Java checks plus the contacts and copy
suites, source-label/route checks and actual Java8/API35 package compilation.

On an isolated emulator without the SMS role or SMS read access, run
`adb shell am instrument -w dev.k770.launcher.test/dev.k770.nativeui.MailboxDeviceTest`.
This runner uses separate private preferences and synthetic rows. It drives
actual Android key dispatch, checks deletion by the surviving IDs, verifies
sender and message focus after insertion and exports 41 comparison frames.
The MMS and Email checks intercept the composer arguments before routing.
No provider rows, accounts or modem dispatches participate.
`ShellImprovementsDeviceTest` independently checks journal equality on
editor recreation and rejected symbol insertion. A draft timestamp must
only change with the address, body or draft identity.

Standalone javac API35 compilation of this package plus its actual shared UI
sources passes with Java8 source/target (deprecation/bootstrap warnings only).
Gradle, lint, device/emulator execution, role enrollment, provider permissions,
inbound injection and end-to-end send/delivery are owned by the root integration
task and are not claimed passed by this document. No real-number send test was
performed.


## API 36 editor comparison in v0.11.0

ShellImprovementsDeviceTest renders the isolated message body after 2 and #, then exercises Mark & copy on the text A space a. Back returns to the editor with the text unchanged. The candidate strip at [184,32,230,56) matched 977 of 1,104 pixels in the original sms-case-one capture. The line break and paragraph glyphs still differ. The marked span uses actual theme colors without inserting delimiters into the message.
