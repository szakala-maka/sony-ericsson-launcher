# Business card field checklist

Run from the repository root with Python 3, JDK 17, Android SDK platform 35
and the launcher's Sony assets. Set `ANDROID_HOME` or `ANDROID_SDK_ROOT`.

```powershell
python -B android-launcher/fidelity/vcard-field-tests/check.py
```

The check compiles the picker and real ContactCard with Java 8 language
compatibility against API 35, production SonyUi and a label stub. If the
production VCardLabels source is present, it checks that pairing too.
Temporary classes stay inside this directory.

## Evidence from the host run

The 2026-12-13 run passed both API checks and the following assertions.

- Every one of the 2,048 subsets of an eleven-row synthetic contact produced
  the expected card and full localized review. Two identical phone values
  have different types and provider IDs. Both addresses include separate
  component labels. No provider snapshot or phone ID survives selection.
  Changes to the source and to an earlier result leave later results intact.
- Export checks the present name and one preferred nonblank phone, falling
  back to the first nonblank number. Import checks every row. The cases
  include absent, invalid and duplicate preferred IDs, zero checked rows,
  nulls, invalid indices, and partially populated addresses.
- Compound work mobile and home/work fax labels identify the transfer types.
  Unrecognized phone types display as Other and retain their original
  integer on the detached card. The review retains the tail of a long note
  and displays escaped controls, bidi overrides, lone surrogates and literal
  backslashes. Display escaping does not rewrite the transferred strings.
- The recording canvas checks title, softkeys, row bounds, highlight, focus,
  scrollbar endpoints and selected text offsets across a 100-phone list.
  The host uses the original icon decoder for the checked and unchecked
  icons (58916 and 58912) and measures overflow with the bundled Sony font.

## Scope and adaptations

The picker uses the seven-row, 31-pixel pitch from SonyUi.securityRows
and the checkbox IDs from MmsSettingsView. SonyUi.contactPan measures the
focused row without retaining its raw text in MenuMotion. The picker follows
the contact reader's field order, placing the name first. One address row
owns all five component positions. Null or whitespace-only parts become
empty, and arrays of the wrong length are skipped. The codec and store
remain responsible for semantic validation.

Host rendering uses a recording surface and a simulated end-of-pan position.
Label markers verify lookups. These checks do not establish device pixels,
animation timing, actual language pack translations, controller navigation,
provider behavior or vCard encoding. No Gradle or device run is required.
