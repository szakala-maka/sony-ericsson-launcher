# K770 Demo tour

The original DemoMode_Id entry and the Activity shortcut lead to a Play prompt. A fresh Play starts a private Android player for the bundled 31.713-second clip. Centre, 5 or the left softkey toggles playback. Left and Right seek by five seconds. The right softkey or Back exits. Leaving the player releases its media engine and audio focus. Recreation retains the position without automatically resuming.

The original movie is 320 by 240 MPEG-4 video with stereo AAC. Its SHA-256 is bc6272e0ae805fa95fb6321b648c23afd1778905aa1bd91a97371b44837a499d. The player fits the full image into a 240 by 180 area. The prompt, controls and playback chrome are Android adaptations.

The host demo-native-tests/Test-Demo.ps1 fixture checks the original and packaged file, probes streams and exercises the one-use play request, cancellation, seek bounds, completion and restoration. FFmpeg decoded both streams without errors. ActivityDeviceTest opens and renders the prompt and returns through Running apps. Actual Android decoder operation, audio routing and handset timing remain unverified.
