# Native message signature

Register `dev.k770.nativeui.signature.SonySignatureApp(SonyUi)` for the exact entry
`Msg_Sett_Unified_Signature` and app ID `signature`. No arguments are required.
Only an explicit draft insertion action should call
`dev.k770.nativeui.signature.SignatureStore.selectedText(context)`. It returns
the saved text verbatim or the empty string. The caller owns separators, length
checks and insertion. This app never opens a composer or sends anything.

## Key checks

Start with no saved signature. Use logical Sony keys. LSK and SELECT both
activate the focused choice. UP wraps from row 0 to the final row.

| Keys in sequence | Expected result |
| --- | --- |
| LSK, 2, LSK | Save A. LIST row 0 is disabled and My signature is checked. |
| UP, RSK, UP, SELECT | PREVIEW displays A above Stop. |
| LSK, UP, RSK, SELECT, 3, 3, LSK | Stop and edit. Press 3 twice within 900 ms. Saved text is Ae. |
| UP, RSK, SELECT, CLEAR, BACK | Cancel the change. Ae remains selected. |
| DOWN, SELECT | Check No signature. The getter returns empty. |
| DOWN, SELECT | Check My signature. The getter returns Ae again. |
| RSK, DOWN, SELECT, RSK | Decline Delete signature? and retain Ae on row 2. |
| RSK, DOWN, SELECT, LSK | Confirm deletion. Row 0 enables Add, No signature is checked, and the getter returns empty. |

The private preferences file `message-signature` holds `text`, `enabled` and
`revision`. Creation enables the signature. Editing preserves its enabled
state. Blank drafts stay in the editor. BACK discards a draft. Editor More
offers Preview and Cancel. Stop in a draft returns to editing. Bundle fields
are `page`, `row`, `choice`, `scroll`, `revision` and a draft-only `editor`.
A changed revision invalidates restored drafts and confirmations.

## Evidence and limits

See `research/offline-deep-pim-followup/observations.md` and original LCDs
under `artifacts/native-offline-exhaustive/pim-followup-01/`. Steps 273–281
show creation and focus, 283–287 show the More menu and preview, 293–305
show editing and Back, and 311–313 show confirmation and removal. Warning
icon 60939 at (22,95) matched all 1,735 opaque pixels of step 311 using the
bank search. Selection while disabled, draft preview, blank handling and
the shared editor's 4,000 UTF-16 unit limit are local implementation choices.

The single-line editor approximates the slide chrome with original toolbar
icons. These icons are decorative. Longer or multiline input uses the shared
message editor. Preview is a static text view with UP/DOWN scrolling and
manual Stop. No T9, media tools, timed playback or pixel parity is claimed.

Run `python android-launcher/fidelity/signature-native-tests/run.py` from the
workspace root with JDK 17 and Android SDK 35 under ANDROID_HOME. This compiles
the real sources against Android and exercises key handling, preferences and
recreation with JVM doubles. Android disk persistence, rendering and parent
draft integration require separate device checks.
