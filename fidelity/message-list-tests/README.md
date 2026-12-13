# K770 message lists

Run `.venv/Scripts/python.exe -B android-launcher/fidelity/message-list-tests/check.py` from the repository root with JDK 17 and Android SDK 35. The test compiles the production view and records its draw calls on the host using the real MenuMotion, icon, symbol and language decoders. When the three local capture directories are present it also compares every opaque source pixel at seven placements after the launcher's channel swap and LCD RGB565 conversion.

## LCD evidence

[Final-local review](../../../docs/k770-offline-coverage-final-local.md) identifies the saved draft and copied text template. Frame numbers below refer to the unscaled 240 × 320 original LCDs.

| Run and steps | Observation |
| --- | --- |
| `research/offline-final-local-native/runs/final-local-02` 365 | Draft preview above `(no recipient)`, Edit / More. Envelope 60844 at (4,68), 415 matching pixels. Highlight (18,64) 194 × 58, divider y150. |
| Same run 303, 305, 339, 343 | New template starts at x4 without an icon, Add / blank. Other titles start at x31, Use / More. Text template 60840 and picture template 60780 at (4,99) match 415 and 317 pixels. Rows advance 31 pixels. Dividers at y204 and y173. |
| `artifacts/native-offline-exhaustive/pim-followup-01` 517, 719, 721 | Short text draft and Mark several. The envelope stays visible. Checkboxes 58912 and 58916 at (202,68) match 256 and 268 pixels. |
| `research/offline-messaging-route/runs/mms-local-route-01` 338 | Picture draft 60843 at (4,68), 317 matching pixels. |

The symbol table resolves byte-identical draft and template art through `MSG_UI_UNSENT_TEXT_MESSAGE_ICN` and `MSG_UI_TEXT_TEMPLATE_ICN`. The English slots for New template, (no recipient) and (no subject) are 4660, 4670 and 4674. The caller supplies localized labels, one primary and one detail per row. An empty detail selects the compact layout. IDs 58912 and 58916 request draft marking.

## Limits

No populated SMS Inbox or multi-message Drafts frame was established. The 61-pixel pitch follows SonyUi.emailFolder. Inbox uses the plain and read text envelopes. Saved messages retain the provider type. Scrolling, entrance, highlight travel and selected-line pan reuse adjacent list conventions. The host canvas checks coordinates and motion with fixed advances. Android font rasterization and handset timing remain unverified.
