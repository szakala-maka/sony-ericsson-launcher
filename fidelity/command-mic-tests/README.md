# Command microphone host checks

Run from the repository root with JDK 17 and Android SDK platform 35 in `ANDROID_HOME`.

~~~powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File android-launcher/fidelity/command-mic-tests/Test-CommandMic.ps1
~~~

The script compiles the production class against API 35 with Java 8 compatibility.
It runs that bytecode on the host with synthetic Android classes and PCM.
The deadline check blocks both audio reads and main-queue processing for four
seconds. Other checks cover the microphone guards, manual finish, partial reads,
peak and sample limits, recorder failures, replacement and cancellation.

The host cannot verify hardware capture, vendor audio behavior or Android
lifecycle integration. The owner must cancel on pause, focus loss and interruptions.
