# Android app search

Build one `AppSearch(label, packageName)` per catalog entry. On each filter
change, compute `rank(query)` once per entry, drop negative results and
stable-sort ascending. An empty query gives every entry rank zero.

The order is whole label, label prefix, later word prefix, initials prefix
(two or more characters), substring, then package substring. At each label
tier literal digits precede equivalent keypad matches. Only queries containing
letters can reach the package. Separators, lower-to-upper case changes and
letter/digit transitions start words. Compact matches can span separators.

The merged keypad uses the production writing tables. English `x` on 9 wins
over the Arabic symbol on 0. Arabic `أ` and `إ` retain key 7 even though text
search folds both to `ا`. Punctuation and Arabic elongation add no keys.
An unmapped letter blocks digit matches across it. Text uses Unicode simple
case mapping and strips combining accents without transliterating scripts or
expanding letters such as `ß` to multiple characters.

Run from the repository root in PowerShell with a JDK supporting `--release 8`.

```powershell
$src = 'android-launcher/native-shell/src/main/java/dev/k770/nativeui'
$tests = 'android-launcher/fidelity/app-search-tests'
$out = New-Item -ItemType Directory -Path (Join-Path $tests ([Guid]::NewGuid().ToString('N')))
try {
    javac --release 8 -encoding UTF-8 -Xlint:all -Werror -d $out.FullName "$src/KeypadLetters.java" "$src/AppSearch.java" "$tests/AppSearchTest.java"
    if ($LASTEXITCODE) { throw 'Compilation failed' }
    java -cp $out.FullName dev.k770.nativeui.AppSearchTest
    if ($LASTEXITCODE) { throw 'Search checks failed' }
} finally {
    if ($out.Parent.FullName -eq (Resolve-Path -LiteralPath $tests).Path -and $out.Name -match '^[a-f0-9]{32}$') {
        Remove-Item -LiteralPath $out.FullName -Recurse -Force
    }
}
```

## Android integration

Use an isolated, unlocked AVD with the launcher and its matching Android
test APK installed. The test APK adds two launcher entries named Zinnia K770
and Zinnia Notes. Neither is included in the distributable APK. Close other
activities before running the test. The runner temporarily replaces the
drawer preferences on the AVD and restores them on normal completion.

```powershell
adb -s $serial shell am instrument -w dev.k770.launcher.test/dev.k770.nativeui.AppCatalogDeviceTest
```

The runner checks name and digit matching, two components in one package,
favourites, folder creation and confirmation, a real activity launch and
Back through Android, and the Applications handoff. It recreates the
launcher with a partially typed folder name and checks both the draft
and the selected activity. Only the exact test component may be launched.
The nine captured LCDs use synthetic labels. The release walkthrough
omits the status bar and uses reading pauses. The Java ME icon check
waits for the asynchronous first read before capturing Applications.
