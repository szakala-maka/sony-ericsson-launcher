# Native imaging and Internet applications

`SonyImagingApp(SonyUi)` implements `SonyApp`, `appId() == "imaging"`. It accepts
the exact original menu IDs `Camera`, `InternetServices`, `PlayNow`, `MusicRecognition`,
and `PictureEditor`, plus `PhotoDJ` and `TrackID` aliases. `RSS_Reader` is retained
as a fallback; register the dedicated RSS module first. Route imaging before
media, whose legacy `PictureEditor` image list otherwise overlaps.

`MusicRecognition` now reaches the TrackID service-status page. Recording,
fingerprinting and recognition remain unimplemented; this routing correction
does not establish a working recognition service. Internal article links may
prefill the browser through a validated HTTP(S) `url` extra.

Root device testing found that the API26 AVD has no WebView provider. Browser
construction now catches provider startup failure and paints a native Back
screen instead of crashing the launcher process. That fallback was tested;
actual page rendering on this AVD remains unverified. HTTP is allowed for
explicit user-entered browser/feed URLs; HTTPS is preferred and RSS rejects
HTTPS-to-HTTP redirects.

## Root integration

Declare these non-exported activities (no intent filters):

- `dev.k770.nativeui.imaging.NativeCameraActivity`
- `dev.k770.nativeui.imaging.NativeBrowserActivity`
- `dev.k770.nativeui.imaging.NativePhotoActivity`

Permissions: `CAMERA`, `INTERNET`, and `WRITE_EXTERNAL_STORAGE` with
`maxSdkVersion="28"`. Declare camera hardware optional. No microphone permission
is used by these applications. Photo enrollment uses `ACTION_OPEN_DOCUMENT`
with a persistable read grant, so no broad image-library permission is needed.
An optional `uri` argument in `SonyImagingApp.open` opens that granted content
URI in PhotoDJ. An Android photo picker is only the permission boundary, not the
editing application. Neither camera nor Internet starts an Android counterpart.

## Implemented behavior

Each standalone activity paints the shared `NativeArtwork` original theme and
Sony fonts, `NativeChrome` status/title/softkeys, and `SonyUi` original-language
lookups on a logical 240x320 LCD. No screenshots, replacement icons, Android
action bars, Android editor widgets, or browser/camera redirection are used.
The engine surface is restricted to the LCD content rectangle. Menu/soft-left
maps to Sony LSK, short Back/soft-right to RSK, held Back/Escape to Sony BACK;
DPAD, Enter/center, camera key and Delete are mapped explicitly. Touch softkeys
also work. Ordinary generated status explanations describe real engine state.

Camera uses Camera2 TextureView preview, real still-capture JPEGs, autofocus
trigger when supported, sensor-bounded digital zoom, sensor/display JPEG
orientation, camera lifecycle cleanup, and a background save to MediaStore.
It prefers the rear lens and caps chosen photo/preview sizes when the driver
offers appropriate streams. Capture never starts automatically after permission
grant. On Android 10+ each new image stays pending until the write succeeds;
failed inserts are removed. Android 8/9 explicitly request legacy write access.
Left/right focuses; up/down zooms; center/LSK captures. No video or microphone
recording is implemented or requested.

PhotoDJ decodes actual content URI images, samples oversized pictures to a
maximum 1600-pixel side, normalizes EXIF orientation, and edits bitmaps off the
UI thread. Rotate left/right, movable/resizable crop, brightness and contrast
steps, manually targeted bounded red-eye correction, three Undo levels, and
JPEG save-as-copy operate on the loaded image. Arrow keys move the crop or
red-eye target; 1/3 shrink/enlarge it. Red-eye only reduces dominant red inside
the chosen circle. Originals are never opened for writing. Edits get a private
PNG recovery copy; saved instance state can reopen it after configuration/process
recreation. Unsaved changes require explicit discard before exit/replacement.
Save creates a new MediaStore row, changes the current source to that copy, and
never overwrites the original. Undo history is bounded to the live activity.

Internet renders real HTTP(S) addresses in a local WebView with Sony Canvas
address editor, back/forward, stop/reload, bookmarks and capped persistent
history. Entries may be opened or deleted; no firmware service URL is invented.
JavaScript defaults off and can be enabled explicitly in the browser menu.
File/content access, file universal access, mixed content, popup windows and
third-party cookies are disabled; no JavaScript bridge exists. TLS errors are
cancelled, WebView microphone/camera/geolocation requests are denied, and media
requires a user gesture. Non-HTTP(S) top-level navigation and URL credentials are
rejected. Browser state lists are private application preferences, capped at 100.
RSS reader currently shares the Internet address/navigation engine. PlayNow and
TrackID truthfully show service availability and offer user-entered addresses;
they do not simulate recognition, purchases or closed-service connectivity.

## Fidelity and verification limits

Fonts/theme/status assets are recovered original resources and labels use the
original language resolver where present. Titles bind the original menu symbols
`MENU_CYBERSHOT_TXT`, `OLP_TITLE_TXT`, `DIL_PRE_PLAY_LINK_TXT`,
`RSS_READER_MENU_TXT`, and `MENU_PICTURE_EDITOR_TXT`. Empty camera/photo views
use the original `DESKTOP_CAMERA_ICN`/`ENTERTAINMENT_MENU_PICTUREEDITOR_ICN`.
The original menu binding source is
`native-shell/src/main/assets/sony/fs/tpa/preset/system/menu/menu.ml`.
`research/offline-photodj-red-eye-wake/report.md` supplies the original
Red-eye removal, Undo and Save picture label evidence; its captured screenshots
are not runtime UI resources. The native pixel algorithm is explicitly an
adaptation, not a reconstruction of that firmware algorithm.
These application content layouts and
Android engine behavior are adaptations; pixel-exact original Camera/PhotoDJ/
Internet geometry and firmware algorithms have not been independently proven.
This document does not claim complete firmware application fidelity. Camera
video, flash/exposure menus, PhotoDJ decorative frames/stamps/text/drawing,
full-resolution editing, dedicated RSS subscription parsing, original browser
selection mechanics, and closed Sony online services remain unimplemented.
Recovery is best effort in application cache, which Android may evict; Undo does
not survive activity recreation. WebView uses installed Android rendering and
may not display sites that require unsupported permissions or disabled scripts.

Host validation command:

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File android-launcher/fidelity/imaging-native-tests/Test-Imaging.ps1
```

It compiles policy/pixel code as Java 8 and checks address allow/deny cases,
brightness/contrast known pixels and alpha invariants, red-eye circle clipping,
color selectivity and invalid-bound rejection. It does not validate Android
Camera2 hardware, live network pages, Android permissions, UI layout or
MediaStore runtime. Root owns APK compilation and device validation.

Latest host result: PASS, 40,038 checks with `--release 8 -Xlint:all`.
Focused Android API35 compilation of all imaging package Java files and shared
source dependencies also PASS with `javac -encoding UTF-8 -source 8 -target 8
-classpath <SDK>/platforms/android-35/android.jar -sourcepath
android-launcher/native-shell/src/main/java -d <temporary-output> <imaging files>`.
The expected source/target bootstrap warning and compatibility deprecation notes
were emitted; no compilation errors occurred. This is not an APK/device test.

Root's first full APK assembly passed. Its initial lint found imaging camera
permission flow and persisted read-grant flag errors; both were fixed with a
direct permission check/explicit `SecurityException` handler and a literal
read-only grant flag. Crop intersection and Canvas allocation/accessibility
findings were also addressed. Final API35 source compilation after these fixes
passed. Root owns the combined lint rerun; no final lint pass is claimed here.
The platform `android.media.ExifInterface` dependency still triggers lint's
recommendation to use the maintained AndroidX library. Adding/updating build
dependencies is outside this imaging worker's ownership.
