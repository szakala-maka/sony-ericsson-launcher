# Music playback and local TrackID

## Music player

The player now asks Android for a thumbnail on Android 10 and newer. It only reads embedded artwork directly from files with a known size of 8 MiB or less. If the cover is unavailable, the song can play without it. Updates to the media session and notification are handled separately from playback. Long tags and saved queue sizes are limited to reduce memory use.

If a song is missing, refresh the library or remove it from the playlist. These changes address possible causes of a crash after pressing **Play** on Android music. The exact exception on the reported phone is still unknown.

## TrackID

Open **Entertainment > TrackID™**. Press **Down** for local options. To try it without granting access to music or the microphone, select **Try example**. TrackID decodes a bundled Sony alarm and compares a six-second excerpt with its fingerprint. **Play** opens the music player.

![Local TrackID walkthrough on Android with sample tracks and an injected recording](https://raw.githubusercontent.com/szakala-maka/sony-ericsson-launcher/v0.42.0-shell-preview/docs/trackid-0.42.0.gif)

## Choose music

1. Open **Down > Music library** and allow music access. If Android asks for permission, return to that option after approval.
2. Use **Up/Down** to browse. Type digits for a title or artist, for example **966** for Wonderful. **C** removes a digit.
3. Press **Centre** to mark a track. The `*` key marks a group of results, up to 128 songs total. Press it again to unmark the group.
4. Choose **Save**, review the number selected and press the left **Yes** softkey. Keep TrackID open while it scans. Previously indexed, unchanged music can be reused.

Tracks left unmarked or skipped are removed from the updated index. If the whole scan fails the previous library stays available. To refresh after replacing or moving a file, reopen Music library and save your selection again.

## Identify a song

- On the TrackID screen press **Start**, review the prompt and choose **Start** again. If Android asks for microphone access, repeat after granting it. Listening lasts up to six seconds. **Cancel**, Back or a focus interruption stops capture.
- To use a clip instead, choose **Down > Identify file**. Pick a local audio file in Android Files. TrackID uses the first six seconds it can decode.
- A match shows the title, artist and album. Press **Play** to listen, or **Back** for options. **History** remembers up to 20 distinct matching songs, newest first. **Clear history** keeps the library. **Clear library** removes both the fingerprints and history. Neither command deletes music files.

## Scope and privacy

This is an offline adaptation of TrackID. Recognition covers marked tracks only, with up to the first three minutes of each. The picker lists up to 4,096 tracks Android classifies as music. Use a clear passage of at least three seconds at the original speed and pitch. A remix, similar recordings or room noise can produce a miss or a wrong result.

Fingerprints and track details stay in private launcher storage. Samples are discarded after analysis. The launcher sends no audio to a recognition service. File providers and codec support vary by device. This preview adds no Android permissions.

The walkthrough uses an isolated Android 16 emulator, real AAC decoding and injected audio. It does not measure microphone accuracy or acoustic performance on Qin hardware.
