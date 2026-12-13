# K770 music library and track finder

Run `python android-launcher/fidelity/track-search-label-tests/check.py` from
the repository root with JDK 17 and Android SDK 35 (`ANDROID_HOME` or
`ANDROID_SDK_ROOT`). This compiles the resolver against SonyUi with Java 8
compatibility. The host pass uses the production OriginalLanguage decoder,
switches the same UI between all six packs and checks exact slot selection,
line breaks, blank entries, unknown keys and read errors. It requires no
Gradle build, device, private LCD archive or network.

## What the original LCDs establish

These are 240 × 320 offline compatibility captures in the local archive
`artifacts/native-offline-exhaustive/`. For each `step-NNN.png`, compare
successive `captures[].after_actions` in the same directory's `report.json`
to locate input in `actions[]`. A step can include several key presses.

| Run and steps | Observation |
| --- | --- |
| files-recovery-a 069 | Music player opens on Now playing. The rows are Sony Ericsson, Now playing, Artists, Tracks and Playlists. Open is on the left. |
| 070, 073, 074 | Artists and Unknown artist both show All above the selected item with Open and More. Centre opens Unknown album with Wonderful alarm and Play / More. |
| 075–076 | Right softkey on that album track opens Now playing, Information, Send and Delete. Down then Centre opens Information with OK. |
| 077–079 | From Artists, Down then Centre opens Tracks. Wonderful alarm has Play and More. Back returns to the highlighted Tracks row. The trace never opens More on this particular list. |
| 088–090 | A playlist track has Play and More. The menu offers Now playing, Add media, Information, Sort by, Send and Delete. Sort by offers Artist and Title. |
| 106–108 | Left softkey on Now playing opens Wonderful alarm stopped at 00:00 with Play and More. Right softkey opens Settings, File and a dimmed Minimize. |
| files-final-b 166–169 | Centre then right softkey from Now playing reaches the same menu. File includes Information. Settings includes Play mode, Equalizer and Stereo widening. |

## Finding tracks and playback keys

The local K770i guide contents in
`research/offline-sms-counter-source/manual-sms-pages.json` (page 4) point
to Music and video players on printed page 42. The saved guide excerpts
do not include that chapter. Page 19 in the adjacent `manual-pages.json`
describes multitap and T9 in text entry. It gives no music-list shortcut.
Neither these excerpts nor the inspected LCD sequences establish a Find
command, typing to jump to a track, a numeric matching algorithm, timing,
or a result screen. Treat those as launcher choices.

The [launcher playback keys](../../docs/release-0.27.0.md) agree with
`SonyMediaApp` in Now playing. Centre or left softkey starts or toggles
playback, Left and Right select previous and next, Up and Down seek forward
and back five seconds, # toggles shuffle and * cycles repeat. The stopped
LCDs establish Play and More. They leave active playback and held-key
behavior unverified. LNG 6056 describes channel and collection playback
in the Radio DJ group. It cannot establish local player controls.

## Wording and gaps

`TrackSearchLabels.text(ui, english)` reads the current phone language on
each call. These are decimal resource IDs from the bundled en, ar, az, ru,
tr and uk packs under `sony/fs/tpa/preset/system/language/`. The MediaPlayer
entry in `menu.ml` uses MENU_MEDIAPLAYER_TXT, linked to 3635 in
`sony/linked/menu-links.json`.

| Use | Exact English keys and slots |
| --- | --- |
| Music | Music player 3635, Tracks 4234, Artist 4101, Album 4096, All 4099, Play 4194, Information 4154, Add to playlist 1065 |
| Commands | More 2232, Back 2976, OK 2243, Cancel 2166, Select 2270, Edit 2196, Done 2194, Please wait 2250 |
| Reused wording | Find 530 (calendar), Search 2072 (radio), No matches 2558 (contacts), Clear 8362 (chat), Results 6863 (training) |

The reused strings establish Sony wording only. Find 530 uses Ukrainian
Знайти, keeping it distinct from Search (Пошук). Edit 2196 is the short
softkey form. Play 4194 gives Turkish Dinlet for audio. No matches 2558
retains three Ukrainian lines. Slot 8688 would mention contacts explicitly.

The 8,898 English resources contain neither **Search tracks** nor
**Search results**, even after whitespace normalization. Both keys pass
through in English. Azerbaijani 1065 holds one space, so Add to playlist
also falls back to English there. The resolver preserves every other
nonblank selected value verbatim.
