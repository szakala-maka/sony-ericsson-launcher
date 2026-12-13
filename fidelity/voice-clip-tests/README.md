# MMS voice clip host checks

From `android-launcher`, run `python fidelity/voice-clip-tests/run.py` with the project JDK on PATH and Android SDK platform 35 under `ANDROID_HOME` or `ANDROID_SDK_ROOT`.

The runner compiles the production classes against API 35, then uses the stock template suite's asset reader stub on the host JVM. It checks all eight AMR-NB speech modes, malformed and oversized recordings, replacement budgets, draft copies, both factory templates and local MMS PDU round trips. It never records, plays or sends audio.

The recorder input accepts complete good-quality speech frames only. Each frame adds 20 ms. The slide has a one-second minimum. Capacity counts MMS payload bytes, with encoded PDU size checked separately by the existing sender.
