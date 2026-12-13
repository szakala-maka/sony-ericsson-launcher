# K770 radio labels and panel

Run `python android-launcher/fidelity/radio-label-tests/check.py` from the
project root with JDK 17 and Android SDK 35 (`ANDROID_HOME` or
`ANDROID_SDK_ROOT`). This offline check compiles the resolver with
`javac --release 8` against the real UI. The host test uses the production
LNG decoder and switches the same UI between en, tr, ru, ar, uk and az.

## Text

The FM block supplies Radio 2037, Channels 2029, [Empty] 2035, Rename 2067,
Replace channel? 2068, Delete channel? 2034, Select channel 2073,
Select position 2074, Search 2072, Currently unavailable 2031 and MHz 2045.
`Antenna` returns the complete reception tip from 2083, including original
spaces and line breaks. Slot 2043 is a different handsfree prompt.

Shared labels come from Name 3104, Save 2264, Delete 2193, Edit 2196,
Add 2158, Select 2270, OK 2243, Yes 2291, No 2238, Cancel 2166, Info 2209,
Back 2976, Open 2245, More 2232, Change 2234, Remove 243, Applications 1077,
No matches 2558 and Please wait 2250. Azerbaijani 243 is a single space,
so Remove stays in English.

The English pack has no exact Frequency, Save channel, Choose or Android apps.
These pass through unchanged. The source does offer Set frequency (2081),
Save, Select and Applications as separate wording. Only Antenna is an alias.

## LCD and artwork

Paths below the packaged Sony assets are relative to
`native-shell/src/main/assets/sony`. The internal entries in
`fs/tpa/preset/system/menu/menu.ml` resolve through `linked/menu-links.json`.
Both `linked/icons` and `bank` contain the same 25 × 25 ICN bytes for each.

| Menu | Role | Symbol | ID |
| --- | --- | --- | --- |
| Entertainment → FMRadio | Left | ENTERTAINMENT_MENU_RADIO_ICN | 60117 |
| Entertainment → FMRadio | Shortcut | RN_SHORTCUT_LIST_RADIO_ICN | 61033 |
| Organizer → Applications | Left | ORGANIZER_MENU_APPLICATIONS_ICN | 60885 |

Visual inspection of the original `bank/*.icn` images gives the following
groups. The checks verify dimensions, decompressed pixel counts and the
background tick positions. The descriptions identify visible content.

| IDs | Content |
| --- | --- |
| 60123–24 | AF, grey and dark |
| 60125–26, 60133–34 | Down and up triangles, amber and grey |
| 60127–29, 60130–32 | Left and right arrows, amber double, grey single, amber single |
| 60135 | 240 × 262 panel with 87.5 and 108 printed beneath the scale |
| 60136, 60137 | Radio illustrations, 73 × 53 and 91 × 67 |
| 60138 | Opposing 15 × 26 tuning pointers |
| 60139–48, 60149 | Digits 0–9 at 23 × 40 and decimal point at 11 × 40 |
| 60151–60 | Digits 0–9 at 13 × 30 |
| 60150, 60165 | STEREO, grey and dark |
| 60161–62 | RDS, dark and grey |
| 60163, 60164 | Radio and speaker icons |
| 60166–67 | TA, grey and dark |

In panel coordinates the major display areas split at y=112. The right
inset starts at x=178 around y=62. At y=212 the scale has ticks at x=36
and x=40 through 200 in steps of eight. Thus 87.5 MHz maps to x=36, 88 MHz
to x=40 and 108 MHz to x=200. A pointer centred at y≈213 and
x = 36 + round((MHz − 87.5) × 8) follows that artwork. This placement
is inferred. Slot 2080 independently gives the manual range 87.5–108.0 MHz.

## Presets and keypad

Slot 2028 describes selecting, renaming, replacing and deleting saved
channels. Slots 2071 and 2074 describe saving the current frequency and
selecting a position. Slot 2052 covers an unoccupied position. The local
original LCD at `artifacts/native-offline-entertainment/remaining-first/007-entertainment.png`
shows dimmed Radio with Info on the left in flight mode.

The local K770i guide excerpts in `research/offline-sms-counter-source`
cover pages 4, 19, 20 and 31–34. The contents on page 4 point to Radio
on printed page 46. That page is absent from the excerpts. Neither the
available guide pages, the FM strings nor the panel artwork establishes
the preset count, digit shortcuts or exact key assignments inside Radio.
The ten small digit images are reusable glyphs. They do not determine the
number of preset positions.
