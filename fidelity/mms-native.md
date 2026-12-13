# Private picture-message composer

The six internal entries in the bundled Sony menu open in `SonyMmsApp` (app ID `mms`). Read `page` and zero-based `row` from its saved bundle. A direct radio selection saves and exits to the caller, with separate approval for automatic retrieval. Back exits without saving. Inside `Msg_Sett_MMS`, selection or Back returns to `SETTINGS` on the same row.

| Route | Page | Settings row | Choices in order | Fresh default |
|---|---|---:|---|---|
| `Msg_Sett_Unified_ValidityPeriod` | `VALIDITY` | 9 | 1 hour, 12 hours, 1 day, 1 week, Network maximum | Network maximum |
| `Msg_Sett_Unified_AutoDownload` | `DOWNLOAD` | 1 | Always, Ask in roaming, Not in roaming, Always ask, Off | Always ask |
| `Msg_Sett_Unified_Filter` | `FILTER` | 8 | Advertisements, Anonymous | Both marked |
| `Msg_Sett_Unified_ResizeMode` | `RESIZE` | 6 | Off, 640 x 480, 320 x 240, 160 x 120 | Off |
| `Msg_Sett_Unified_Layout` | `LAYOUT` | 2 | Bottom, Top | Bottom |
| `Msg_Sett_Unified_CreationMode` | `CREATION` | 7 | Unlimited, Alert, Limited | Alert |

Use the saved selection when testing an existing profile. Move the cursor, cancel and reopen to check the original mark. Select a different row, reopen to check persistence, then restore the original value. Creation mode's right softkey opens `NOTICE` for Info.

## MMS settings in v0.33

Use Centre or the left softkey to change a filter mark and the right softkey to save both. Back cancels. See [labels](mms-settings-label-tests/README.md) and [picker measurements](mms-settings-view-tests/README.md).

Validity applies to the next outgoing MMS. Network maximum omits the expiry header. See [wire checks](mms-header-tests/MmsHeaderTest.java). SMS validity remains carrier controlled.

Unmarked classes get a quiet Filtered MMS entry in the private list and are available for explicit inspection. Filtering depends on the notification headers. Off suppresses download alerts. Not in roaming suppresses them on known roaming. Always ask and Ask in roaming use the regular incoming alert and manual Download whenever approval is needed.

After a successful retrieval, the settings screen can offer its SIM and origin for approval. Selecting an automatic mode requires reading the charge notice and confirming with the left softkey. The approved origin never follows a later change automatically. Manual modes clear the approval. The protected receiver indexes a new notification before possible dispatch, checks size, class, expiry, server, SIM, [cellular state](mms-network-tests/README.md) and a one-minute throttle. Duplicate records never dispatch again while retained. Unknown results do not retry. The original delivery archive remains private. Android determines routing and carrier behavior.

Run `dev.k770.nativeui.mms.MmsSettingsDeviceTest` against the instrumentation APK. It uses isolated preferences, local WAP records and a fake transport. Real network switching, server behavior, billing and device roles remain unverified.

## Voice recording and lookup in v0.32

The Voice message choice and standby Voice message action open the recorder.
The first recording needs an explicit start after any permission request.
The recorder uses a private cache descriptor. Interruption cancels the
current take. Reviewed bytes stay in memory until the user applies them.
A retake keeps the previous audio available until valid audio arrives.
The first Send saves a new private draft and opens recipient selection.
A supplied standby number is editable. Save message opens the private
drafts list. No audio bytes are placed in Android saved state.

The Sound page offers From recorder and From file. An existing sound
adds Play and Remove. Use replaces sound on the current slide after
counting the space freed by the previous sound. A picture and its caption
survive. The recorder compares the on-disk draft with its original
under the MMS lock. A changed or missing record offers a separate
copy with a fresh ID. Templates remain separate until explicitly saved. Audio uses
AMR-NB speech frames and 20 ms timing with a one-second slide minimum.

Contacts look-up also opens from the number editor. Filter the list with
name digits or phone digits. A contact can have multiple numbers.
Selecting a number returns to the editor for review. The final Send
requires a rendered confirmation, the left softkey and SMS enrollment.

See the [voice labels](voice-label-tests/README.md),
[recorder artwork](voice-view-tests/README.md),
[recording tests](voice-recorder-tests/README.md),
[clip checks](voice-clip-tests/README.md) and
[recipient tests](mms-recipient-tests/README.md).

## Templates and audio in v0.24

See [original slide assets](stock-mms-tests/README.md),
[writer comparisons](mms-composer-tests/README.md) and
[transport checks](mms-slide-tests/README.md). Each slide can carry a JPEG
and a sound with a millisecond duration. Legacy records remain readable.
Good morning plays for 4 and 4.5 seconds, Good night for 4 and 4 seconds.
Both include first-slide AMR. The stock presentations are protected.

Preview from Templates opens without a draft. Use creates an independent
draft with a new ID and a blank recipient and subject. Edit template keeps
edits in memory until Save. Activity recreation can discard unsaved template
changes. Private copies are kept separately from message drafts. Composer
More offers Save as template. The recovered toolbar graphics are paired with
the available Android actions. PictureMessageDeviceTest runs muted with
private fixture files. Actual sound output and carrier delivery need a device.

## Evidence and scope

The pim-followup-01 captures at steps 219–233 show the creation and scaling choices and their checked values after reopening. Steps 235–249 show the reception settings. Downloads start in manual mode. Steps 429–433 show Layout → Text position in a template editor. Steps 435–445 cover other editor actions. The native composer opens Text position directly from More → Layout. Background editing and the small position illustrations are absent.

The global position applies to new slides, including the first slide of a new message. Existing slides retain their own position in the draft, preview and outgoing SMIL. Changing More → Layout affects the active slide only. The captures do not establish firmware persistence for that edit.

JPEG and PNG imports fit inside the selected rectangle in encoded pixel orientation. Scaling keeps aspect ratio, never enlarges, and re-encodes only oversized pictures. Smaller pictures and Off preserve the original bytes. GIFs requiring reduction are refused to avoid flattening animation. With scaling enabled the input ceiling is 8 MiB. The existing pixel, final payload and message-size limits still apply. The private copy can lose metadata on re-encoding. The source document is read only.

The firmware help describes content restrictions without giving thresholds. The local rule applies to pictures over 640 x 480 after scaling. Unlimited permits them, Alert stages a replacement on `IMPORT_CONFIRM`, and Limited refuses them. No, Back or recreation discards an unconfirmed replacement. A successful import returns to `COMPOSE`. Import failures use `NOTICE`. No setting initiates a transfer or changes radio state.

## Verification

From the launcher directory run `powershell.exe -NoProfile -ExecutionPolicy Bypass -File fidelity/mms-native-tests/Test-Mms.ps1 -Api35`. The host suite checks dimensions, sampling, policy, staged replacement, payload bounds, private draft and SMIL round trips, and existing transport fixtures. API 35 compilation includes the shared UI sources. Android bitmap codecs, picker lifecycle, rendering, preferences and route dispatch still require device verification.
