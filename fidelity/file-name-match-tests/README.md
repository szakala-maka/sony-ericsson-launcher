# Find files name matching

Call `FileNameMatch.rank(name, query)` with a single file or folder display
name. Skip `-1` and sort the rest in ascending order. The caller handles
traversal, cancellation, and ties. Matching leaves names unchanged and
retains no state across calls.

| Placement | Literal | Keypad |
| --- | ---: | ---: |
| Entire name, including any extension | 0 | 1 |
| Prefix | 2 | 3 |
| Later start after a non-letter, non-digit character | 4 | 5 |
| Other substring | 6 | 7 |
| All terms present in any order | 8 | 9 |

The best placement wins. At equal placement, literal numbers win over
keypad spellings, so `2233.jpg` precedes `Café.jpg` for `2233`.

- Whitespace separates terms. Runs of whitespace collapse to one space.
  Terms can overlap or share an occurrence. Punctuation is literal.
- A term beginning with a dot must match the end of the name. For example,
  `blue .mp3` finds `Blue Moon.MP3` and skips `Blue.mp3.bak`. Compound suffixes
  such as `.tar.gz` work. A lone dot is invalid.
- Decimal digits fold to ASCII. Each digits-only term can also spell Latin,
  Russian or Ukrainian letters using K770 keys. Literal digits keep their
  value, so `57704` matches `K770i`. A digit sequence cannot jump across
  punctuation, spaces or unmapped letters. Multi-term phrase ranking applies
  to literal text and all-numeric keypad queries. Mixed text and keypad
  matches use the all-terms rank.
- Folding uses Unicode canonical decomposition and locale-independent
  single-code-point case conversion. Combining marks, format controls and
  unpaired surrogates are ignored. This conflates letters such as ё and е.
  There is no transliteration or multi-letter expansion.
- Null inputs, empty folded queries and names longer than 1,024 UTF-16 units
  return `-1`. Only the first 48 UTF-16 units of a query are used, omitting
  a pair crossing that boundary. Overlong names are rejected whole to avoid
  creating a false extension at the cutoff.

## Host checks

Run in PowerShell with JDK 17 from the repository or Android launcher root.
The production matcher uses only Java 8 APIs. The tests use the project's
`KeypadLetters` table to check the standalone mapping. The scan checks each
of 20,000 names for three queries with a 32 MiB heap. Timing includes
assertions and is informational. Filesystem traversal and device performance
are outside this test.

```powershell
$ErrorActionPreference = 'Stop'
$base = if (Test-Path 'android-launcher/native-shell') { 'android-launcher' } else { '.' }
$tests = Join-Path $base 'fidelity/file-name-match-tests'
$ui = Join-Path $base 'native-shell/src/main/java/dev/k770/nativeui'
$out = New-Item -ItemType Directory -Path (Join-Path $tests ([Guid]::NewGuid().ToString()))
try {
    javac --release 8 -encoding UTF-8 -Xlint:all -Werror -d $out.FullName "$ui/files/FileNameMatch.java" "$ui/KeypadLetters.java" "$tests/FileNameMatchTest.java"
    if ($LASTEXITCODE -ne 0) { throw 'Compile failed' }
    java -Xmx32m -cp $out.FullName dev.k770.nativeui.files.FileNameMatchTest
    if ($LASTEXITCODE -ne 0) { throw 'Test failed' }
} finally {
    if ($out.Parent.FullName -eq (Resolve-Path $tests).Path) { Remove-Item -LiteralPath $out.FullName -Recurse -Force }
}
```
