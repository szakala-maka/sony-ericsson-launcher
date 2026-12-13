# Contact field checks

Run `.venv\Scripts\python.exe -B android-launcher/fidelity/contact-field-tests/check.py` from the repository root with JDK 17 and Android API 35 under ANDROID_HOME or ANDROID_SDK_ROOT. Temporary classes stay in this directory. The check compiles the two production classes with the real Android and Sony interfaces, then records their renderer calls on the host. The host uses the real editor, LNG decoder, icon bank, symbol table and PNG decoder. Private LCD comparisons are skipped when the capture folder is absent.

## Controller contract

- `ContactLabels(SonyUi).t(key)` looks up the current phone language on every call. Field keys include the colon. The five number types have separate unpunctuated slots. Missing, blank or unreadable strings fall back to the key. English has no exact Number type entry. The fallback uses that English key or the localized Type prompt at slot 4412.
- `ContactFieldView(SonyUi).editor(c, field, editor, right)` accepts the English field key. It translates the label, Edit title, OK and recognized right keys, and retains the caller's editor. Use numeric mode for numbers and sentence case for text as appropriate. The controller draws the writing session, including its prediction indicator.
- `types(c, selected)` draws Mobile, Home, Work, Fax and Other in zero-based order. `types(c, selected, number)` uses the entered number as the heading. Both draw Select and a blank right key on the existing backdrop.
- `birthday(c, formatted)` draws the date panel. A numeric DD-MM-YYYY value leaves the digit indicator and format hint to the controller. A DD-MMM-YYYY value includes the localized hint from slot 2184.

## Evidence

Retained LCDs are under `artifacts/native-offline-exhaustive/pim-followup-01`. The checks apply the shell's icon channel swap and capture RGB565 expansion, then compare every fully opaque icon pixel. On the local capture set 63,805 pixels matched.

| Steps | Observation |
| --- | --- |
| 775–776 | Name 60214 at (10,80), case 60323 then 60318 at (128,76). The writing session owns 60322 at (159,76). |
| 792–795 | New number 60185 and numeric 60314. Empty input shows Look up. The requested left key remains OK. |
| 796–797 | Heading 000. HPB type icons 60268, 60259, 60305, 60258, 60272 start at (4,68) with 31-pixel pitch. The divider sits at y=235. |
| 804–805 | Heading 001. The original omits the already assigned Mobile row. This contract always offers five types. |
| 810, 820 | Title 60215 and Company 60213 at (10,80). |
| 826–885 | Street, City, State, Zip code and Country have 60196 for both address groups. Numeric Zip code shows Abc on the right. |
| 974 | Birthday uses 60203 and centered date and format lines. |

The five picker icons resolve by their full HPB names. The Home, Work, Mobile, Other, Email and Web editor choices use matching suffixes and shared inferred prefix hashes in the original symbol table. Those checks support the bindings without establishing full symbol names or proving those editors on an LCD. Fax uses the generic number input and Info uses the address writing pad by analogy. Android text rasterization, animation and device input were outside the host checks.
