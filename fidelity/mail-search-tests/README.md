# Mail search host checks

Run from the launcher or emulator repository root in PowerShell with JDK 17. The production class
and test compile against the Java 8 API without Android dependencies.

```powershell
$base = if (Test-Path 'android-launcher/native-shell') { 'android-launcher' } else { '.' }
$tests = Join-Path $base 'fidelity/mail-search-tests'
$source = Join-Path $base 'native-shell/src/main/java/dev/k770/nativeui/messages/MailSearch.java'
$out = New-Item -ItemType Directory -Path (Join-Path $tests ([Guid]::NewGuid().ToString()))
try {
    javac --release 8 -encoding UTF-8 -Xlint:all -d $out.FullName $source "$tests/MailSearchTest.java"
    if ($LASTEXITCODE -ne 0) { throw "compile failed" }
    java -cp $out.FullName dev.k770.nativeui.messages.MailSearchTest
    if ($LASTEXITCODE -ne 0) { throw "test failed" }
} finally {
    if ($out.Parent.FullName -eq (Resolve-Path $tests).Path) { Remove-Item -LiteralPath $out.FullName -Recurse -Force }
}
```

## Contract and limits

- The caller runs the search on a worker and limits the mailbox to 1,000 rows.
  Each call examines the first 64 query, 256 address and 16,000 body UTF-16
  units. A surrogate pair crossing a cap is omitted. An interrupted worker
  returns null and retains its interrupt flag.
- Empty or marks-only queries and misses return null. Null fields count as
  empty. The first body hit determines the excerpt. An address-only hit
  returns the opening of the body, possibly the empty string.
- Text search uses literal substrings, simple locale-independent case mapping,
  decimal digit folding and removal of combining marks. Whitespace collapses
  to one space. Punctuation has no regex meaning. There is no transliteration
  or multi-letter expansion such as ß to ss. Removing marks can conflate
  distinct letters, including Cyrillic е and ё.
- Phone queries may contain spaces, parentheses, plus, dots, slashes or
  dashes. These separators are ignored between digits, so nearby numeric
  groups can match together. Bare digits also search contiguous letters
  using Latin and Russian/Ukrainian K770 keypad groups. Even a single digit
  works and can match many words. Words and numbers stay separate.
- Previews preserve spelling and remove bidi controls. The 40-code-point
  budget includes ellipses and can clip a long match. Clipping protects
  surrogate pairs, combining marks, emoji modifiers, joiners and paired
  regional indicators. Complex scripts and input already truncated at the
  field cap can still have incomplete grapheme clusters. Font widths and
  device rendering are outside these host checks.
