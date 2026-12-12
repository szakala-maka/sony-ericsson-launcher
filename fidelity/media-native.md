# Native media applications

`dev.k770.nativeui.media.SonyMediaApp(SonyUi)` implements `SonyApp`, with app ID
`media`. It handles the original `menu.ml` entry IDs `MediaPlayer`,
`MediaPlayer_Video`, `SoundRecorder`, `FMRadio`, `PictureEditor`, and the hidden
`LatestPicture`. These entries stay inside the launcher/native video activity;
there is no Android music/gallery/recorder player redirect.

## Implemented behavior

Music queries actual `MediaStore.Audio.Media` content URIs on an IO executor,
sorted by title. Artists and albums group those actual rows. Selecting a track
creates a real service-owned `MediaPlayer` queue; app exit leaves active playback
running. Play/pause, previous/next, five-second seek, shuffle without repeats
within a traversal, and repeat off/all/one are implemented. Explicit Next escapes
repeat-one. Previous restarts a track after three seconds; otherwise it selects
the previous queue item. Now playing shows actual track/artist/album, elapsed and
total time, and bounded decoded embedded cover art when present. Without cover
art it uses the recovered `MEDIAPLAYER_DESKTOP_ICN`, never fabricated album art.

Music also provides independent named playlists under **Playlists**. **New
playlist** creates an empty named list without playing anything; names use the
shared SonyEditor and original Input image/font. Select a list, then More for
Play, Add media, Rename playlist, Delete playlist, Delete from playlist, Move up,
Move down, or Sort by (Artist/Title). Add media selects actual queried audio
rows; an existing reference is marked and cannot be added twice to the same
list. Multiple lists can reference the same source independently. Selecting a
track explicitly plays that list in its saved order through SonyPlaybackService.
Delete playlist and Delete from playlist both require a named Yes/No
confirmation; Back/No cancels. These operations only delete playlist references,
never MediaStore content or recordings. Manual Move up/down changes the selected
track's saved position by one and stays within the list.

`PlaylistModel`, `TrackRef`, and `PlaybackSnapshot` are Android-free models.
Versioned, bounded, private SharedPreferences records persist playlist UUIDs,
names, exact source URIs, order and selected playlist separately from the service
queue, current queue index, position bookmark, shuffle and repeat. Writes run on
the owning IO executor/audio worker and use commit with a visible failure state;
failed playlist edits revert to the last saved model. Names are trimmed,
nonempty, at most 80 UTF-16 code units, and unique without case; there are at most
64 lists and 2,000 tracks per list/queue. Records have a 4 MiB encoded limit.
Invalid versions, counts, identities, duplicate playlist identities/names or
tracks, truncation and trailing bytes are rejected as whole records. Malformed
saved data displays an error and restores an empty, stopped model.

Source hints never authorize playback. MediaStore audio is resolved by its exact
`content://media/<volume>/audio/media/<id>` identity, with a matching row ID and
readable provider descriptor; titles, `_data` paths and external activities are
never used as fallbacks. Files are accepted only after canonical resolution to
direct `.m4a` children of this app's private `files/recordings/` folder. Missing
or unreadable selected tracks report an in-app error. Named playlists retain
missing references until explicitly removed. When restoring a saved queue,
unavailable references are omitted with a reported count; the current surviving
identity keeps its bookmark, or the next/last surviving item is selected stopped
at zero. Volume-qualified URI identities remain distinct even when row IDs match.

`SonyPlaybackService` owns an API 26+ audio-focus request, a `MediaSession`,
foreground media playback notification with transport actions, and a dynamic
headphone-disconnection receiver. A HandlerThread owns player calls and source
IO. Audio-focus transient loss pauses/resumes; ducking reduces volume; permanent
loss and unplugging pause. Headset/media keys operate the existing session.
Notification controls explicitly start/promote the foreground service. Paused
sessions keep their queue and controls for up to ten minutes, then release the
engine and foreground notification. Queue bookmarks survive process death/reboot,
but playback does not automatically resume. Passive app open/resume/restore reads
saved state without creating or starting a stopped playback service (a bind to
an already running service uses no AUTO_CREATE flag). Service restoration never
constructs/prepares a player, requests focus, promotes foreground status, or posts
a playback notification. Cold Next/Previous only changes the stopped selection;
explicit Play/Select is required to start sound. Shuffle/repeat can also be
changed while stopped without creating a service. Position is saved on pause,
seek completion and queue changes, and about every five seconds while playing;
abrupt termination can therefore lose the most recent few seconds. Shuffle mode
survives, while its transient traversal bag/history is rebuilt. Active playback uses a partial wake lock through
`MediaPlayer.setWakeMode`; the manifest needs `WAKE_LOCK`.

Sound recording uses `MediaRecorder` with microphone/AAC/MPEG-4 and saves `.m4a`
files under the app's private `files/recordings/` directory. Only an explicit
Record key starts it. Granting permission, opening the app, restoring state, or
receiving a callback never starts recording. Leaving the foreground stops and
saves a recording; too-short/failed files are removed. A one-hour/100 MiB limit
stops and saves through the same cleanup path. Down opens the saved recording
list; Select plays one through the same native audio service. App storage owns
these files; uninstalling the app deletes them.

Pictures query actual image rows, decode dimensions before sampled bitmap
loading, apply MediaStore orientation, and fit into the native LCD body.
Left/right browse pictures. `LatestPicture` opens the newest image by provider
date and ID. `PictureEditor` currently opens this viewer: editing, filters, and
image export are not implemented. The original entry name does not imply a
working PictureDJ editor.

Videos query actual video rows and open `SonyVideoActivity`, an app-owned
`VideoView` surface inside the original-resource 240×320 chrome. Select/LSK
play/pause; left/right seek five seconds; RSK/Back returns to the original menu
context. No Android `MediaController` is installed. Video pauses on activity
pause and restored video stays paused. Unsupported codecs show an in-app error.

FM radio shows a native unsupported-status screen. There is no public Android
FM-tuner API, verified tuner hardware/backend, station list, or simulated
reception in this implementation. Samsung/Qin plugin fallback is not configured
or automatically launched.

## Keys and integration

All launcher-facing input uses `SonyApp` logical keys. In now playing, Select
toggles playback; left/right select tracks; up/down seek forward/back five
seconds; `#` toggles shuffle and `*` cycles repeat. LSK opens the same controls
as an options list, including refresh library and Stop. RSK/Back navigates
within media, then calls `SonyUi.exit()` to return to the original menu. End
exits media without stopping music. Recorder Select/LSK means Record/Stop.
The music root order is Tracks, Artists, Albums, Playlists, Now playing. In a
playlist Select plays the selected track and LSK opens More; Add media uses
Select/LSK to add one row at a time and Back returns. Name entry uses the shared
physical/multitap editor; no Android text or confirmation dialogs are introduced.

The host forwards lifecycle methods and `permissionResult`. Request codes are
7730 audio, 7731 images, 7732 video, 7733 microphone, and 7734 notifications;
7730–7739 are reserved for this module. Library access uses
`READ_EXTERNAL_STORAGE` through API 32, then `READ_MEDIA_AUDIO`,
`READ_MEDIA_IMAGES`, or `READ_MEDIA_VIDEO`. Record access is requested only on
Record. API 33+ notification permission is offered on the first explicit Play;
after that dialog, press Play again. Denial does not make notification permission
a prerequisite for foreground audio playback.

The root manifest must declare the storage/media/microphone/notification
permissions above, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`,
and `WAKE_LOCK`; `READ_EXTERNAL_STORAGE` has `maxSdkVersion="32"`. Components:

- `.media.SonyPlaybackService`: exported false, foregroundServiceType mediaPlayback.
- `.media.SonyVideoActivity`: exported false.
- `.media.SonyMediaButtonReceiver`: exported true, MEDIA_BUTTON intent filter.

## Resource evidence and fidelity limits

The exact IDs and original titles/icons come from bundled
`sony/fs/tpa/preset/system/menu/menu.ml`: music at the main desktop,
radio/video/PictureEditor/recorder under Entertainment, and LatestPicture under
Hidden_Elements. Canvas screens use `SonyUi`, the original verified VanillaGlow
background/highlight, original Sony fonts, theme colors, original title/softkey
helpers, and recovered menu icons. Native music fallback and recorder icons use
`MEDIAPLAYER_DESKTOP_ICN` and `ENTERTAINMENT_MENU_SOUNDRECORDER_ICN`.

Playlist command evidence is separate from the desktop `menu.ml` route:
`docs/k770-offline-files-recovery.md` and the `op.media-local.playlist` entry in
`research/offline-files-recovery/outcomes.json` record New playlist, Add media,
Sort by/Title, Rename playlist, Delete from playlist confirmation and Delete
playlist. The recovery document also records Artist/Title sort choices and
explicitly says manual drag/reorder was absent in the inspected menu. The later
`docs/k770-offline-files-final-recovery.md` and matching
`research/offline-files-final-recovery/semantic-inspections.json` record bounded
original cold retention of the Title-sorted two-track list. These are existing
firmware observations, not results of this Android implementation. Commands
resolve exact English strings through SonyUi when recovered; fallback/status
strings use the same Sony font. Move up/down, the combined More menu, Android
MediaStore picker/checkmark projection, uniqueness/size limits and comparison
rules are Android implementation choices. Their firmware layouts, geometry and
manual-reorder behavior are unproved.

This is functional native application behavior with original-resource styling.
The media app body geometry, English adaptation/status strings, queue semantics,
and video rectangle have not been qualified against physical K770 media screens.
Exact English labels are resolved from the recovered language when available;
explicit adaptation labels use that same original font. No media-player control
sprites or handset-specific media-layout measurements are asserted as recovered.
Android system permission dialogs, notifications, and hardware video decoding
are platform adaptations. DRM, streaming, equalizer, artwork
editing, recording sharing/export, background microphone capture, and FM tuning
are not implemented. Library refresh is explicit; there is no provider observer.
Gallery access follows the permission scope the OS grants, including limited
photo/video selection compatibility behavior on newer Android versions.

## Validation

Executed without a root build or device interaction:

- `powershell.exe -NoProfile -ExecutionPolicy Bypass -File android-launcher/fidelity/media-native-tests/Test-Media.ps1`: PASS, 10,322 queue checks. Covers empty/clamped queues, natural completion, manual wrap, repeat-one escape, repeat-all, shuffle traversal for sizes 1–100, and shuffle previous history.
- The same command also runs `PlaylistModelTest`: PASS, 53,413 checks (63,735 combined). Covers named-list isolation, rename/delete cancellation, add/remove/reorder/sort, exact provider/recording identities, round trips, unavailable-item resolution, clamped settings, no-autoplay model restoration, exhaustive byte truncation, invalid versions/counts and repeated randomized reorder persistence. This is host-model evidence; it does not simulate Android service lifecycle or prove device audio behavior.
- Focused `javac -encoding UTF-8 -source 8 -target 8 -classpath <Android SDK>/platforms/android-35/android.jar -sourcepath android-launcher/native-shell/src/main/java -d <temporary-output> <media-package Java files>`: PASS. Compatibility deprecation warnings are expected for the API 26 code paths and legacy immersive flags. This also resolves the referenced shared original-resource helpers, without modifying them.

Device validation remains required: grant/deny/revoke each media permission;
seed audio with known metadata/art and verify real playback plus seek, shuffle,
repeat, notification, screen-off, focus interruption and unplug; save/play a
short recording and test leaving while recording; open rotated/large images and
real/unsupported videos; check API 26/32/33/35 foreground-service behavior. Do
not start a microphone test without an explicit user Record action.
Playlist-specific device checks remain with the integrating parent: create two
named lists, edit/order each independently, cancel/confirm both deletion kinds,
Play a selected playlist through the existing notification/session, revoke or
remove a track, kill/reopen the process, and verify that the queue/settings return
stopped with no service/foreground notification until an explicit Play. No root
Gradle build, device control, real audio playback or recording was performed by
the media implementation sub-agent.
