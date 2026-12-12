# Private picture-message composer

The three internal entries in the bundled Sony menu open in `SonyMmsApp` (app ID `mms`). Read `page` and zero-based `row` from its saved bundle. A direct selection saves and exits to the caller. Back exits without saving. Inside `Msg_Sett_MMS`, selection or Back returns to `SETTINGS` on the same row.

| Route | Page | Settings row | Choices in order | Fresh default |
|---|---|---:|---|---|
| `Msg_Sett_Unified_ResizeMode` | `RESIZE` | 6 | Off, 640 x 480, 320 x 240, 160 x 120 | Off |
| `Msg_Sett_Unified_Layout` | `LAYOUT` | 2 | Bottom, Top | Bottom |
| `Msg_Sett_Unified_CreationMode` | `CREATION` | 7 | Unlimited, Alert, Limited | Alert |

Use the saved selection when testing an existing profile. Move the cursor, cancel and reopen to check the original mark. Select a different row, reopen to check persistence, then restore the original value. Creation mode's right softkey opens `NOTICE` for Info.

## Evidence and scope

The pim-followup-01 captures at steps 219–233 show the creation and scaling choices and their checked values after reopening. Steps 235–249 cover unrelated reception settings. Downloads remain manual. Steps 429–433 show Layout → Text position in a template editor. Steps 435–445 cover other editor actions. The native composer opens Text position directly from More → Layout. Background editing and the small position illustrations are absent.

The global position applies to new slides, including the first slide of a new message. Existing slides retain their own position in the draft, preview and outgoing SMIL. Changing More → Layout affects the active slide only. The captures do not establish firmware persistence for that edit.

JPEG and PNG imports fit inside the selected rectangle in encoded pixel orientation. Scaling keeps aspect ratio, never enlarges, and re-encodes only oversized pictures. Smaller pictures and Off preserve the original bytes. GIFs requiring reduction are refused to avoid flattening animation. With scaling enabled the input ceiling is 8 MiB. The existing pixel, final payload and message-size limits still apply. The private copy can lose metadata on re-encoding. The source document is read only.

The firmware help describes content restrictions without giving thresholds. The local rule applies to pictures over 640 x 480 after scaling. Unlimited permits them, Alert stages a replacement on `IMPORT_CONFIRM`, and Limited refuses them. No, Back or recreation discards an unconfirmed replacement. A successful import returns to `COMPOSE`. Import failures use `NOTICE`. No setting initiates a transfer or changes radio state.

## Verification

From the launcher directory run `powershell.exe -NoProfile -ExecutionPolicy Bypass -File fidelity/mms-native-tests/Test-Mms.ps1 -Api35`. The host suite checks dimensions, sampling, policy, staged replacement, payload bounds, private draft and SMIL round trips, and existing transport fixtures. API 35 compilation uses shared UI signature stubs. Android bitmap codecs, picker lifecycle, rendering, preferences and route dispatch still require device verification.
