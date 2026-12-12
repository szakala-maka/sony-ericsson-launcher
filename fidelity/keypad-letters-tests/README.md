# K770 writing-language keypad

## Evidence

The retained original UI frames under
`artifacts/native-offline-exhaustive/` show the menu order.
`settings-finish-ui-reference-05/sms-hash-held.png` shows English selected and
the next five rows. `text-input-final-01/step-009.png` shows the final 123...
row. In that Note session, steps 010–012 show Standard abc, A and the five
separator choices (space, LF, paragraph separator, #, *). This distinguishes
the Standard abc layout from the second layout bearing the same label (record
63, descriptor 13). The latter has six different separator choices. English
has three separator choices, consistent with the earlier fourth-tap wrap study
in [editor-firmware-study](../editor-firmware-study/README.md).

The R8BC004 MAIN language records start at 0x45cd8410 with a 16-byte stride.
Bytes 1 and 2 give candidate layout indices. The two little-endian words at
offsets 4 and 8 resolve to the names below in the decoded English LNG slots.
The 32-byte descriptors at 0x45cd57a0 contain the index, UTF-16LE character
pointer and per-key byte-count table pointer in the first three words.
Each count is the number of UTF-16 units in that group. Groups 0–9 belong
to this class. Group 10 is the separator key, handled by the editor.

| Mode | Record | Name slots (hex) | Descriptor | Other index | Characters | Counts |
| --- | --- | --- | --- | --- | --- | --- |
| English | 9 | b1c / b1b | 21 | 21 | 45cd7620 | 45cd7688 |
| Turkish | 36 | b68 / b67 | 38 | 0 | 45cd8294 | 45cd831c |
| Russian | 27 | b50 / b4f | 34 | 34 | 45cd6b1c | 45cd6b94 |
| Arabic | 1 | b06 / b05 | 14 | 14 | 45cd73cc | 45cd7474 |
| Ukrainian | 37 | b6a / b69 | 39 | 39 | 45cd6c38 | 45cd6cb8 |
| Standard abc | 54 | b02 / b01 | 0 | 0 | 45cd602e | 45cd6340 |
| 123 | 55 | sentinel | 6 | 6 | 45cd6f88 | 45cd6f9c |

The host replay verifies all 70 stored cycles against these descriptors.
English 2–9 agree with the prior SonyEditor groups. Key 0 is `+0` and key 1
uses the MAIN punctuation order. Space belongs to the separator key.
The Ukrainian layout retains Ё, Ъ, Ы and Э. Arabic includes both digit sets.

## Inferences and limits

The tables establish group contents. The runtime selector has not been traced
for every mode. Turkish uses the first index, which includes both I and İ.
Record 55 has no language label. Descriptor 6 is the pure ASCII digit set
chosen for 123. Another numeric layout (descriptor 7) adds symbols to 0 and 1.

Lowercase cycles use simple single-unit Unicode case conversion with Turkish
I → ı and İ → i. Standard abc keeps its GSM Greek symbols fixed and retains
the original mixed-case accents and ß in the stored cycle. Arabic is unchanged.
These case rules are inferred. Signature lookup accepts any character on
a digit in either cycle, including punctuation and digits. It returns an
empty string on a miss. It performs no normalization or predictive ranking.

## Host verification

Run from the repository root in PowerShell with a JDK 17 compiler.

```powershell
$out = 'artifacts/android-launcher/letter-study'
$tests = 'android-launcher/fidelity/keypad-letters-tests'
New-Item -ItemType Directory -Force -Path $out | Out-Null
javac -encoding UTF-8 --release 8 -d $out android-launcher/native-shell/src/main/java/dev/k770/nativeui/KeypadLetters.java "$tests/KeypadLettersTest.java"
java "-Duser.language=tr" "-Duser.country=TR" -cp $out dev.k770.nativeui.KeypadLettersTest
```

The optional MAIN replay uses the compiled classes above, the original MBN
and the existing decoded `artifacts/android-launcher/resource-linker/linked-v2/language-en.json`.

```powershell
.\.venv\Scripts\python.exe -B "$tests/verify_main.py"
```
