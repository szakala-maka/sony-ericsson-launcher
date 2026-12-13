# Message reader and folder actions

Run these checks from the checkout root with JDK 17 and Android platform 35
under `ANDROID_HOME` or `ANDROID_SDK_ROOT`.

```text
.venv/Scripts/python.exe -B android-launcher/fidelity/mail-action-label-tests/check.py
.venv/Scripts/python.exe -B android-launcher/fidelity/mail-action-label-tests/evidence.py
```

The first check compiles the helper with production SonyUi for Java 8. The
host test reuses the message-tone SonyUi stub and production OriginalLanguage
decoder. It checks the complete English inventory, exact slot identities,
nonblank results in en/ar/az/ru/tr/uk, and fallback on missing or failed
lookups. The second check needs the two local offline runs below. It checks
the raw PPM frames against their reports and pinned image hashes below the
status strip, verifies recorded keys between frames and compares pixel regions.
The label readings below are visual observations.

## Original 240 × 320 LCDs

In `artifacts/native-offline-exhaustive/pim-repeat-02` the saved draft has
no recipient. Step numbers refer to `step-NNN.png` and `step-NNN.ppm.z`.
Keys come from the action ranges between captures in `report.json`.

| Step | Keys since previous listed frame | Visible result |
| --- | --- | --- |
| 604 | Starting frame | Drafts list, Edit / More |
| 606 | Right softkey | Send message, View, Details, Save message, Delete, Delete all msgs. Select on the left. |
| 608 | Down, left softkey | Reader, underlined digits, Edit / More |
| 609 | Down | White digits on black, grey Call on the left, More on the right |
| 612 | Down twice | End of the highlighted digits, grey Call / More |
| 614 | Back | Drafts list, Edit / More |
| 616 | Right softkey | Same list menu as 606 |

In `research/offline-final-local-native/runs/final-local-02`, 252 → 254
opens the same list menu. Down highlights View at 255. The left softkey
opens the mixed-content reader at 257 with Edit / More. Its first three
rows lack the black underlines at x1–220, y120/144/168 seen in 608 above.
After scrolling, Back returns to the list at 265. The right softkey reopens
the list menu at 267.

These runs establish a visible More softkey in the reader and a Call state
for selected digits. They leave the reader's More menu contents, number
recognition rules, reason for the grey Call label, and action outcomes
unverified. Neither run establishes a populated Inbox reader, search flow,
Use number submenu or sender/recipient actions.

## Exact English keys and selected slots

Pass static UI keys to `MailActionLabels.text(ui, english)`. Keep addresses,
message text, contact names and queries separate. All 34 choices match the
English pack exactly. The five folder IDs follow the original
`MENU_MSG_*_TXT` symbols in `sony/linked/menu-links.json`.

| Group | Keys and slots |
| --- | --- |
| Search | Find 530, Search 5458, No matches 2558, Results 6863 |
| Controls | Open 2245, Select 2270, More 2232, Back 2976, OK 2243, Cancel 2166, Clear 8362, Done 2194 |
| Numbers and contacts | Call 2161, Call number 7477, Save number 4758, Numbers 2519, Number 4898, New contact 2542, Save to Contacts 2652 |
| Message actions | Message 4967, Send message 2271, Copy 2200, Details 4953, From 4556, To 4910, Edit 2196, Reply 4723, Forward 4550, Delete 2193 |
| Folders | Inbox 3655, Drafts 3645, Outbox 3660, Sent messages 3662, Saved messages 3661 |

Duplicate English strings leave the exact firmware binding uncertain.
Common controls follow adjacent resolvers. The messaging range supplies
Save number, Number, Message, Details, From, To, Reply and Forward. Forward
4550 has the message sense, while 7583 translates as browser navigation.
Find, Search, No matches, Results and Call number reuse wording from other
contexts. These are translation choices. Slot presence alone gives no
evidence of availability or order in the reader.

Eight keys have no exact match among 8,898 English resources and pass through
unchanged in every language — Search messages, Call sender, Use number, Sender,
Recipient, Send text message, Add to Contacts and Find next. In particular,
`Send text msg` (2274), `Add to Contacts?` (2348) and `Recipients` (4719)
differ in abbreviation, punctuation or number.
