# K770 Accept calls labels

Run `python android-launcher/fidelity/accept-label-tests/check.py` from the checkout
with JDK 17 and Android SDK platform 35 under `ANDROID_HOME` or `ANDROID_SDK_ROOT`.
The first compile uses Java 8 and the production Android sources. The host test
uses the shared `../command-label-tests/SonyUi.java` stand-in and the production
`OriginalLanguage` decoder. It checks all 68 slots in en, ar, az, ru, tr and uk,
including slot selection when several resources share the same English text.

## Original screen evidence

In `tpa/preset/system/menu/menu.ml`, lines 1018–1021 bind `AllowedCallers_Id`
under Manage calls to `MENU_SCREENING_TXT`. The table in
`sony/linked/menu-links.json` resolves this to slot 3724. The Edit profile entry
at lines 1452–1455 uses slot 3493. Both say “Accept calls” in English and differ
in Ukrainian. This resolver uses the Manage calls title.

The table follows the original LCD captures and the inputs between them in
`artifacts/native-offline-exhaustive/settings-deep-b/report.json`. Step numbers
refer to `step-NNN.png`. The report records original UI in compatibility mode.
It leaves authentic boot unverified. The compressed and decompressed PPM hashes
for steps 517–535 match the report.

| Step | Input since prior row | Screen | Left / right softkeys |
| --- | --- | --- | --- |
| 517 | Open Manage calls | Call waiting highlighted, Accept calls next | Info / blank |
| 518 | Down, left softkey | Accept calls with All callers checked, then Only from list, None | Select / blank |
| 519 | Down, left softkey | Accepted calls list empty, red status icon appears | OK / blank |
| 520 | Wait 3 seconds | Accepted list with New highlighted | Add / blank |
| 521–522 | Left softkey, then wait | Contacts with A highlighted | Select / blank |
| 523–524 | Left softkey, then wait | Accepted list with New highlighted above A | Add / blank |
| 525–527 | Down, right softkey, then wait | A highlighted throughout | Delete / blank |
| 528–529 | Left softkey, then wait | A above Delete? | Yes / No |
| 530–531 | Left softkey, then wait | New alone again | Add / blank |
| 532 | Back | Only from list checked, red status icon still present | Select / Edit |
| 533 | Up, left softkey | Manage calls with Accept calls highlighted, icon gone | Select / blank |
| 534 | Left softkey | All callers checked again | Select / blank |
| 535 | Back | Manage calls with Accept calls highlighted | Select / blank |

The three-second wait is the interval between samples. The exact notice
duration is unknown. This sequence shows no Info key for Accept calls.
Slot 3723 reads “Select to reject calls from specific, or all, callers.”
The menu entry has no helptext binding. The LNG also contains “Accepted calls
list full” (6264), “No calls accepted” (6267) and “Only calls in list
accepted” (6269). The captures leave the list capacity, None action, Edit
action and behavior during actual calls unverified.

## Lookup behavior

Slots 6261–6270 supply the three choices, accepted list title, New, Delete?
and status messages. The generic “List empty” (1887) is distinct from the
observed “Accepted calls list empty” (6263). Extra shared labels such as More,
Delete all and Activate are available for callers that request them.
The captures above do not establish those actions in the original menu.

Single-line versions of wrapped English prompts resolve to the original text
with its line breaks. “Enter number” uses “Enter phone no.” (4030), following
`VideoCallLabels`. “Invalid number” uses “Invalid number.” with a trailing
newline (5760). The exact “Enter number:” (5744) and slot 5760 are blank in
Azerbaijani. Blank, missing or unreadable values and unknown keys preserve
the caller’s input.
