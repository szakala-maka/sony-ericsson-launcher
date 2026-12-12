# K770 native launcher v0.6.0 preview

Press Back once to go back. The previous short-press right softkey and
hold-to-go-back behavior has been removed. Menu remains the left softkey.
Use the separate right softkey or F2 for right-side actions.

- Jump through contacts with the keypad and choose an app-local default number.
- Edit voicemail directly. Back cancels without changing the saved number.
- Cycle SMS letter case with a short star press, copy selected text, and
  insert a saved template or signature at the cursor.
- Set MMS picture resizing, slide layout and creation mode.
- Configure sender filtering for Push service indications. Reception starts
  disabled. Accepted links are displayed as text and never opened automatically.

This is a debug-signed Android preview. The SMS clipboard is private to the
current Messages session. Signature preview is static. MMS compatibility
uses a local 640 by 480 threshold. Carrier delivery, physical keypad timing
and live contacts were not tested in this release. The emulator checks
use local fixtures and do not send messages or place calls.
