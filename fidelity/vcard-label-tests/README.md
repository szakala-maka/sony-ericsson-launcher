# Contact exchange labels

Run `python -B android-launcher/fidelity/vcard-label-tests/check.py` from the
checkout with Python 3, JDK 17 and Android SDK platform 35 under `ANDROID_HOME`
or `ANDROID_SDK_ROOT`. The check compiles the Java 8 resolver against the
production SonyUi, then uses a host stand-in and the production OriginalLanguage
decoder to verify every selected slot in en, ar, az, ru, tr and uk. It also
checks unknown keys, missing or blank text, and lookup failures. The host test
uses no contacts, device, Gradle build or private capture files.

Call `VCardLabels.text(ui, english)` with static UI labels only. The lookup is
exact and uses the active pack on each call. Pass contact values through
separately. Form keys such as `Name:` (2541) include punctuation. Plain field
names such as `Name` (3228) and the job title `Title` (3233) use separate
entries. The field key `Info` (3229) differs from the short help key (2209).

## Original offline LCDs

References are relative to `artifacts/native-offline-exhaustive/`. They record
the original UI in compatibility runs.

* `pim-followup-01` steps 897–901 and 914–915 show the Contacts list and
  its More menu. The rows in order are Open contact, Make video call (grey),
  Send message with a submenu, Edit contact, Send contact with a submenu,
  Default number, Delete contact and Options. The left key reads Select.
  The action log shows soft-right at 898, four Down presses by 900 and
  Down then OK at 902. Step 902 shows Default number. The capture leaves
  the Send contact submenu contents and order unknown.
* `pim-recovery-01` steps 362 and 370 show a name-only entry with Edit
  contact, Send contact, Delete contact and Options. `pim-deep-01` steps
  065–067 show Send contact in the reader's More menu too.
* `pim-followup-01` steps 1012–1013 show Options with Speed dial, My
  business card, Groups, SIM contacts, Special numbers and Advanced in that
  order. The keys read Select and Info. Step 1014 enters Groups.
* `files-deep-a` steps 041 and 100 show View for a picture and Open for a
  folder. Step 159 shows Contact picture under Use as. These frames give
  no evidence of an action for opening a contact file.

## Source evidence and limits

The original `tpa/preset/system/menu/menu.ml` gives FileManager and Phonebook
internal links. Their desktop title IDs are 1126 and 3694 in
`linked/menu-links.json`. The resolver follows ContactLabels for the
phonebook's Contacts title (2379).

* R8BC004 MAIN contains `PB_UI_Send_vCard_Choose_Carrier_Page`, creation,
  picture exclusion and send-object page names. The phonebook warning at
  2616 addresses picture exclusion for text messages, followed by Send
  anyway? at 2617. Transfer labels include As text message (5315) and
  Via Bluetooth (5317). Slot order alone cannot establish menu order.
* MAIN's `PB_UI_BusinessCard` page names cover options, add, edit, delete
  confirmation and sending. My business card (2529), Edit my card (2418),
  Delete my card (2401) and Send my card (2659) refer to the owner's card.
  Business card (4399) is the generic wording.
* `PB_UI_Receive_vCard` page names distinguish existing and new contacts,
  access checks, stream acceptance, rejection and memory limits. The
  phonebook pack includes Add to Contacts? (2348), Incoming contacts (2349),
  Add all to Contacts? (2350) and single and plural result messages
  (2693–2700). MAIN associates `PB_Backup.vcf` with memory card backup
  and restore. A File manager import route remains unconfirmed.
* The original `tpa/syncmlds/contacts.xml` advertises text/x-vcard 2.1 and
  text/vcard 3.0. Both describe N, TEL, NOTE, ADR, EMAIL, ORG, TITLE, URL
  and BDAY. These SyncML capabilities leave the send checklist and file
  picker behavior unspecified.
* Import (3061) and Send as text message (3122) are generic wording in the
  feed reader group. None of the six translations mentions a feed. Use
  the latter only for SMS. Save to file, Share vCard and Send as text pass
  through unchanged. The English pack has no exact match for those keys.
