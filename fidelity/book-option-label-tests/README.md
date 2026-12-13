# Contacts option labels

Run `python -B android-launcher/fidelity/book-option-label-tests/check.py` from the
checkout with JDK 17 and Android SDK platform 35 under `ANDROID_HOME` or
`ANDROID_SDK_ROOT`. The check compiles the resolver against production SonyUi
with Java 8 compatibility. It then uses the shared vCard host fixture and the
production OriginalLanguage decoder to check the selected IDs and text in en,
ar, az, ru, tr and uk. It also checks missing, blank and failed lookups. The
test needs neither private captures nor a device.

Use `BookOptionLabels.text(ui, english)` for static UI keys. Unknown labels
and unavailable resources retain the supplied English key. Keep contact names
and numbers separate. `BookOptionLabels.info(ui, englishOptionName)` returns
the active pack's full help text, including line breaks, or an empty string
when no help is linked or available. Use the English key for both calls.

## LCD evidence

References below are relative to the retained offline compatibility runs in
`artifacts/native-offline-exhaustive`.

* `pim-followup-01` steps 1010–1014 and the action log show Up, OK from
  More, then Options with Speed dial, My business card, Groups, SIM contacts,
  Special numbers and Advanced. Speed dial has Select and Info. Down twice
  and OK enter Groups with New group and Add. Step 1054 shows Select and
  Info on returning to Groups in Options.
* `pim-deep-01` steps 017–020 show Groups selected and the first seven
  Advanced rows in the order below. Back up to M.S. and Restore from M.S.
  appear grey. Ask to save has Select and Info. Memory status has Select only.
  Step 023 shows Select alone on Advanced in Options. Step 024 and
  `pim-repeat-02` step 036 show Add and Options on New contact.
* `pim-deep-01` steps 021–022 show Memory status with OK, then the selected
  Advanced row again. The panel groups Contacts and Numbers under Phone
  memory and Numbers under SIM card memory. Counts use used(capacity) with
  no space before the parenthesis. The observed capacities were 1000, 2500
  and 2, respectively. They describe the captured configuration.

## Menu and language evidence

The original `tpa/preset/system/menu/menu.ml` links Phonebook internally.
The following offsets in the R8BC004 MAIN-only NOR image identify ordered
lists of little-endian pointers relative to base 0x44000000. A zero pointer
ends each list. Each referenced row stores the text ID at +12. Rows with
header 0x01000200 also carry a help ID at +24. The test records the pairs
and checks that rows without help return empty text.

* 0x1bc2da4 gives the LCD order plus Sync. contacts after Speed dial. The
  captured LCD omits this row. SIM contacts, Special numbers and Advanced
  have no help. The alternative list at 0x1bc2dfc includes Contacts.
* 0x1bbf5c4 lists Send my card, Edit my card and Delete my card. Nearby
  business card pages distinguish adding a new card from editing a saved
  one. The delete confirmation uses 2402. View is available as a shared
  control and does not occur in this three-row table.
* 0x1bc2e80 lists Fixed dialling, My numbers, Service numbers and Emergency
  nos. Only Service numbers lacks a help reference. The emergency, service
  and own-number empty states reference slots 1887, 2561 and 2557.
* 0x1bc3018 lists Ask to save, Default contacts, Auto save on SIM, Memory
  status, Back up to M.S., Restore from M.S., Copy from SIM, Copy to SIM,
  SIM number types, Send all contacts, Delete all contacts and Sort order.
  Only Memory status lacks help. The alternate list at 0x1bc3084 includes
  Categories. Actual visibility can vary, as the Options LCD demonstrates.
* 0x1bc30e8 lists Copy all, Copy a contact and Copy a number for import.
  0x1bc315c has separate IDs for export. The resolver uses the import IDs.
  0x1bc4c00 pairs By first name and By last name, then Phone contacts and
  SIM contacts. The plain First name and Last name keys are field labels.
* Options here is the title (2613), Info is the short key (2209) and
  Contacts is the memory count label (2514). These differ from the vCard
  resolver's contexts. Mine and Own numbers are caller aliases for My
  business card and My numbers. Short empty-state aliases use the pack's
  full wording. Aliases do not establish additional original LCD rows.

These sources establish menu structure and wording. They do not determine
which rows are enabled for every SIM, or verify actions on Android.
