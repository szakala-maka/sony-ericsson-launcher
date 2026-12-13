# Track search host checks

Run in PowerShell from the emulator or launcher root with JDK 17. The tests
compile the production matcher and MediaItem against the Java 8 API. The host
Uri placeholder supplies only the type of the unused URI field.

```powershell
$ErrorActionPreference = 'Stop'
$base = if (Test-Path 'android-launcher/native-shell') { 'android-launcher' } else { '.' }
$tests = Join-Path $base 'fidelity/track-search-tests'
$media = Join-Path $base 'native-shell/src/main/java/dev/k770/nativeui/media'
$out = New-Item -ItemType Directory -Path (Join-Path $tests ([Guid]::NewGuid().ToString()))
try {
    javac --release 8 -encoding UTF-8 -Xlint:all -Werror -d $out.FullName "$tests/host/Uri.java" "$media/MediaItem.java" "$media/TrackSearch.java" "$tests/TrackSearchTest.java"
    if ($LASTEXITCODE -ne 0) { throw 'Compile failed' }
    java -Xmx32m -cp $out.FullName dev.k770.nativeui.media.TrackSearchTest
    if ($LASTEXITCODE -ne 0) { throw 'Test failed' }
} finally {
    if ($out.Parent.FullName -eq (Resolve-Path $tests).Path) { Remove-Item -LiteralPath $out.FullName -Recurse -Force }
}
```

The large-library check scans 20,001 rows on a 32 MiB heap. It checks every
returned identity in order, a best hit at the end, a cross-field numeric
search and a miss. Elapsed time includes assertions and is informational.
Device performance and worker scheduling are outside this suite.

## Search contract

Call `TrackSearch.find(List<MediaItem> tracks, String query)` on a worker with
a stable snapshot. Results retain original row references and duplicates.
The method checks for interruption on entry, during the scan and before
returning results. Cancellation discards partial results and leaves the flag
set. Null lists, empty queries, queries without letters or decimal digits,
and misses return an empty list. Null rows are skipped.

Only the first 48 UTF-16 units of the query are considered. A surrogate pair
crossing the boundary is omitted. Each MediaItem display tag already has a
512-unit limit. Case folding is locale independent. Combining marks and format
controls are ignored, decimal digits fold to ASCII, and other non-alphanumeric
characters separate words. Removing marks can conflate distinct letters such
as е and ё. There is no transliteration or multi-letter expansion.

Each term must occur as a substring in the title, artist or album. Terms can
be in any order and can share an occurrence. A numeric term also matches a
K770 keypad spelling using Latin and Russian/Ukrainian groups. Digits inside
a word keep their value. A single term cannot span words or fields, and
unmapped letters interrupt a keypad match.

The following groups appear in order. Within each of the first four groups,
literal matches precede equivalent keypad matches. Ties keep source order.

1. Entire title
2. Title prefix
3. Phrase at a later word start
4. Phrase elsewhere in the title
5. All terms in the title, without a phrase match
6. Some terms in the title and the rest in artist or album
7. Artist or album only, including matches across both

The scan uses fixed ranking buckets, one reusable field buffer and optional
keypad text, and a small per-call Unicode cache. Only result references grow
with the number of matches. There is no library index, sort or row cutoff.
