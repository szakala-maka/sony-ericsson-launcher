# File manager Memory status

Use `powershell.exe -NoProfile -ExecutionPolicy Bypass -File android-launcher/fidelity/memory-status-tests/Test-MemoryStatus.ps1` from the project root on Windows with JDK 17. This compiles the Java 8 scanner and its host test alone. All test files and a junction to a synthetic sibling live inside a new temporary directory here. The test removes the junction before cleanup.

## Retained evidence

See `docs/k770-offline-files-recovery.md`, `research/offline-files-recovery/outcomes.json` and the original `artifacts/native-offline-exhaustive/files-deep-a/step-*.png` frames.

* 210–215 establish the empty card tab, phone tab, More command and Memory popup. Focus starts on the unavailable Memory Stick. Down focuses Phone. The popup icons match bank records 59917 and 59952 at (18,85) and (18,142).
* 217 shows transient values. 218–222 establish the populated free-space header, three visible categories at 64-pixel intervals and folder sizes with file counts. The phone header matches 60014 at (49,35). The 60×45 bank records in MemoryStatus.ICONS match opaque pixels at x=4 and y=71,135,199 in the observed rows. Downloads and My friends reuse the plain folder seen on Messages. Duplicate matching bank records can exist.
* 224–225 show return to Phone in the popup and then the original tab.

## Integration and limits

Pass all of `session.places` and the active storage tab to `open`. Draw the locations backdrop before `draw`. Route logical Sony keys to `key` until it returns false. Call `close` on teardown. The popup starts on the card even when launched from the phone tab. Android primary storage maps to Phone and mounted nonprimary volumes share Memory Stick. Capacity uses StatFs total and available bytes. A missing card stays unavailable. No provider URI, private app database or Android package inventory is queried.

Only selecting a mounted row starts counting. The scanner uses metadata, first matching a top-level category directory and otherwise matching file extensions. Each file contributes its logical length once per directory entry. Shared files cannot account for all volume usage. Total capacity below the divider, explicit scanning and partial states, Open for a summary, and More for Information or Refresh are Android adaptations. The captures do not establish original behavior beyond the recorded pages.

The worker rechecks mounted paths, limits each scan to 20,000 entries, 24 directory levels below the root and eight seconds, and checks interruption between filesystem calls. A blocked kernel call can delay cancellation. Generation checks discard stale results. Missing, inaccessible, linked, unsupported or over-budget entries mark the result partial. Secure directory streams use relative no-follow operations when available. Other providers use no-follow attributes and canonical path checks around opening directories, which cannot make concurrent path replacement atomic.

## Integration checks for the parent

On a disposable Android fixture verify opening from each storage tab, absent-card selection, populated Phone categories, return through both Back levels, refresh after a file change, cancellation on teardown, and reentry without a stale result. Check unavailable volumes and blocked paths. Compare the popup, row positions and scrolling with steps 214–224. These checks require the parent integration and have not been run by the host test.
