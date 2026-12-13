# K770 File manager Find and Information

Run `python -B android-launcher/fidelity/find-label-tests/check.py` from the
repository root with JDK 17 and Android SDK platform 35 under `ANDROID_HOME`
or `ANDROID_SDK_ROOT`. The first pass compiles FindLabels against the real
SonyUi with Java 8 compatibility. The host pass uses a SonyUi stand-in and
the production OriginalLanguage decoder. It checks 47 exact keys across
en, ar, az, ru, tr and uk on one UI, including language changes, line breaks,
missing resources, blank entries and read failures. No Gradle, device or
private LCD archive is needed.

## Language evidence

The test reads the bundled packs under
`native-shell/src/main/assets/sony/fs/tpa/preset/system/language/`. Of the
32 requested keys, 29 have exact English resources. A scan of all 8,898
English resources found no exact `Find files`, `Files` or `Folder`. These pass
through unchanged. The standalone title `Find` can be localized. Lowercase
`files` (1162), `Files:` (1111) and `Folder:` (5176) have different uses.
Pass only fixed labels to FindLabels.text. Append names, paths, counts and
query strings separately.

| English keys | Chosen slots in order |
| --- | --- |
| Find, File manager, Search, Results, No matches | 530, 1126, 2072, 6863, 2558 |
| Name, Name:, Folder:, File size, Size:, Date:, Type:, Location: | 3104, 1256, 5176, 1095, 5182, 1053, 4412, 1223 |
| Information, Open, Show, Select, Back, OK, Cancel | 1190, 1286, 6192, 2270, 2976, 2243, 2166 |
| Please wait, More, Go to, Edit, Details, Start, Searching, All files, Stop | 2250, 2232, 2202, 1143, 1139, 2278, 257, 1069, 2279 |

The English file browser Search slot 1390 contains one space in Azerbaijani.
Slot 2072 yields Axtar and matches 1390 in the other five packs. The only
exact Folder: and Show slots also contain a space in Azerbaijani, so both
fall back to English there. Results 6863 gives full Russian and Ukrainian
words where 6887 abbreviates them. Searching 257 avoids the network-specific
Turkish wording in 6271. Find 530 is beside calendar search help and agrees
with the launcher track finder. No matches 2558 preserves the Ukrainian line
breaks. These are translation choices. Slot presence alone cannot establish
a File manager command or keypad shortcut.

## LCD and key evidence

The following 240 × 320 original UI captures are from offline compatibility
runs. For each `step-NNN.png`, use the preceding and current
`captures[].after_actions` in the same run's `report.json` as the start and
end of the `actions[]` slice. A frame may follow multiple keys.

| Run and steps | Observation |
| --- | --- |
| `artifacts/native-offline-exhaustive/files-deep-a` 023–028 | Pictures shows View / More. Right softkey opens the menu at Send. Up wraps to Information at the bottom, below Memory status. Centre opens the sheet. Down scrolls to Unlimited under Distribution. The left softkey OK returns to the same picture. |
| Same run 230–234 | The In phone Music list has Play / More on MusicDJ demo. Right softkey, Up and Centre open Information. Left softkey OK returns with the same MIDI file selected. |
| Same run 241, 265, 280 | A game shows Name, Size, Version, Vendor and Domain. A video shows Length, Video size and Audio codec. The FaceWarp application also offers Signer on the right. |
| `research/offline-files-repeat/runs/files-repeat-01` 096–101 and 126–130 | Right softkey, Up and Centre open folder Information. E shows Size: 0 B and Files: 0. Folder 9 shows Size: 10 KB and Files: 1. Physical Back dismisses each sheet. |

The picture sheet uses Name: 1256, Created: 1125, File size: 1416,
Picture size: 1301, File type: 1158, Location: 1223 and Distribution: 1140.
The MIDI sheet uses Length: 1199 with Unknown 1463. The file sheets show
the extension and storage location. Date: is appropriate when Android has
only a modification timestamp. Folder paths and MIME strings on a search
result sheet are launcher choices.

The inspected menus and LCD sequences do not establish recursive Find,
a search editor, a results screen, number-key matching, or Go to / Information
as result softkeys. The existing current-folder filter and its Back behavior
are documented separately in `fidelity/files-native.md`. Treat search
navigation and matching rules as Android behavior.

## Artwork

The listed 25 × 25 records in `native-shell/src/main/assets/sony/bank/`
matched the SHA-256 entries in
`artifacts/android-launcher/resource-linker/linked-v2/icon-bank.json`.
Comparing the corresponding decoded PNGs with the original LCDs using the
opaque BGR-to-RGB565 conversion in `file-list-view-tests/FileListViewTest.java`
gave the following exact matches. Coordinates are zero-based top left.

| Run and step under `artifacts/native-offline-exhaustive/` | Record, position and matching opaque pixels |
| --- | --- |
| files-deep-a 230 | Phone header 60014 (77,35) 236/236, music folder 59954 (4,99) 410/410, MIDI 59932 (4,161) 287/287 |
| files-final-b 125 | All files header 60012 (77,35) 363/363, MIDI 59932 (4,161) 287/287, phone badge 59952 (31,161) 318/318 |
| files-final-b 119 | Folder 59911 (4,68) 373/373 |

These samples support reusing the compact list's type icons. Record 60015
shows a magnifier with a plus sign. No inspected frame identifies it as a
Find icon. The Information sheets above use a centered heading, bordered
text panel and left OK softkey without a search icon.
