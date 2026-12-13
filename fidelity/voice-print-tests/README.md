# Offline voice command host checks

From `android-launcher`, run `python fidelity/voice-print-tests/run.py` with the project JDK on PATH. The runner compiles the production matcher with `javac --release 8 -Xlint:all -Werror` and runs it with assertions enabled. It generates PCM in memory and removes its temporary class directory on exit.

The suite covers six synthetic vowel sequences with changes in pitch, timing, level, noise and padding. It also checks a higher-pitched repeat with DC offset, one changed vowel, missing and nearly identical candidates, damaged encodings, unusable recordings, 50 stationary noise samples, the four-second recording limit and the 32-template limit.

## Integration notes

- Pass signed 16-bit mono samples at 16 kHz. A recording needs at least 2,480 samples and at most 64,000. The matcher also requires enough active, changing sound. Handle `IllegalArgumentException` by requesting another recording.
- Keep the returned bytes opaque. Version 1 stores 18 centered log-mel bands and relative level every 10 ms, with a 25 ms analysis window. The maximum size is 7,569 bytes. No PCM samples are serialized.
- Use `same` to check a repeat. Supply one template per candidate to `match`. Invalid entries, weak matches and close alternatives all produce `-1`. Run analysis and matching off the UI thread.
- The thresholds are heuristics checked on generated sounds. Real speech, microphones and room noise remain untested. Short, steady or whispered commands may be rejected. Similar-sounding words can be confused.


## Optional synthetic speech comparison

Run `powershell.exe -NoProfile -ExecutionPolicy Bypass -File android-launcher/fidelity/voice-print-tests/Test-SyntheticSpeech.ps1`
in Windows PowerShell with a JDK and the David and Zira English desktop voices.
Each synthesizer supplies six templates at normal speed. The check queries
each template and six unseen phrases at rates -1 and +1 using the same
voice. PCM passes in memory. The test makes no microphone, network or
playback requests. Missing voices produce an explicit skip.

The reference run matched 24 of 24 known examples and rejected all 24
unseen ones. This is a fixed synthetic test. Real speakers, accents,
recording conditions and false matches still need evaluation.
