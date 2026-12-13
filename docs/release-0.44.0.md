# Faster startup for the K770 launcher

Press **Centre** while the launcher is starting and the main menu opens as soon as the Sony screen is ready. You only need to press it once.

The local build now prepares the factory artwork and the resource lookup index. The launcher can open any standby frame directly. It keeps all 51 original animation frames, the same 50 ms timing for zero-delay frames, and the original theme, fonts, language and icon files. Personal themes still use their own images.

## Cold starts on Android 16

| Measured interval | v0.43.0 median | v0.44.0 median |
| --- | ---: | ---: |
| Activity creation to first Sony frame | 28.309 s | 9.300 s |
| Centre on standby to main menu | 385 ms | 369 ms |

Across three fresh processes per build, the median wait for the first Sony frame fell by 67%. These measurements cover an instrumented emulator on one workstation. They exclude Android process creation and physical screen latency. Phone performance will vary.

The APK grew by about 1.2 MiB. The two generated files are derived from the bundled originals. The signing certificate and Android permissions match v0.43.0.

## Trying music from Android storage

Open **Music player**, press **Allow** to grant music access, then choose **Tracks**, highlight a song and press **Play**. For a single folder you can also use **File manager > Choose folder** and open the song there. File manager playback stops when you leave that screen.

This preview includes the earlier Android playback fixes. The storage test uses an app-owned MediaStore MP3 with embedded artwork. The specific crash reported on a personal track still needs a handset trace for confirmation.
