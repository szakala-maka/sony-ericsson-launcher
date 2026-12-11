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

`SonyPlaybackService` owns an API 26+ audio-focus request, a `MediaSession`,
foreground media playback notification with transport actions, and a dynamic
headphone-disconnection receiver. A HandlerThread owns player calls and source
IO. Audio-focus transient loss pauses/resumes; ducking reduces volume; permanent
loss and unplugging pause. Headset/media keys operate the existing session.
Notification controls explicitly start/promote the foreground service. Paused
sessions keep their queue and controls for up to ten minutes, then release the
engine and foreground notification. Playback is not automatically resurrected
after process death/reboot. Active playback uses a partial wake lock through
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

This is functional native application behavior with original-resource styling.
The media app body geometry, English adaptation/status strings, queue semantics,
and video rectangle have not been qualified against physical K770 media screens.
Exact English labels are resolved from the recovered language when available;
explicit adaptation labels use that same original font. No media-player control
sprites or handset-specific media-layout measurements are asserted as recovered.
Android system permission dialogs, notifications, and hardware video decoding
are platform adaptations. DRM, streaming, equalizer, playlist editing, artwork
editing, recording sharing/export, background microphone capture, and FM tuning
are not implemented. Library refresh is explicit; there is no provider observer.
Gallery access follows the permission scope the OS grants, including limited
photo/video selection compatibility behavior on newer Android versions.

## Validation

Executed without a root build or device interaction:

- `powershell.exe -NoProfile -ExecutionPolicy Bypass -File android-launcher/fidelity/media-native-tests/Test-Media.ps1`: PASS, 10,322 queue checks. Covers empty/clamped queues, natural completion, manual wrap, repeat-one escape, repeat-all, shuffle traversal for sizes 1–100, and shuffle previous history.
- Focused `javac -encoding UTF-8 -source 8 -target 8 -classpath <Android SDK>/platforms/android-35/android.jar -sourcepath android-launcher/native-shell/src/main/java -d <temporary-output> <media-package Java files>`: PASS. Compatibility deprecation warnings are expected for the API 26 code paths and legacy immersive flags. This also resolves the referenced shared original-resource helpers, without modifying them.

Device validation remains required: grant/deny/revoke each media permission;
seed audio with known metadata/art and verify real playback plus seek, shuffle,
repeat, notification, screen-off, focus interruption and unplug; save/play a
short recording and test leaving while recording; open rotated/large images and
real/unsupported videos; check API 26/32/33/35 foreground-service behavior. Do
not start a microphone test without an explicit user Record action.
