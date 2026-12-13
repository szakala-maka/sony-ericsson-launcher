# Native media applications

`dev.k770.nativeui.media.SonyMediaApp(SonyUi)` implements `SonyApp`, with app ID
`media`. It handles the original `menu.ml` entry IDs `MediaPlayer`,
`MediaPlayer_Video`, `SoundRecorder`, `MusicRecognition`, `FMRadio`, `PictureEditor`, and the hidden
`LatestPicture`. These entries stay inside the launcher/native video activity;
there is no Android music/gallery/recorder player redirect.

## Local TrackID

The original MusicRecognition menu entry and TrackID alias route to
the media module. The K770 contributes the title, prompts and artwork.
The intro, sampling arrangement and result page are reconstructions.
Song selection, file recognition and history are Android adaptations.
See [firmware evidence](track-id-label-tests/README.md).

The worker decodes local files to signed mono PCM at 8 kHz. A fingerprint
keeps spectral peaks from overlapping frames. Matching compares offsets,
rejects poor scores and close competitors and rechecks the winning media
identity. A metadata check can miss replacements that preserve the ID,
size, modification time and all compared tags. Clear the library and
index again if a track was replaced in place. The microphone uses a
six-second deadline. Samples stay in memory. Catalog scans depend on
Android codecs and provider response times. A provider call can outlast
cancellation, in which case a stale callback cannot reopen the panel.

The example uses a shifted excerpt of the bundled Wonderful alarm.
Recognition does not use a remote song catalog. See [controls and limits](../docs/release-0.42.0.md)
and [matcher checks](song-print-tests/README.md).

## Implemented behavior

**Music player** opens with **Now playing** selected. The recovered root order is
Sony Ericsson, Now playing, Artists, Tracks and Playlists. The Sony Ericsson row
opens three packaged tracks locally in place of the old online service. The
root right softkey offers Android library access or a refresh. The app reads
MediaStore audio on an IO executor, sorts by title and adds Wonderful alarm.
Artists leads to albums and then tracks. All includes every item at that level.

The stopped player shows a title, elapsed time, track number, progress and
mode icons. It uses the original background even when embedded art is absent.
Provider titles, artists and albums are limited to 512 UTF-16 units. Large
queue bookmarks shorten the display hints further to fit a 1.5 MiB budget
for their modified UTF-8 bytes. The exact URI stays intact. The player
refreshes tags when it opens a track. The service handles failures from
optional notification and media-session updates independently of playback.

On API 29+ the artwork worker requests a 160-pixel Android thumbnail for
MediaStore content. The fallback reads embedded art only from descriptors
of known length up to 8 MiB. It samples before decoding the final bitmap.
Unavailable artwork leaves the player usable.

The service owns the queue. Leaving the app keeps active playback running.
Previous restarts a track after three seconds and otherwise selects the previous
item. With shuffle enabled each traversal avoids duplicates. Explicit Next
escapes repeat-one. A restored queue waits for Play.

Under **Playlists**, accept the suggested name or type a replacement with
the keypad. Open Ringtones to mark individual bundled sounds. The right softkey
on the unmarked folder can mark both sounds together. Open a track list and
choose **More > Add to playlist** to append one track. Duplicate references in
one list are ignored. Lists can share the same source. Highlight a saved list and
use More to rename or delete it. Inside a list, More offers Add media, Information,
Sort by Artist or Title, Send, Delete and manual reordering for populated lists.
Delete and C ask for confirmation before removing a reference. No playlist
operation deletes source files. Send uses the Android chooser for library URIs.

`PlaylistModel`, `TrackRef`, and `PlaybackSnapshot` are Android-free models.
Versioned, bounded, private SharedPreferences records persist playlist UUIDs,
names, exact source URIs, order and selected playlist separately from the service
queue, current queue index, position bookmark, shuffle and repeat. Writes run on
the owning IO executor/audio worker and use commit with a visible failure state;
failed playlist edits revert to the last saved model. Names are trimmed,
nonempty, at most 80 UTF-16 code units, and unique without case; there are at most
64 lists and 2,000 tracks per list/queue. For larger libraries Play takes
a contiguous range of 2,000 tracks around the selection. Records have a 4 MiB encoded limit.
Invalid versions, counts, identities, duplicate playlist identities/names or
tracks, truncation and trailing bytes are rejected as whole records. Malformed
saved data displays an error and restores an empty, stopped model.

Only three bundled resource URIs are accepted, for Wonderful alarm, Climb
message and Drops message. The app validates the complete URI against this list.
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

In **Now playing**, Select or the left softkey toggles playback. Left and Right
change tracks. Up and Down seek five seconds. # toggles shuffle and * cycles
repeat off, all and one. The right softkey opens More. Use Settings for Play mode,
Equalizer and Stereo widening. File offers Information, Add to playlist, Send
and Stop. Back steps out of the current view. End and Minimize leave music
running. In Recorder use Select or the left softkey to record or stop.

Play mode toggles Shuffle and Loop independently. Loop alternates On and Off.
The recovered equalizer profiles use integer bar heights between 0 and 16.

| Profile | Five bands from left to right |
| --- | --- |
| Normal | 8, 8, 8, 8, 8 |
| Bass | 13, 8, 8, 8, 11 |
| Voice | 8, 8, 8, 14, 8 |
| Treble boost | 8, 8, 8, 8, 14 |

Manual starts flat when opened from a preset. Left and Right choose a band,
Up and Down change it, Done saves, Back discards. Settings persist locally.
The Android mapping uses one dB per step relative to 8, limited by device
support. Stereo widening requests the optional Virtualizer at half strength
when adjustable. The effects attach only to a started player session and are
released with it. Android 9 and newer also refresh effects on output route
changes. Unsupported effects leave playback available. This mapping does
not establish the frequency response of a physical K770.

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
helpers, and recovered menu icons. The recorder uses
`ENTERTAINMENT_MENU_SOUNDRECORDER_ICN`. The library uses bank records
60669, 60635 and 60636. The stopped player uses 60695, 60471 and 60485.
The EQ panel uses 60465 through 60467. The original stopped frames establish
placement for the five EQ icons. Active progress, pause, playing and album art
placement are estimates. Playlist reordering, Android permissions and sharing
are adaptations. There is no streaming, DRM, recording export or FM tuner.

## Validation

- Run `powershell.exe -NoProfile -ExecutionPolicy Bypass -File android-launcher/fidelity/media-native-tests/Test-Media.ps1` for queue and storage models. The v0.27 run passed 10,329 order checks and 53,423 playlist checks.
- [Library](music-library-tests/check.py), [Now playing](now-playing-tests/README.md), [More](music-more-tests/verify.py), [Equalizer](equalizer-view-tests/Test-EqualizerView.ps1) and [session effects](session-effects-tests/Test-SessionEffects.ps1) have separate host checks. Reference comparisons require the local emulator capture workspace.
- On the isolated AVD, `MusicDeviceTest` uses private preferences and intercepts the playback binding. It tests navigation, settings, playlists and in-memory AAC decoding. It sends no samples to an audio output. After installing both debug APKs on a disposable emulator with playback stopped, run the following command.

```powershell
adb -s <serial> shell am instrument -w dev.k770.launcher.test/dev.k770.nativeui.MusicDeviceTest
```

The runner writes 39 PNGs under the launcher's private `files/display-checks`
directory. For a local firmware comparison use Pillow and
`python now-playing-tests/compare_android.py <frames> <references>` from this
directory. Frames must be unscaled music27 PNGs. References must contain the
original files-recovery-a and files-final-b folders. The report compares 29
screen bodies from y=28 through 289 and reports exact RGB matches and mean
absolute channel differences. This excludes the status and softkey strips.
Android rows, permissions, theme blending and fonts can differ.

- Physical phone testing remains open for library grants and removal, audible playback, EQ and stereo output, focus interruptions, unplugging, notification controls, recording and vendor codecs.
