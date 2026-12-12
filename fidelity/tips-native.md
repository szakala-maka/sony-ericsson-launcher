# Tips and tricks

`TipsTricks_Id` in Setup wizard opens `SonyTipsApp` (app ID `tips`). This is a read-only tutorial. Reading a page invokes none of the functions it describes.

## Evidence and controls

The original run in `artifacts/native-offline-settings-followup/first` records frames 078–086 and nine left-softkey presses in `commands.txt`. Continue advances even when a page has more text below the viewport. The last left softkey reads Exit and returns to Setup wizard with Tips and tricks selected in 087.

The right Exit label appears on pages 1–8. Its action, Select as the left softkey, Back/End to close, and Up/Down scrolling by one line are implementation choices without key traces in this run. Reopening starts at Contacts direct. Activity recreation restores the page and clamped scroll position.

## Original resources and measurements

The reader uses decoded English LNG slots and fixed word breaks for the captured English font layout. Softkey text resolves through the original English index.

| Frame | Heading slot | Paragraph slots in reading order |
|---|---:|---|
| 078 | 7328 | 7327 |
| 079 | 7346 | 7330, 7331, 7349 |
| 080 | 7336 | 7333, 7348 |
| 081 | 7334 | 7335 |
| 082 | 7345 | 7343, 7344 |
| 083 | 7351 | 7352 |
| 084 | 7347 | 7329, 7332, 7350 |
| 085 | 7342 | 7337, 7321, 7322, 7323 |
| 086 | 7326 | 7325, 7341, 7324, 7353 |

Bank images 62185–62193 replace the status display at (0, 2). The 240×320 reference has heading ink starting at y=37 and body ink starting at y=68 with 24-pixel spacing. The renderer uses 22-pixel Sony regular, baselines 52 and 83, clipping at y=290. Shortcuts and Camera have beveled thumbs at x=232, y=65 of heights 208 and 160. Camera text starts at x=26. Icons 62228, 62229 and 62227 appear at x=1 and y=88, 184 and 280.

Frame 085 clips the last word of slot 7323. Frame 086 clips the brightness instructions. The rest of slot 7324 and the inferred zoom paragraph (7353 with neighboring volume icon 62230) fit the measured scroll extent. Their exact wrapping, the presence of that final paragraph and scrolled positions remain unverified. Android font rasterization and theme rendering may differ.

## Host verification

With existing shell debug classes, API 35 and the retained originals, run from the project root

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File android-launcher/fidelity/tips-native-tests/Test-Tips.ps1
```

The Java 8 check decodes the LNG and icons, compares opaque icon samples with the original frames, and exercises the reader state. It does not render Android Canvas or verify the enclosing menu on a device.
