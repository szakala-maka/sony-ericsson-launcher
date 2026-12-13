# Native Sony File manager

## Sound playback

The original Music list on files-final-b step 125 has Play and More on MusicDJ demo. Its All files heading uses 60012 at (77,35). MIDI rows use 59932 and the M4A uses 59930 at x4. The phone badge 59952 at x31 moves to a single 60014 in the In phone heading on files-deep-a step 230. File text moves from x58 to x31. The corresponding card header uses 60013 by inference. Step 233 shows the Information sheet. Android reports the modification date where available, so the sheet labels it Date. Duration comes from the prepared player. Before preparation the sheet shows Unknown.

The file browser keeps the displayed sort and filter while the sound panel is open. It reuses the Music player body with the Sony notes artwork. The original trace establishes the file list and softkeys. Playback controls and the More actions are an Android adaptation. Play all visits the visible sound files in sequence and stops on a failed open. Loop is local to the panel. Opening Information, Send or Open with releases the player. The Android chooser still requires confirmation.

SoundSource rechecks file identity and version before and after opening a read-only descriptor. Mounted paths use the existing storage policy and no-follow open. Android tree documents require a current URI grant and a seekable regular file. API 26 through 29 also require readable descriptor flags in procfs. A single playback worker serializes preparation, seeking and release. A timeout ends the wait on screen after 15 seconds. A provider call that ignores cancellation can still delay subsequent opens. Back, End, loss of foreground and a noisy audio route release the preview. Audio focus loss pauses it. No path, temporary URI or preview queue is saved to Music player.

Opening a regular .vcf entry runs the existing access and version
check, then passes a content URI to the native phonebook. The receiving
screen shows only supported fields. A new copy requires **Save** in
the editor. Back returns to the same File manager session. **Open with**
still offers Android viewers. This path is an Android adaptation.

`dev.k770.nativeui.files.SonyFilesApp(SonyUi)` implements `SonyApp`, reports `appId() == "files"`, and handles the exact original menu ID `FileManager`. The app uses the shared Sony Canvas, original font, theme, list highlight and physical editor. It has no dependency on `FilesActivity`.

## Storage tabs in v0.16.0

Left and Right switch between All files, On Memory Stick and In phone. Phone shows primary storage. Memory Stick shows mounted secondary volumes. With mounted primary storage but no secondary storage the card tab shows the original warning. Use Left or Right to return. Without all-files access, the location actions remain available. The combined view keeps duplicate categories separate by volume. Open a volume row to see its complete accessible root. More on a folder offers Send, Sort by, Memory status and Information. Send lets the user choose one file and review a handoff to Android. Sort by sets the order for the next listing. Refresh, All files access and Choose folder remain at the bottom of the locations list. Back returns to the selected location.

The storage worker looks for existing DCIM, Pictures, Music, Games, Movies, Videos, Applications, Download and Documents directories. DCIM appears as Camera album. No directory is created during browsing. Clipboard destinations use the same path-based rows. Host checks use separate temporary phone and card trees, including a read-only card. The Android test renders six temporary directories in app cache. Actual removable media, live grants and OEM directory restrictions still need a handset.

The retained 04-pictures-selected frame gives x4 and y100 + 31 per row for the six 25-pixel icons. Records 58928, 58940, 59954, 58935, 60018 and 59906 correspond to Camera album through Applications. The three tab pairs are 59963 through 59968. Access, refresh and volume rows are Android additions.

## Integration contract

Register Files and Display with the launcher. Forward `activityResult`, `permissionResult`, `resume`, `pause`, `save`, `restore` and `destroy` through the existing SonyApp callbacks. Forward results even while another app is active. Reserve these request codes.

| Code | Callback | Purpose |
| --- | --- | --- |
| 7301 | activityResult | ACTION_OPEN_DOCUMENT_TREE folder enrollment |
| 7302 | activityResult | Manage all files settings on Android 11 and later |
| 7303 | permissionResult | READ_EXTERNAL_STORAGE and WRITE_EXTERNAL_STORAGE on Android 8–10 |

Keep the existing read permission through API 32 for shared media consumers. Declare `android.permission.MANAGE_EXTERNAL_STORAGE`, set the write permission's `android:maxSdkVersion="29"` and set `android:requestLegacyExternalStorage="true"` on the application for Android 10. Add the read-only sharing provider under the application.

```xml
<provider android:name=".files.FilesShareProvider"
          android:authorities="${applicationId}.files.share"
          android:exported="false"
          android:grantUriPermissions="true"/>
```

Open a regular `.thm` file, case insensitive, to call `ui.open("DisplayImportTheme", args)`. Select **More → Use as → Wallpaper** on a picture or its preview for `ui.open("DisplayImportWallpaper", args)`. Screen saver and Start-up screen send the same picture to their respective Sony previews. All bundles carry the display name in the string `name` and a string `uri`. SAF uses its content URI. A mounted file uses `Uri.fromFile(new File(path)).toString()` only for this in-process route. Display validates and previews the file before application. Files never puts a file URI in an external intent.

## Access and navigation

- Select **All files access** to read the explanation, then **Continue** to open Android's per-app manage-all-files page using the launcher's actual package. If that activity is missing, Files tries the Android list of apps with this special access. It never prompts automatically. Files rechecks `Environment.isExternalStorageManager()` on return, regardless of the result code.
- On API 26–29, Continue requests runtime read and write permissions. Read-only and denied grants are handled separately. Android 10 also requires legacy storage mode. **Choose folder** stays available when broad access is denied, revoked, unsupported or undesired.
- Mounted storage comes from StorageManager. On API 26–29, the app uses the primary external directory and derives removable roots only from exact platform-provided app-directory suffixes. Read-only mounts are labelled. **Refresh** re-enumerates volumes. Android may still prohibit access to protected directories. Browsing uses actual storage contents and creates no stock folders.
- **Choose folder** uses Android's picker solely to enroll a SAF tree. Files masks the actual returned permission flags, checks for a persistable grant, then verifies persisted read and write access independently. **Saved folder** reopens the most recently enrolled tree. A missing, incomplete or revoked tree produces a recovery message. Use Back to return to storage locations.
- D-pad selects rows. Centre or the left softkey opens the selection. The right softkey opens **More** on a populated folder. In an empty folder the left softkey offers **More**. One Back closes the current submenu or preview, ascends one level, returns from a mounted root to storage locations, or exits from the locations list. Folder ascent restores the child selection where possible.
- **More → Manage file → Copy / Move / Rename** acts on the selected file. Copy and Move open a destination list. Select a location, open a folder or add one with **New folder**, then press the right softkey **Paste** and confirm the filename. Back at the destination list cancels the selection. Folder rename appears directly under **More**. Delete requires explicit Yes/No confirmation and an empty folder for directory deletion.
- **New file** creates UTF-8 text. Preview **Edit** saves under a new name to preserve the original. Native text preview accepts up to 32 KiB of UTF-8. Image preview samples still frames to roughly 640 pixels per dimension. Oversized, unsupported or invalid formats can require an external viewer. Text input is limited to 32,768 Java characters and names to 180.
- **Send** and external preview show a Sony confirmation before launching Android with a read-only content URI and ClipData. SAF shares the provider URI. Mounted files get unique, exact grants via FilesShareProvider. Each open rechecks storage access, the original version and file type. The provider accepts only read mode, never resolves a caller-supplied path, and retains up to 64 grants in process memory. After process loss or eviction, send again.

## Sort and search

Open a mounted or SAF folder. **More → Sort by** offers File name, Date, File type and File size. The Pictures flyout follows the retained files-deep-a steps 115–116, 121, 125–126 and 131, including the highlight on the current choice. The English slots are 1423, 1094, 1093, 1097 and 1095. Sort by and Search follow the existing Android actions to preserve their forward key sequences.

The Android implementation places folders first alphabetically. Files sort by name, newest modification, extension (MIME fallback) or largest byte count. Unknown sizes and dates follow known values. Ties use name and identity. The selection follows the exact path or document URI. Sort order applies across folders in the current session.

Press a letter or digit to start a fresh query, or **More → Search** to edit the current one. Use the physical multi-tap editor and press Centre to match any part of a name, including extensions, without regard to case. Results stay within this folder. Back cancels editing, leaves a viewer or dismisses a filter one level at a time. **No matches** offers Search again. Back returns to the complete folder. The original slots for Search (1390) and No matches (2558) supply labels. These query controls and sort directions are Android choices.

Sorting and filtering rebuild picture indices and invalidate the thumbnail page. The viewer cycles only through visible images. Refresh reapplies the query to a fresh listing. Leaving the folder clears the query. Destination selection remains folder-only and transfer checks always read the complete storage listing.

## Pictures and physical keys

**More > View mode** offers 5 x 5 thumbnails, 3 x 3 thumbnails, Thumbnail list and List. Picture folders default to five columns. Video folders default to three columns. Other mixed folders generally use List. Explicit choices are stored locally under SHA-256 digests of the folder identifiers. Only the last 96 are retained. The selection follows the same entry through view changes. Clipboard destinations keep the directory list.

The two grids and the thumbnail list use a cancellable worker. At most 25 cells are retained. Each file version is checked before and after decoding. Missing frames fall back to type icons. Videos use provider thumbnails where available or read a verified descriptor with MediaMetadataRetriever. The longest side is bounded to 144 pixels. The fallback rejects frames over 2,073,600 pixels on Android 8.0 and 9,437,184 on API 27 and newer. A slow codec call can delay cancellation. Centre opens the internal video activity with a content URI. More > Open with offers an external viewer after confirmation.

Left and Right move one cell in a grid. Up and Down move a row or a list item. Directions wrap. Centre and the left softkey open the selection. Clear requests deletion with confirmation. Back ascends one directory.

## Marked files

Open **More > Mark > Mark several**. Centre toggles the current file. Folders and incomplete documents are skipped. Mark all selects at most 32 files and refuses a larger set without silently truncating it. Marks use file URIs and keep the original version for the next operation. Back clears them. The marked More menu includes Unmark all, Mark all, Send, Manage file, Delete, Sort by and Cancel. A filtered folder marks visible results only.

Send validates all files before opening the Android chooser. Multiple files use ACTION_SEND_MULTIPLE with ClipData and read-only grants. Copy and Move use original names after a separate Paste confirmation. Delete requires confirmation and is permanent. Source identities and destination names are checked across the batch before mutation. The shared transfer code rechecks each file. A failure stops the batch and reports confirmed completions. No rollback occurs. Cancel during a deletion can stop later items but cannot reverse that deletion. Recreating the screen discards marking and review. Operations already submitted use the existing journal.

## Picture viewer

The viewer centres the sampled picture on black, preserves small images at their own size and counts regular pictures only. Left and Right cycle through those pictures. The left softkey rotates the view clockwise into Landscape. Up and Down also browse there, and the left softkey now offers Send through the usual confirmation. Back exits Landscape, then Back exits the viewer at the last displayed item. **More** includes Send, Edit in PhotoDJ, Use as, Delete, Slide show for multiple pictures, and Information with the original pixel dimensions. Slide show offers Portrait and Landscape and advances three seconds after each successful decode. Left softkey pauses and resumes, right softkey toggles controls. Back leaves the slideshow in the portrait viewer. The timer stops on pause. The slide interval is an Android adaptation.

## Comparison with retained firmware

The checked-in `menu.ml` at line 467 defines desktop item seven as `FileManager` with `DB_DATABROWSER_TXT`, the two desktop icons, the shortcut icon and an internal link. The retained `artifacts/native-offline-files/second/report.json` identifies an original UI capture in compatibility mode with authentic boot unverified. These frames guided the controls.

| Retained frames | Observed behavior and Android treatment |
| --- | --- |
| 03–05, 76–80 | **All files** showed category rows with Open / More, a Pictures grid with View / More, and a black picture viewer. Files keeps the grid, viewer and key roles. The three original tabs use mounted Android volumes and real category folders. |
| 06–10, 23–27 | A picture had Send, Edit in PhotoDJ, Use as, Manage file, New folder and Delete. Manage file showed Copy, Move and Rename. The protected stock picture rejected copying. Files uses the observed management labels and Android access checks. Edit in PhotoDJ opens a revalidated content URI in the local editor. Save creates a copy. Firmware-specific protected-file policy remains outside this workflow. |
| 34–41, 50–58 | Copy to and Move to offered Memory Stick and Phone, then New folder and Add or Open / Paste. Files offers actual mounted or enrolled destinations and requires a filename confirmation to avoid overwriting. |
| 68–75 | Delete file? and Delete folder? used Yes / No. Files additionally refuses recursive deletion. |

The retained sequence shows **Use as**. The original files-deep-a step 159 also shows Wallpaper, Screen saver, Start-up screen and Contact picture. The first three are connected here. `FilesLabelsTest` verifies original English LNG resources including File manager (1126), Manage file (1204), Move (1241), Use as (1475), Wallpaper (56), Copy to (1118), Move to (1240), Delete file? (1137) and Delete folder? (1132). All files access, Storage locations, Choose folder, Saved folder and New file are adaptation labels.

The additional compatibility captures in `artifacts/native-offline-exhaustive/files-deep-a` and their recorded keys show Information and Clear in steps 25–30, image navigation and the More menu in 31–36, Landscape, Send and successive Back presses in 37–41, a folder cell in 100 and View mode in 115. The grid uses the original bank assets 60012, 60014 and 59975. The English language checks include Landscape (705), Slide show (1418), View mode (1494) and Information (1190). PhotoDJ receives a content URI after the selected file is revalidated. Remote screen and destructive image rotation remain outside this viewer. See [the motion comparison](picture-motion-tests/README.md) and [Memory status checks](memory-status-tests/README.md).

## Four-view verification

- [Grid checks](file-grid-tests/README.md) and [list checks](file-list-view-tests/README.md) cover original icons, rows and focus. [Popup checks](file-options-view-tests/verify.py) use the six language packs and 12 View mode panels.
- [Batch checks](file-batch-tests/Test-FilesBatch.ps1) cover temporary direct storage and synthetic provider errors. [Video checks](file-video-thumbnail-tests/Test-VideoThumbnail.ps1) exercise the provider and descriptor paths.
- Install both debug APKs on a disposable Android emulator and run `adb -s <serial> shell am instrument -w dev.k770.launcher.test/dev.k770.nativeui.files.FileManagerDeviceTest`. The test provider grants temporary access to an isolated tree. The native SAF backend copies, checks conflicts, moves and deletes test files. The test decodes a bounded Demo tour frame. A separate injected session exercises keypad navigation and layout persistence, prepares intents and cancels confirmations. It writes files28 PNGs under the launcher's private display-checks directory. These tests do not enroll a folder through the picker, change mounted user storage or launch an external app.

## Safety and recovery

Worker sessions hold application context. Restore saved state before opening the app after recreation. A retained session token adopts ongoing work across rotation. Final destruction allows submitted writes to finish once. The operation journal is committed before writing. A remaining marker after process loss warns about uncertain outcomes. No write is replayed and a transfer selection is never reconstructed from an unverified path.

Direct file operations check access, mounted root boundaries and resolved paths. Links and non-regular files are excluded from transfers. Mounted roots cannot be renamed or deleted. New files are created exclusively and the same open channel is retained through conflict checks. SAF identities use authority plus document ID. Folder metadata, selected versions, destination names and returned identities are checked on the worker. Errors and incomplete listings stop mutation.

Move uses the shared transfer core across direct and SAF locations. Both streams must close successfully. Move verifies byte counts and SHA-256 by rereading the destination and original, rechecks identities and metadata, then passes a synchronized cancellation gate before deleting the source. Unknown source size or timestamp prevents deletion. Unconfirmed deletion is reported explicitly. A partial destination may remain for inspection. A stalled provider can delay cancellation until the next safe point. Neither backend provides a transaction against concurrent edits between the final check and mutation. Directory transfers and recursive deletion are unsupported.

## Validation

Run from the project root.

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File android-launcher/fidelity/files-native-tests/Test-FilesNative.ps1 -CompileAndroid
```

The host run passed picture ordering, MIME and extension detection, grid wrapping, short rows, page boundaries, sampling limits, 58 transfer integrity checks and 37 real temporary-filesystem checks, including Windows junction confinement, denied and read-only access, stale selections, name conflicts and verified moves between two test roots. The original-language checks passed. The assigned sources and their UI dependencies compiled against Android API 35 with Java 8 source and target. JDK 17 emitted its source-8 bootstrap-classpath warning.

For integration, open an enrolled folder containing only four valid images named A.jpg through D.jpg. Wait for each folder or preview load to finish. Right selects B, Down selects D, Centre shows 4/4, Right shows A at 1/4 and Left returns to D. Soft Left enters Landscape, Back restores portrait, and Soft Right → Up → Centre opens Information. Back returns to D. Soft Right → Down twice → Centre opens Use as, where Centre requests Wallpaper, Down → Centre requests Screen saver and Down twice → Centre requests Start-up screen. To leave without applying anything, press Back in Use as, Back in More and Back in the viewer. The grid should still select D. Soft Right → Down four times → Centre **in the viewer** opens the Slide show orientation menu. Repeat with mounted storage and a SAF tree.

FolderViewTest exercises a real temporary read-only mount model and synthetic SAF metadata, duplicate names, unknown values, sort ties, case folding, replacement queries, stale results, viewer order and destination isolation.

In the four-image PictureDeviceChecks fixture, finish the previous checks first with the PNG selected. Press Soft Right, Up twice, Centre, Down twice, Centre to sort by File type. The PNG remains selected at index 3. Press Soft Right, Up twice, Centre, Up twice, Centre to return to File name. The PNG moves to index 2. Soft Right, Up, Centre, 2, Centre finds Call.jpg alone. Back restores four images with Call selected. Press 9, Centre for no matches and Back for the full folder.

The isolated test does not run Gradle, launch a device, grant Android permissions or apply a theme. Device integration checks should cover denial, grant, revocation on resume, SAF-only access, removable media removal, rotation, external grants, Display previews and the physical single-press Back path.

The viewer plays bounded GIFs with their original frame delays and loop counts. Zero delays use 50 ms. The grid uses a middle frame to avoid blank introductory frames. A GIF over 2 MiB, 640 pixels per side or three million decoded frame pixels falls back to the sampled static Android decoder. The API 36 picture fixture uses original bundled images in an isolated session. It verifies GIF progress, grid selection, landscape, Use as, Information and cancellation of a delete prompt.

The API 36 fixture also verified File type and File name sorting with selection retention, a keypad search matching Call.jpg alone, an empty result and Back to the complete folder. It used synthetic folder metadata with the original picture assets.
