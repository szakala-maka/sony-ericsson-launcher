# Offline song identification host checks

From `android-launcher`, run `python fidelity/song-print-tests/run.py` with a JDK supporting
`javac --release 8` and FFmpeg on PATH. Add `--synthetic-only` to skip the bundled
Wonderful alarm. The runner compiles the production class in a temporary directory
and pipes the decoded alarm through memory. It saves no PCM or fingerprints.

## Integration

- Supply signed 16-bit mono PCM sampled at 8,000 Hz. `encode` accepts 24,000 through
  1,440,000 samples. Use 48,000 samples for a normal query. `match` accepts queries
  from 24,000 through 48,000 samples and 1 through 128 references.
- Treat the returned bytes as opaque. Version 1 prints occupy 747 through 45,003 bytes.
  A six-second query occupies 1,499 bytes. `valid` checks the format, bounds, CRC32,
  peak structure and changing musical content. The CRC detects accidental corruption.
- Run off the UI thread. `encode` throws `IllegalArgumentException` on unusable input
  or interruption. `match` returns the winning list index or `-1` for invalid input
  (including any malformed reference), insufficient evidence, ambiguity or interruption.
  Both preserve interrupt status.

## Method and coverage

A Hann-windowed 512-point FFT every 32 ms yields up to eight local spectral peaks
between 78 and 3,500 Hz. Peaks shared across two recordings vote for time offsets.
Matching uses the cosine similarity of the peak maps after subtracting the mean
presence of each frequency over time. The shorter clip supplies the search window.
Offsets require about three seconds of overlap. The best track needs a score of
at least 0.43 and a lead of at least 0.08 over the runner-up.

The tests use twelve generated polyphonic tracks sharing a key, tempo and instruments,
thirty unseen queries and the optional stock alarm. They check arbitrary offsets,
three-second references, reduced gain, filtering, echo, DC offset, additive noise,
missing tracks, weak overlap, reversed audio, close alternatives, corruption,
silence, steady tones, stationary noise, interruption and size limits. The largest
search places the target last after 127 copies of a different 180-second print.

The score thresholds are heuristic. Playback speed and pitch must stay close to
the indexed recording. Sparse or sustained passages can be rejected. Shared musical
passages can be ambiguous. Host timings and digitally degraded clips do not establish
Android performance or recognition accuracy through a physical microphone.
