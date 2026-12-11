# Native Messages application

`native-shell/src/main/java/dev/k770/nativeui/messages/SonyMessagesApp.java`
implements `SonyApp`, constructor `SonyMessagesApp(SonyUi)`, `appId() == "messages"`.
It accepts the original leaves `Msg_WriteNew`, `Msg_Inbox`, `Msg_Drafts`,
`Msg_Outbox`, `Msg_SentItems`, `Msg_SavedItems`, `Msg_Templates`, `Msg_VoiceMail`.
The host retains the original Messaging menu and routes its leaves here.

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

Inbox lists sender threads, marks unread threads with `*`, opens a thread's
messages and then a scrollable reader. Opening a reader marks only that incoming
message read/seen, when this app holds the SMS role. Selecting a thread does not
mark all its messages read. Reader supports Reply, Forward, Save/Remove from
saved, delete with confirmation, and edit/resend for failed outgoing messages.
Deleting a pending outgoing row cannot cancel a modem dispatch, and its
confirmation says so. Thread rows show body previews; the reader includes
address, timestamp, status and full text. Physical Clear deletes the selected
message after confirmation, or a code point in an editor.

Composer steps are recipient → body → action list. Recipient uses numeric
SonyEditor; body uses physical-key multi-tap SonyEditor, including Unicode input
from a physical keyboard. Send is a distinct selected action. One recipient and
1–4000 UTF-16 code units are supported; pause/wait, group, URI and alphanumeric
destinations are rejected. SmsManager handles GSM/UCS-2 division. User templates
can be created, used and deleted; no unrecovered firmware templates are invented.

Voicemail opens the native `Dial` app via SonyUi with `number` if
TelephonyManager supplies a voicemail number under READ_PHONE_STATE; otherwise
it opens an empty native dial editor. No automatic call or ACTION_CALL is used.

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
optional for voicemail number lookup. Internet/MMS-download support is absent.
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

An active editor is journaled privately, including cursor in lifecycle state.
Opening another external composer/reply archives the previous local draft.
Provider drafts are saved explicitly; local archived drafts remain accessible in
Drafts when SMS permissions/role are absent. Templates and saved-ID metadata use
private preferences. Local draft writes use SharedPreferences.apply, so abrupt
power loss before the asynchronous filesystem flush is not claimed durable.

Before sending, the full message is inserted into Telephony outbox and a UUID
tracking record is synchronously persisted. Each multipart piece has a unique
explicit sent and delivered PendingIntent (URI includes UUID/phase/part).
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
Inbox exposes the pending MMS count as a separate informational row. This is not an MMS provider import,
download, attachment viewer, MMS composer or interoperable MMS implementation.
MMS content is not fetched, decoded or silently presented as supported.

RespondViaMessageService additionally requires SEND_RESPOND_VIA_MESSAGE. It
accepts only actual RESPOND_VIA_MESSAGE intents with an SMS-family URI and a
nonempty caller-supplied EXTRA_TEXT while default role holder. It opens a native
review composer and posts a notification as a fallback for background-launch
restrictions. It never directly invokes SmsManager.

## Validation and remaining qualification

Host test: compile `MessageRules.java` and
`fidelity/messages-native/MessageRulesTest.java`, run
`dev.k770.nativeui.messages.MessageRulesTest` (48 checks passed). Tests cover safe recipient parsing,
blank/oversized/Unicode bodies, multipart pending/all-success/failure reduction,
and modem error descriptions. All tests are host-only and send zero external SMS.

Standalone javac API35 compilation of this package plus its actual shared UI
sources passes with Java8 source/target (deprecation/bootstrap warnings only).
Gradle, lint, device/emulator execution, role enrollment, provider permissions,
inbound injection and end-to-end send/delivery are owned by the root integration
task and are not claimed passed by this document. No real-number send test was
performed.
