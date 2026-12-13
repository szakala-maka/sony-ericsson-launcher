# Applications and Games

Run from the workspace root with JDK 17, ANDROID_HOME pointing to an SDK with API 35, the four existing prepared suite archives, the decoded linked-v2 icon bank and the local reference frames.

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File android-launcher/fidelity/jme-menu-tests/Test-JmeMenu.ps1
```

The runner compiles the menu and its dependencies from source with `javac --release 8` against API 35, then runs the compiled menu with host doubles for Android dispatch, preferences, state and UI. These doubles belong outside the APK. No suite classes or firmware execute. The host checks cover routes, wrapping, repeat suppression, state restoration, Android return, More, Back, manifest reads, icon dimensions and reference pixels. They also check shortcut persistence, exact activity selection, unavailable apps, refreshed labels, scrolling and icon coordinates. Actual Android rendering, the Activity lifecycle and drawer navigation require device tests.

## Integration

- Applications opens on FaceWarp. Down selects Photo Mate. Down again selects Android apps. Games begins with FotoQuestFishing and Solitaire 4 Pack. Up from the first row wraps to the last row in each menu.
- Shortcuts follow these built-in rows in pin order. The first shortcut has zero-based index 3 in Applications and 2 in Games. Each menu stores its own newline-separated component IDs in `android-menu-applications` or `android-menu-games`. The host calls `resume()` after opening or restoring to resolve current labels and icons. A missing component stays removable. Recreating the menu restores shortcut focus by the saved `component` ID.
- For shortcuts, Select launches the exact activity. Right softkey then Select removes only that shortcut. Right softkey then Down and Select opens Android App info.
- Center or the left softkey selects the focused item on an initial key press. Only the four suites send a `suite` extra to JmeActivity. Android apps posts `ui.open("AndroidAppsFromApplications", new Bundle())`. The host must handle that internal route and call `open("Applications", args)` with boolean `android-return` true on drawer return, or restore the saved menu bundle. The saved row is zero-based, excluding the offline web header. Opening and restoring do not launch anything.
- For built-in rows, right softkey opens More. Center opens Information. Down then Center from More opens Permissions. OK or Back returns to More. Back again returns to the same row. Back from the list exits. The host can map hardware Menu separately.

## Evidence and adaptations

Frame paths below are relative to `artifacts/`.

- `native-offline-final/second/05-application-list.png` and `06-photomate-selected.png` show both Applications selections. `native-offline-fotoquest/first/07-games-list.png` and `native-offline-entertainment/remaining-first/014-solitaire-selected.png` show the Games selections. The shared securityRows renderer supplies the 200-pixel focus at x=15, y=95 or 126, 31-pixel pitch, 25-pixel font, divider at y=173 and Select / More. It uses the shell's animated highlight and respects disabled animations. The extra Applications row shifts the divider down one pitch.
- The globe and key match bank images 58934 and 59910 at (4,68) and (4,99). The shell applies its bank channel convention. The 16-pixel icons come directly from the packaged suite JARs at draw time, with normal RGB at (31,103) and (31,134). An asynchronous first read may leave the icons briefly absent. Names begin at x=49. No new artwork is packaged.
- The host check compares reference RGB against fully opaque suite pixels and bank pixels of alpha at least 235, requiring mean absolute channel error below 4 on the 0–255 scale. Observed differences were 1.89 for the globe, 0.24 for the key and 1.87–2.20 for the suite icons. This checks source correspondence independently of Android rendering.
- `native-offline-entertainment/remaining-first/009-games-list.png` shows only the final letter of the selected long name. The one-second hold, 20 ms per pixel and restart are estimates. The shared highlight timing also comes from the shell.
- In the same directory, `010-game-more.png` shows disabled file operations and Permissions. `011-game-launch.png` shows “Cannot be moved”. The shorter read-only panel offers manifest information and actual adapter restrictions. Its content and Android help are adaptations. The Sony Ericsson web row is decorative offline. Android apps uses the existing Organizer Applications icon 60885.
