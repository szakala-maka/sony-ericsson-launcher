# Camera movie checks

Run from the repository root with JDK 17 and Android SDK platform 35.

~~~powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File android-launcher/fidelity/camera-movie-tests/Test-CameraMovie.ps1
~~~

The script checks production compilation and uses simulated Android media
and storage classes to exercise recorder setup, audio opt-in, duration and
file-size limits, validation, publication failure and discard.

CameraDeviceTest additionally runs MovieEncoderChecks on the Android
emulator. Generated EGL frames go to the production recorder surface with
audio disabled. A private publisher verifies the AVC track, frame changes,
rotation, duration and cleanup. This bypasses the shared media library.
Camera sensor input, microphone capture, actual limit callbacks and real
MediaStore writes need separate hardware checks.
