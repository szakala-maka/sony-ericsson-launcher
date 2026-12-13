# Camera2 session checks

Run from the repository root with JDK 17 and Android SDK platform 35.

~~~powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File android-launcher/fidelity/camera-session-tests/Test-CameraSession.ps1
~~~

The script compiles CameraSession with the production controls, configuration,
JPEG store and movie recorder against API 35. A small host Size implementation
allows Java checks for stream selection, orientation, focus and control modes.

On Android, the CameraDeviceTest instrumentation runner uses a fake camera
host to test the finder, controls, timer, pause, recovery, microphone opt-in
and attachment review. It also invokes MovieEncoderChecks on a worker.
The separate PictureMessageDeviceTest intercepts camera launches and feeds
private JPEG fixtures into the composer. Neither runner grants permissions
or opens a camera. See the [imaging guide](../imaging-native.md).

Physical stream combinations, driver callbacks, autofocus convergence,
preview orientation, capture quality and device-specific keys require
separate testing. A listed video stream can be rejected by the encoder.
