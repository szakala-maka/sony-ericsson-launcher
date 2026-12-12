# Setup wizard artwork verification

Run `.venv/Scripts/python -B android-launcher/fidelity/setup-art-tests/verify.py`
from the repository root with JDK 17. The test compiles only the artwork, resource
decoders and host doubles into `artifacts/android-launcher/setup-art-study/classes`.
Inputs are the local Sony assets, the original and decoded wizard images in
`artifacts/android-launcher/fidelity-resources/extracted-v3`, and the LCD PNGs
in `artifacts/native-offline-settings-followup/first`.

The five LCDs 070 and 073–076 match MAIN icon bank IDs 62180–62184 in order.
Each 240×24 record is opaque and begins at (0, 2). The first two scanlines
come from the theme's Background_image. These 31,200 header pixels match
exactly using the launcher's default bank channel order and LCD RGB565
conversion.

The three GIFs start at (3, 65). Their 233×110 logical screens include a
transparent right column. Each loops indefinitely with 100 ms frames and a
500 ms final frame. All frame numbers below start at zero.

| Key | Frames | Loop duration | LCD | Closest frame | Differing pixels of 25,630 |
| --- | ---: | ---: | ---: | ---: | ---: |
| Back | 51 | 5,500 ms | 074 | 26 | 1,167 |
| Long back | 71 | 7,500 ms | 075 | 24 | 1,194 |
| C | 51 | 5,500 ms | 076 | 27 | 608 |

The check compares each composed GIF frame with its independent decoded PNG
at both ends of its delay, then checks the loop and page changes. For the LCD
comparison it composites transparent pixels over the theme, converts to
RGB565 and selects the frame with the fewest differing pixels. Maximum
absolute channel error on these three captures is 9 on a 0–255 scale.
The renderer preserves decoded GIF colors. The captures establish a visual
match at individual instants only. The test does not measure handset playback
cadence, Android scheduling or the cause of the residual color differences.

## Android frame comparison

KeypadDeviceChecks in DisplayDeviceTest exports the three rendered art regions
to files/display-checks/setup0.argb, setup1.argb and setup2.argb in the debug
application sandbox. Each sample has 233 by 110 pixels in big-endian ARGB,
at 100 ms intervals. It also checks return to the first frame and restoration
of each tutorial. Copy these files and the keys-*.png exports to one directory.
Run `python android-launcher/fidelity/setup-art-tests/compare_device.py DIRECTORY`
from the project root with Pillow and NumPy.

On the API 36 emulator, all 4,433,990 sampled pixels agreed with independently
decoded frames after theme compositing and the launcher's RGB565 conversion.
The five header strips matched all 31,200 captured LCD pixels. Compared with
the original guest's 074 to 076 LCD artwork, 24,463, 24,436 and 25,022 pixels
matched per 25,630-pixel frame. Maximum channel error was 9. These samples
use deterministic times. The preview GIF joins the three demonstrations in
order at their encoded durations, including the final pauses. GIF palette
reduction and merging identical frames occur only in this documentation copy.
