# Private AMR recorder

From the repository root with JDK 17 and Android SDK platform 35, run

~~~powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File android-launcher/fidelity/voice-recorder-tests/Test-VoiceRecorder.ps1
~~~

The API check uses the production recorder. The host checks substitute
Android media and worker classes. They exercise explicit capture, callbacks,
metering, limits, failures, cancellation, stale events and cache cleanup.

The Android VoiceMessageDeviceTest runner uses generated audio and a
synthetic recorder to test the message controller. VoiceCodecChecks uses
MediaCodec without playback or microphone access. Its fallback tests a
known AMR clip if the emulator advertises no encoder. Live MediaRecorder
behavior and OEM permission dialogs require separate testing.

See [the workflow](../mms-native.md) and [frame checks](../voice-clip-tests/README.md).
