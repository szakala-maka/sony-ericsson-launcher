# K770 Cyber-shot portrait view

Run from the repository root with Python 3, JDK 17 and Android SDK platform 35.

```powershell
.venv/Scripts/python.exe android-launcher/fidelity/camera-view-tests/check.py
```

An optional `--sheet artifacts/android-launcher/release-0.31.0/cam-view.png`
writes eight private host-rendered examples to an existing directory. The green
field simulates a preview. The sheet excludes the caller's status strip and
the shared softkey renderer.

## Evidence

The source is `native-shell/src/main/assets/sony` under the Android launcher.
The bank manifest records the MAIN offsets and SHA-256 digests of the original
records. The test checks all 23 used records against that manifest. The shapes
and printed text below are visible in decoded pixels. Assigning them to states
in this view is an interpretation of that artwork.

| Bank IDs | Visible content |
| --- | --- |
| 60420, 60418 | Silver camera and Cyber-shot wordmark |
| 60372, 60364 | Still camera and filmstrip |
| 60347, 60349 | White corner frames at 34 and 20 pixels |
| 60416, 60407, 60412 | VGA, 1 MP and 3 MP badges |
| 60339, 60341, 60425 | Crossed flash, flash and self-timer |
| 60429–60432 | Sun, cloud, fluorescent tube and bulb |
| 58895, 60428 | Microphone and crossed microphone |
| 60435, 60336, 58884, 58885 | Magnifier and sun readouts, left and right arrows |
| 60355 | 38-pixel selection outline |

`NativeArtwork` supplies the original regular and bold Sans-Serif Europe fonts
and its usual LCD icon channel order. This makes the selection outline cyan.
The original English language file under `fs/tpa/preset/system/language` gives
the following evidence.

- Slot 650 describes a green dot and frame after focus lock. The supplied
  capability only identifies AF support, so both finder frames stay white.
- Slots 7324, 7341 and 7353 identify left/right brightness, horizontal
  up/down mode switching and volume-key zoom. The portrait controller also
  accepts 7 and 9 for zoom. These hints disappear during recording and countdown.
- The active phone language provides On and Off via slots 2244 and 2242,
  and Please wait via 774 when the caller provides no splash message.

## Adaptation and limits

The FS layout's zoom font entry is under `ImageViewer`. It does not specify
finder geometry. No reference camera LCD frame was available for alignment.
The portrait arrangement, font sizes, translucent backing, grid, countdown,
red REC indicator, Main and Front abbreviations and six-row menu are inferred.
The numeric row markers show position. Input and all menu strings belong to
the parent. The size badge identifies the selected cap. The lower readout
shows actual stream dimensions when known. Exposure shows compensation steps
because the step size in EV is absent from the view contract.

The check compiles the real view and dependencies with `javac --release 8`
against API 35. A second compilation uses the host canvas from
`now-playing-tests/host`, the production camera config, original icon and LNG
decoders, and Sony fonts. It checks untouched preview and chrome pixels,
original icon pixels, timer, grid, zoom, exposure, recording time, both mic
states, fallback messages, wrapped and scrolled options, and softkey arguments.
Host font metrics and wrapping approximate Android. The checks do not exercise
camera hardware, Android compositing, microphone capture or physical handset
pixel fidelity.
