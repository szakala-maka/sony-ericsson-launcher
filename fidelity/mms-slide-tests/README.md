# MMS slide host checks

From `android-launcher` with the project JDK on PATH, run

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File fidelity/mms-slide-tests/Test-MmsSlides.ps1
```

The runner compiles Java 8 sources in a temporary directory, runs the slide and legacy MMS suites, then removes the directory. The slide suite reads the Good morning and Good night assets, converts UTF-16 captions to UTF-8 in memory and checks the SMIL, JPEG and AMR parts through private storage and send-request encoding. It also checks malformed data, size limits and a hand-built version 1 record. Reading old records leaves them intact. Saving writes version 2.

The slide suite only encodes and decodes bytes. The legacy suite uses a fake transport. Neither uses a device, network or carrier. Host tests do not verify playback or rendering.
