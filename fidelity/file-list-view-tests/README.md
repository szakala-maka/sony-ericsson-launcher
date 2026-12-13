# File manager list checks

Run from the project root with JDK 17. The optional switches use the Android SDK and private local LCD frames.

```powershell
python android-launcher/fidelity/file-list-view-tests/check.py --api35 --captures artifacts/native-offline-exhaustive/files-final-b
```

The host suite compiles the production renderer, file metadata, media classification and icon decoder. A recording canvas checks drawing commands, selection, visible thumbnail requests, a supplied video frame, focused animation, URI marks, scrolling and softkeys. Java AWT measures the bundled original font for these checks. All classes go in the system temporary directory. The API 35 compilation uses the production dependencies in a separate output directory.

## Measurements

The files-final-b compatibility captures have a 240 × 320 LCD. Steps 061/063 show images, 095/097 show videos and 117/119 show a folder. Step 125 supplies music glyphs. Steps 190/196 show empty and marked boxes. The file manager itself leaves the folder unmarked in files-recovery-a step 042.

| LCD feature | List | Thumbnail list |
| --- | --- | --- |
| First row and pitch | y64, 31 px | y64, 64 px |
| Highlight | x15, 200 × 32 | x18, 194 × 58 |
| Label baseline | y + 24 | y + 24, date at y + 46 |
| Label origin | x31 for folders, x58 for files | x66, x97 beside the video glyph |
| Divider from x57 through x174 | y80 + 31 × rows | y97 + 64 × rows |

The optional frame comparison checks 4,262 opaque pixels in 14 original icon placements after the LCD channel swap and RGB565 quantization, plus six divider lines. It does not measure rendered Android text, decode live videos, or establish whole-screen pixel equality. The three-row thumbnail window and seven-row compact window use the available space above the softkeys. Scrolling beyond those windows, checkbox placement on thumbnail rows, unavailable frame fallbacks and storage without an identified volume are Android adaptations. Unknown volumes use the phone glyph, consistent with the grid.
