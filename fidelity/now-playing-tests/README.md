# Now playing fidelity

From the repository root with JDK 17, Python 3 and the Android 35 SDK available, run

```powershell
.venv/Scripts/python android-launcher/fidelity/now-playing-tests/check.py --lcd
```

Omit `--lcd` on checkouts without local firmware captures. The first compilation
uses the real Android API, SonyUi and MusicLabels. The second runs the same view
and MusicLabels with host graphics and language stubs, the production icon
decoder, the packaged bank and the original Sony bold typeface. Tests use a
temporary directory and do not start playback or a device.

The LCD pass compares all 62,880 pixels of the player body (x 0–239, y 28–289)
after RGB565 conversion. It requires over 97% exact pixels and mean absolute
error below 1 per RGB channel. The host checks fully opaque pixels of the
equalizer, stop, loop and shuffle icons individually. The caller owns the status
row and shared chrome draws the softkey strip. The test checks the requested
softkey strings and excludes both strips from the pixel metric.

## Original evidence

The PNGs under `artifacts/native-offline-exhaustive` are read only in the test.
They come from the offline compatibility runtime. They do not establish physical
handset fidelity or measure the Android text rasterizer.

| Directory | Steps | Observed state | Equalizer bank ID |
| --- | --- | --- | --- |
| files-recovery-a | 107, 118, 134, 139 | Normal, including stereo widening on at 139 | 60691 |
| files-recovery-a | 113 | Normal, Loop and Shuffle | 60691 |
| files-recovery-a | 122 | Bass | 60688 |
| files-recovery-a | 129 | Manual | 60689 |
| files-final-b | 176 | Voice, selected in 175 | 60693 |
| files-final-b | 179 | Treble boost, selected in 178 | 60692 |

Panel 60695 supplies the previous and next arrows. Strip 60471 starts at y 259,
overlapping the panel by one row. Its transparent center exposes the progress
fill. The stopped captures show the title at baseline 158, the queue position
and elapsed time at baseline 259, a white empty bar and stop icon 60485. Step
108 follows a right softkey press on 107 and opens More.

## Additional cases

The host exercises a wide cover, long title, real artist and album, repeat one,
half progress, a paused track with an error and large queue, preparation, and an
empty queue. Positions and durations are milliseconds. Elapsed time is shown
numerically and duration determines the progress fraction. Cover and metadata
placement, progress color, active and paused indications, loading, errors and
the empty state are implementation choices without matching original frames.
A stopped position of zero and a pause at zero share the stop indicator because
the draw arguments do not distinguish those states.
