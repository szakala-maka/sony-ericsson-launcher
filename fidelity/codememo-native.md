# Native Code memo

`codememo.SonyCodeMemoApp(SonyUi)` implements `SonyApp`, reports app ID
`codememo`, and handles only exact entry `Menu_CodeWallet`. Register
`codememo.SonyCodeMemoApp` before `organizer.SonyOrganizerApp` in the root's
existing module list. No manifest, permission, Gradle or shared-code changes are
required by this module. Root continues forwarding resume/pause/destroy and
logical Sony keys. This document supersedes the older organizer report's
Code memo deferral for this separately registered module.

## Original workflow and resources

The read-only workflow reference is `docs/k770-offline-code-memo.md`. Original
English comes from the existing verified packed `sony/fs/tpa/preset/system/language/en.lng`
through `SonyUi.text` and `MENU_CODEWALLET_TXT`, without copying research
passcodes into production or documentation.

| Workflow | Original English slots |
| --- | --- |
| Title | 3556 (`MENU_CODEWALLET_TXT`) |
| First-use instructions | 1031 |
| New passcode / repeat / checkword | 1024 / 1018 / 1025 |
| Unlock / display checkword | 1028 / 1016 |
| New code / name / value | 1013 / 1029 / 1017 |
| Edit / delete action / deletion confirmation | 1023 / 1021 / 1022 |
| Change passcode / success | 1015 / 1027 |
| Wait / full / mismatch | 1026 / 1030 / 1032 |

Original embedded line breaks are retained in the success, full and mismatch
messages. The primary list begins with **New code**. LSK/SELECT opens the
highlighted item; RSK opens **More**. More offers new/view/edit/delete/change
passcode and an explicitly native **Lock** action. BACK exits and locks from
the list; RSK/BACK cancels an editor or returns from a subordinate screen.
Delete via More or CLEAR always opens **Delete code?**, and only Yes commits
the deletion. Editing offers both name and value. Changing the application
passcode requires entering the current passcode, then new/repeat; records and
checkword survive the change. These do not modify any Android device, phone,
SIM, screen-lock or original firmware credential.

All screens use the shared original Sony Canvas, theme, input image, fonts,
physical-key multi-tap editor and softkeys. Passcode input feeds only a masked
display editor to `SonyUi.editor`. No Android widgets or substitute keypad are
introduced. Host controller tests cannot establish pixel or device fidelity.

## Native vault format and behavior

This is a native Android vault, not a reconstruction or security claim for
the firmware's cipher/master-key behavior. Four ASCII digits retain the
original passcode workflow. Wrong passcodes fail authenticated decryption and
show an honest native error while preserving the stored bytes; wrong
decryption/checkword simulation is deliberately not reproduced. There is no
automatic passcode trial, reset, bypass, import, export or recovery action.

- `CodeMemoData` bounds the native implementation to 100 records, 100 UTF-16
  code units per name/checkword and 512 per value. These limits are native
  bounds, not measured original capacity. Its versioned binary plaintext is
  used only transiently inside encryption; it is never written by itself.
- PBKDF2-HMAC-SHA256 uses 210,000 iterations, a fresh random 16-byte salt at
  creation and passcode change, and a 256-bit derived AES key. The format
  fixes and validates that KDF cost before derivation. Password specs clear
  their password arrays. Session key bytes are explicitly erasable.
- The inner envelope is `CMV1`, KDF cost, salt, fresh random 12-byte nonce,
  ciphertext length and AES-256-GCM ciphertext with a 128-bit tag. Every
  header byte is authenticated as AAD. Each save draws a new nonce, even
  while retaining the current session's salt and derived key.
- The entire inner envelope is encrypted again with a generated non-exported
  AES-256-GCM AndroidKeyStore key. The fixed alias identifies a generated key;
  it contains no hardcoded secret. The outer envelope is `CMW1`, its separate
  provider-generated 12-byte nonce and authenticated ciphertext/tag; `CMW1`
  is AAD. An existing vault with an unavailable key fails closed. It never
  silently creates a replacement wrapping key for that vault.
- Only wrapped ciphertext is stored at
  `Context.getNoBackupFilesDir()/sony-codememo-v1.vault`. No plaintext
  preferences, temporary drafts or saved-state Bundle fields exist.
  A ciphertext-only `.pending` file is written, flushed and fsynced before
  `Files.move(ATOMIC_MOVE, REPLACE_EXISTING)`. No non-atomic fallback is used;
  failure is reported and the committed file remains intact. Reads ignore
  orphan pending ciphertext. Missing/corrupt wrapping keys, unreadable vaults
  and failed commits never trigger a reset.
- A dedicated single worker performs all vault/KDF/KeyStore/file operations.
  Crypto work never runs in draw/key/lifecycle callbacks. UI operations take
  erasable snapshots for the worker. Pause, exit, destroy and restore clear
  editor/draft/data references, erase owned mutable arrays and close the
  authenticated session; `SonyApp.save()` always returns an empty Bundle.
  Cancellation clears queued plaintext results and prevents in-flight results
  from restoring sensitive UI after leaving. Already accepted Save/change
  operations may finish their encrypted commit while the UI locks; their
  bounded temporary inputs/results are erased when they finish.

Four-digit passcodes have limited entropy; PBKDF2 and device wrapping do not
turn them into strong passwords. AndroidKeyStore hardware backing is not
asserted, and its key does not require separate biometric/device authentication.
Copying the file alone is insufficient to unwrap it on another device; loss of
the application/device key makes this format unrecoverable. No guarantee is
made against a compromised running application, live screenshots, immutable
Java String/provider-buffer remnants, or forensic memory recovery. The shared
editor necessarily uses transient immutable Strings; the module drops these
references on locking rather than claiming reliable JVM heap erasure. Atomic
replacement is verified; abrupt-power-loss/directory durability is not claimed.

## Validation and root qualification

Run the bounded host suite without changing persistent execution policy:

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File android-launcher/fidelity/codememo-native-tests/Test-CodeMemo.ps1 -Api35
```

The crypto/storage suite passes **911 checks** against pure production
data/vault/atomic-file classes. It uses randomly generated, known synthetic
passcodes and an ephemeral in-memory AES wrapping key, never Android user data.
Coverage includes authenticated Unicode/multiline cold roundtrips, one known
wrong passcode, a different wrapping key, every truncated ciphertext prefix,
every single-byte outer tamper, inner salt/nonce/header/tag tampering, random
salt/nonce renewal, duplicate-create refusal, edits, deletion, successful and
failed passcode changes, closed-session refusal, mutable-array erasure,
malformed bounded plaintext and actual file reopen/replacement. Injected
partial pending writes and pre-rename failures preserve the exact committed
file and old passcode. Actual original resource labels are checked by slot.

The controller suite passes **57 checks** executing production `SonyCodeMemoApp`, `SonyApp` and
`SonyEditor` against small explicit host Android/SonyUi stubs. It checks logical
key setup/mismatch/unlock/create/view/edit/delete No/delete Yes/change passcode,
mask-only rendering, empty saved-state Bundles, pause key/plaintext clearing,
wrong-pass preservation, and cancellation both during decryption and after a
plaintext result was queued for the main thread. It never opens Android's store.

All five production classes compile with Java 8 source/target against installed
API 35 and the actual shared Sony sources. The only compile warning is the
standard Java 8 bootstrap-classpath warning under JDK 17. Full APK integration,
AndroidKeyStore provider execution, Android filesystem rename/fsync semantics,
actual lifecycle/physical keys and original pixel comparisons remain root/device
qualification work; this report does not claim them passed. No device, manifest,
Gradle, root/shared source, Git or project-memory edits were made by this worker.
