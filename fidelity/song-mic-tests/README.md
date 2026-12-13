# TrackID microphone host checks

Run from the repository root with JDK 17 and Android SDK platform 35 in `ANDROID_HOME`.

~~~powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File android-launcher/fidelity/song-mic-tests/Test-SongMic.ps1
~~~

The script compiles SongMic against API 35 with Java 8 compatibility, then runs
the compiled class with a synthetic recorder and the activity, keyguard and
main queue doubles from the command microphone tests. No device or microphone
is used.

Checks cover foreground restrictions, read and setup errors, signed peaks,
partial reads, rate conversion, cancellation, queued results and PCM wiping.
The six-second deadline runs with a stalled read and paused main queue.
At the deadline SongMic returns the samples received so far, up to 48,000
mono samples at 8 kHz. Empty input and recording errors fail.

The owner starts and cancels on the main thread, cancels on interruptions
and clears successful PCM after recognition. Hardware capture quality and
Android lifecycle integration require separate verification.
