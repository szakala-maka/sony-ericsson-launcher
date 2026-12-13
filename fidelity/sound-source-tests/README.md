# SoundSource host checks

From the repository root, run `python android-launcher/fidelity/sound-source-tests/test_sound_source.py`
with Python 3, JDK 17 on PATH and ANDROID_HOME or ANDROID_SDK_ROOT set to an SDK with platform 35.

The runner compiles the production reader and storage adapters with Java 8 compatibility
and warnings as errors. It then puts small Android and AndroidFiles doubles first on the
test JVM classpath. The checks use the production file type rules, SAF identity parsing,
version comparison, range validation and descriptor ownership code.

The host simulates open flags and seekability. It checks refusal when legacy fdinfo is
unavailable. Successful API 26–29 fdinfo reads, live provider grants, kernel path checks
and MediaPlayer codec support need Android verification.
