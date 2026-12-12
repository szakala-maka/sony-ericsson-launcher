# Local predictive lookup

The host test builds each index from the launcher's original language pack.
It checks the greeting and independently checks the translation of resource
3741, which is absent from the starter vocabulary.

| Mode | Greeting keys | First choice | Original 3741 keys | Original word |
|---|---|---|---|---|
| 0 English | 43556 | hello | 73884647 | settings |
| 1 Turkish | 6374222 | merhaba | 2927527 | ayarlar |
| 2 Russian | 564236 | привет | 526253668 | параметры |
| 3 Arabic | 86233 | مرحبا | 397463633 | الإعدادات |
| 4 Ukrainian | 564246 | привіт | 666255244 | установки |

English 4663 offers good, home, gone and hood. Supplying GONE moves gone
to the front for that call. Supplying HOMES leaves all exact matches ahead
of homes. Typing 4355 offers hello as a completion.

## What informs the result

The index uses the shared keypad for signatures and individual letters.
English 3 → e follows the observed predictive Name field in
[the original input study](../../../research/offline-codememo-cold-next/report.md)
(creator020/021). That observation applies to one field and input state.
The other initial preferences and conversation words are hand-written.
The remaining vocabulary comes from letter runs in the decoded UI resources.
Occurrence count, then shorter length and finally Java string order break
ties there. UI frequency can favor menu terminology over common speech.
All exact matches come first. Within each group, supplied words in caller
order precede starter words and language resources.

The launcher asset directory currently contains six LNG files and no T9
files. The extracted original filesystem has English, Turkish, Russian and
Arabic Tegic files, with no Ukrainian counterpart. The optional local study
checks the four SHA-256 digests and reads a little-endian offset at byte 69.
At 118, ten lengths describe UTF-16LE character groups starting at 128.
Each group contains its numbered key in 1 through 9, then 0 order.
The group order alone cannot establish predictive order. For example, the
English 3 group starts with d. Arabic puts أ and إ on 3, ى on 7 and ة on 8
in these files, while the shared MAIN keypad uses 7, 3 and 7 respectively.
The fallback consistently uses MAIN. The packed vocabulary and its scoring
have no verified decoder here. The runtime never opens those binaries.

The build reads at most 12,000 resources, counts up to 1,000,000 UTF-16
units of resource text and stops at 16,384 distinct resource words.
The starter list works alone with a null language. Searches consider the
first 512 supplied words and return at most 64 choices. Words use up to 32
UTF-16 units and keys 2 through 9. Punctuation, combining marks, digits and
unsupported characters are excluded. There is no phrase model, automatic
learning, storage, network access or access to personal content.

## Host replay

From the project root in PowerShell with a JDK supporting Java 8 targets,
run the following commands. The last line requires the local extracted-v3
firmware resources. The Java test uses only the launcher sources and assets.

```powershell
$src = "android-launcher/native-shell/src/main/java/dev/k770/nativeui"
$out = "artifacts/android-launcher/word-study"
New-Item -ItemType Directory -Force -Path $out | Out-Null
javac --release 8 -encoding UTF-8 -d $out "$src/OriginalLanguage.java" "$src/KeypadLetters.java" "$src/writing/WordIndex.java" "android-launcher/fidelity/word-index-tests/WordIndexTest.java"
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8
java -D"file.encoding=UTF-8" -cp $out dev.k770.nativeui.writing.WordIndexTest "android-launcher/native-shell/src/main/assets/sony/fs/tpa/preset/system/language"
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
.venv/Scripts/python.exe -X utf8 -B android-launcher/fidelity/word-index-tests/study_t9.py
```

JDK 17 host replay passed 7,747 checks including adjacent words with the five packs. The local
firmware study verified all four files. Device and editor integration are
outside this test.
