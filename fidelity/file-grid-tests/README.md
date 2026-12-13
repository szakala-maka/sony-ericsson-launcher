# File grid checks

From the Android launcher root, run `python -B fidelity/file-grid-tests/check.py` with JDK 17. Add `--api35` to compile the production renderer against the Android 35 SDK. In the research checkout, run the following from the repository root to include the original captures.

```powershell
python -B android-launcher/fidelity/file-grid-tests/check.py --api35 --captures artifacts/native-offline-exhaustive/files-final-b
```

The host test runs PictureCanvas, PictureBrowser and PictureMotion with a recording Canvas and a synthetic session. It checks both page sizes, the last partial page, the old overload, focus animation, frozen draws, column changes, storage, mark membership and missing thumbnails. Compiler output stays in the system temporary directory.

The capture run matched 2,676 selection pixels, 7,748 opaque icon samples (within one per channel) and six thumbnail bounding boxes. The opaque comparisons use the packaged bank records with alpha at least 250 and the launcher's red/blue swap.

- Steps 059 and 065 show the 176×144 image scaled to 39×32 and 66×54. The portrait spans 24×32 and 40×54. The frame starts at (3,101) or (3,108) and measures 45×35 or 75×57, plus a one-pixel grey shadow.
- Steps 093 and 099 show the second cell selected. The test checks both filmstrips and excludes their painted pixels when measuring the third thumbnail.
- Steps 113 and 115 show folder 59975 at (5,103) and (20,121), without a file storage glyph.
- Steps 031 and 034 show empty and checked boxes on regular files in the three-column view. They also locate the second and third selection rows.

The five-column row pitch follows the measured frame height. Checkbox placement in that view, moving the filmstrip left while marking, and the card and fallback mappings are inferred. The host checks don't measure Android text rasterization, decoder output or live device timing.
