# Native Email

The Email controller handles `Messaging_Email` and the nine `Msg_Email_*` entries declared in `SonyEmailApp.ENTRIES`. Menu routing, manifest permissions and shared drawing controls belong to the enclosing shell.

## Capture evidence

The evidence below comes from `artifacts/native-offline-exhaustive/`. These are offline compatibility captures. They establish visible states and labels only.

| Capture | Observed state |
| --- | --- |
| `settings-finish-full-shell-06/email-root-actual.png` | Write new, Inbox, Drafts, Outbox, Sent email, Saved email, Settings. Select and Info softkeys. |
| `settings-finish-full-shell-06/email-settings-list.png` | Populated Inbox with subject above sender and View / More. The filename is misleading. |
| `pim-followup-01/step-011.png`, `step-021.png` | Setup required with Yes / No, then account name editing. |
| `pim-followup-01/step-023.png`, `step-026.png`, `step-031.png` | Settings heading, setup instructions, POP3, username, password, outgoing server and advanced settings. |
| `pim-followup-01/step-046.png`, `step-061.png` | Account settings, New account and selected account. |
| `pim-followup-01/step-057.png` | Empty Inbox, divider and Send&rec / Accounts. |

Shared list, paired-row, editor and popup controls approximate these screens. Icons, exact row positions, disabled states, account indicator, setup wording, text wrapping and pixel fidelity remain unverified. The controller does not seed a synthetic Welcome message. Send, receive, advanced TLS choices and local error dialogs are adaptations.

## Controls and data

- Write new with no selected account offers setup. Back cancels the initial name editor. Back from named account settings saves locally. Advanced settings hold ports and the separate outgoing login. Pause discards unfinished account edits.
- Password editors start empty. Back leaves the prior value unchanged. OK replaces it, including with an empty value. Changing a server or login clears its previous password unless a replacement was entered. The worker returns presence markers to the UI. Account credentials are excluded from saved instance state. Unsaved message text and recipients can be in the Android state bundle.
- Back from message composition offers Save message, Don't save and Continue writing. More → Send queues a local Outbox item before asking for confirmation. Cancel leaves it ready. A held key cannot approve the prompt. Restoring a confirmation never initiates transport.
- Empty folders expose Send&rec. A populated Inbox exposes it under More. Receive requests at most the latest 30 messages and never flushes the Outbox. Deletion affects local copies only. A subsequent sync may fetch them again.
- The private no-backup store uses Android Keystore AES-GCM and AtomicFile. The writer syncs and checks the published nonce and length. SMTP submission requires a persisted SENDING state. Interrupted or uncertain attempts become UNKNOWN and cannot be retried automatically. ACCEPTED means the outgoing server accepted DATA. Recipient delivery remains unconfirmed.
- IMAP and POP3 use implicit TLS. SMTP uses implicit TLS or mandatory STARTTLS. The client requests TLS 1.2/1.3 and endpoint identification. Password authentication, simple ASCII addresses and bounded text MIME are supported. Attachments are counted only. OAuth, provider discovery, scheduled checks, push, alerts, remote deletion and full mailbox replication are unavailable. AutoConfig gives manual setup guidance and Debug shows local counts.

## Focused validation

Run `python android-launcher/fidelity/email-native-tests/run_tests.py` from the workspace with the existing JDK, Android API 35 jar and compiled shared shell classes. The runner creates temporary classes and a disposable localhost certificate under its own directory.

| Check | Result |
| --- | --- |
| Java 8 model, codec, MIME, synthetic protocols, cancellation, delivery recovery and TLS | 140 assertions passed |
| Logical keys and lifecycle with real SonyEditor, host Android/UI stubs, in-memory store and a connector that rejects all connections | 79 assertions passed |
| Focused javac against API 35 including production EmailStore and SonyUi | Passed with the source 8 bootstrap classpath warning |

The loopback fixtures exercise untrusted certificate and hostname rejection, verified IMAPS, SMTPS and an SMTP STARTTLS handshake. POP3 command handling uses a scripted loopback connector. No real accounts, external servers, actual mail, device or root build were used. Host tests do not exercise Android Keystore, filesystem crash durability, platform TLS behavior, Android parceling, shell integration or rendering.

## Email menu and Inbox comparison, v0.5.0

The retained original email-root-actual.png shows seven rows. The visible
profile omits AutoConfig and Debug while preserving both source routes. Info
opens the selected entry's original help text. Back returns to the same row.
The separate email-settings-list.png actually shows an Inbox with one
unread message. Its envelope is 60749 at (4,68), with 359 exact opaque
pixels. The Android Inbox uses this icon, a two-line subject and sender,
and a one-pixel separator. The unknown sender label is used for empty From.
The original welcome mail is evidence only and is never added to user data.

See email-native-tests/study_icons.py and email-icons.json for the eight
opaque-pixel comparisons. Read-message artwork, disabled-state rules,
scrolling geometry and Android font rasterization remain unqualified.
