# Native Sony Files

`dev.k770.nativeui.files.SonyFilesApp(SonyUi)` implements `SonyApp`, reports `appId() == "files"`, and accepts only the exact original menu ID `FileManager`. The root must register this app before routing the original entry to an Android fallback. This app never launches or depends on `FilesActivity`.

## Integration contract

- Reserve public `SonyFilesApp.REQUEST_TREE = 7301`. This is the only activity-result request code. The resulting `ACTION_OPEN_DOCUMENT_TREE` screen enrolls a folder permission; it never replaces the native file browser.
- Forward `activityResult`, `resume`, `pause`, `save`, `restore`, and `destroy` using `SonyApp`. `permissionResult` deliberately does nothing: no storage runtime permission is requested.
- Restore the app's saved Bundle before opening it after recreation. Its `session` token adopts the existing application-context worker session. `destroy()` distinguishes `Activity.isChangingConfigurations()` to retain that session across rotation. The instance must be destroyed when its Activity is destroyed, including if another Sony app is active.
- Submitted writes finish once after a final Activity destruction; workers hold application context, not the Activity. An operation journal is committed before a write. After process loss a remaining journal marker produces an explicit uncertainty warning, clears a restored Cut selection, and never restarts the operation.
- Forward permission-result callbacks even when Files is not currently active. Sharing and external viewers use normal `startActivity`; no additional result request codes or FileProvider are needed.

## Native workflow

The app paints the source theme, source font, original `DB_DATABROWSER_TXT` title, list highlight, lists, softkeys, confirmations, messages, and physical `SonyEditor` directly through `SonyUi`. Android widgets, dialogs, text editors, and file browser activities are absent. D-pad selects rows, Centre opens them, Left goes up, More opens actions, Back goes up or exits. The More menu offers Open, New file, New folder, Rename, Delete, Copy, Cut, Paste, Send, Details, Refresh, and Choose folder. Copy/Cut select an internal clipboard; navigating to another granted folder and Paste opens a native name editor.

New file edits UTF-8 content on the native screen. Text preview's Edit action saves as a newly named file, preserving the original instead of risking a failed in-place truncation. Delete requires a native Yes/No confirmation and rechecks the selected identity/version on the worker. Empty folders may be deleted after a complete empty listing; non-empty folders are refused. Conflicting names are refused rather than overwritten, including case-insensitive conflicts and detected concurrent creation.

`FilesLabelsTest` decodes the original firmware LNG, independently of Android, and confirms the labels' provenance. The source contains File manager (1126), Open (1286), New folder (1257), Rename (152), Delete (140), Copy (329), Paste (1115), Send (260), Details (359), Refresh (240), More (2232), Select (2270), Back (2976), Cancel (2166), Save (302), OK (2243), Yes (429), No (207), Continue (1738), and Edit (362). **New file**, **Cut**, and **Choose folder** are explicit Android-storage adaptation labels; safety explanations and provider errors are also adaptation text. Application workflows use the shared Sony layout primitives, not recovered pixel-exact file-application state logic. No claim is made that these adapted states are reconstructed original firmware behavior.

## Storage and transfer safety

All provider queries, permission persistence, reads, image decoding, writes, renames, deletions, and transfer hashes run on a session executor. UI drawing and physical input remain on the main thread. Loading queries use cancellation signals and generation checks; transfer progress uses main-thread redraws without querying providers from draw/key handlers.

Folder enrollment masks the returned intent's actual read/write flags, requires that the provider offered a persistable grant, calls `takePersistableUriPermission` with only the returned flags, and checks the resulting persisted read and write capabilities independently. A read-only folder permits browse/preview/Copy and clearly refuses mutations. Revoked or unavailable folders produce a recovery message with native More > Choose folder; missing document/provider, incomplete/loading/error listings, and virtual/partial files fail explicitly.

`FilesTransfer` is a provider-independent safety core used by the SAF adapter. Before opening a destination for writing it checks source/folder document identities, a complete destination name/identity listing, the newly created identity against the source, folder, and every pre-existing identity, the exact returned name, writability, and a second conflict check. SAF identities use authority plus document ID, so tree URI aliases cannot hide source identity. The adapter rejects creation results from another authority. Source streams open before creation. Both streams must flush/close successfully before copy completion; reliable descriptor errors are checked by the adapter.

Cut reads the closed destination back, compares byte count and SHA-256 against the bytes written, requires the original's known size/last-modified metadata and delete capability to remain stable, and re-reads the source bytes with SHA-256 as well. A synchronized one-way deletion gate rejects accepted cancellation and stops accepting cancellation once deletion starts. Source deletion is never reported as confirmed if the provider returns false or throws. Failures before that gate keep the source and warn about any partial or unconfirmed destination. Partial files are deliberately left for inspection; no automatic cleanup risks removing an aliased or uncertain provider document. Cut selection is consumed after every attempted transfer and must be explicitly selected again.

## Explicit Android boundaries and limits

- Native preview supports UTF-8 text up to 32 KiB and Android-decodable still images, sampled to at most 640 pixels per dimension before drawing inside the 240x320 Sony LCD. Animated images show a still frame. Larger text reports the native limit; it does not silently redirect to a widget editor. Non-UTF-8 text or image/file formats the native decoder cannot handle offer a native confirmation before an external Android viewer.
- Send first displays a native boundary explanation, then opens the Android share chooser with a read-only URI grant and ClipData. An unsupported-format viewer also receives only a read grant.
- Directory Copy/Cut/Paste and recursive deletion are explicitly unsupported. Virtual or partial documents are refused. Text creation is limited by the physical editor to 32,768 Java characters; names to 180 characters.
- SAF offers no atomic conditional create/delete or source-version lock. The app checks names before and after creation and content/metadata before Cut deletion, but a provider or concurrent writer can still race the final provider call. Unknown metadata keeps the source; a provider failure during deletion yields an uncertainty warning.
- A provider that hangs inside an I/O call can delay its session worker. Cancellation never blocks the UI and is honored at the next safe point; it cannot force an uncooperative provider to return. No transfer is duplicated to work around a blocked provider.

## Validation

Run from the project root:

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File android-launcher/fidelity/files-native-tests/Test-FilesNative.ps1 -CompileAndroid
```

Host verification: **57 transfer integrity checks passed** under `javac --release 8`; original file-label provenance passed against the checked-in `en.lng`; assigned Android sources compiled against the installed API 35 `android.jar` with Java 8 source/target. The Android compilation only follows the Files source dependencies into shared UI classes; it does not run a root Gradle build. JDK 17 emits the expected source-8 bootstrap-classpath warning.

The hostile test store covers byte-exact Copy/Cut, readback corruption, same-size/timestamp source mutation, changed metadata, unknown size/timestamp, stream read/flush/close failures, null streams, aliased identities, name conflicts (including a concurrent one), refused directories/virtual documents, incomplete listings, cancel before/during copy/verification, the irreversible cancellation gate, and uncertain deletion/creation outcomes.

No device actions, full app build, APK installation, rotation instrumentation, or visual screenshot verification were performed by this implementation sub-agent. Those integration/device checks belong to the parent task; host compilation is not evidence that the full device workflow has been exercised.
