# MMS settings lists

From the checkout root with JDK 17 and Android SDK 35, run
`python android-launcher/fidelity/mms-settings-view-tests/check.py`.
Add `--original` for the six private LCD comparisons.

The host loads the compiled production `MmsSettingsView` and `SonyUi`.
Test doubles record Canvas calls and chrome arguments. The bank and theme
decoders read the packaged Sony resources. Java2D checks that the English
rows fit the 200 px text area in the 25 px Sony regular font. The host
does not measure Android glyph rasterization or animated transitions.

## Original 240 × 320 LCDs

The reference directory is `artifacts/native-offline-exhaustive/pim-followup-01`.
All six frames focus the first row. The original 25 × 25 bank images start at
x=4 and y=68 + 31 × row. After the launcher's red/blue swap and RGB565
quantization, all 3,400 opaque pixels across 18 placements match. Each
divider runs from x=57 through 174 inclusive.

| Steps | Picker | Bank IDs in row order | Divider y | Softkeys |
| --- | --- | --- | --- | --- |
| 234, 235 | Auto download | 58914, then four 60983 | 235 | Select |
| 238, 239 | Accept messages | 58916, 58916 | 142 | Unmark / Save |
| 240, 241 | Accept messages | 58912, 58916 | 142 | Mark / Save |

The settled shared renderer places a 200 × 33 highlight at (15, 64) and
text at x=31 with baselines starting at 88 and spaced 31 px apart.
A synthetic nine-item Validity period test verifies seven visible rows,
both ends of the scrollbar, and a checked index independent of focus.
The six captures do not establish the Validity period choices or scroll behavior.
