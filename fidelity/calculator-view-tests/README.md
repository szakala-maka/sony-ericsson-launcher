# Calculator LCD evidence

Run from the repository root with a JDK and Python 3.

```powershell
python android-launcher/fidelity/calculator-view-tests/check.py
python android-launcher/fidelity/calculator-view-tests/check.py --captures artifacts/native-offline-exhaustive/utilities-live --api35
```

The first command runs the production view on a host canvas with the packaged Sony fonts, theme and original bank decoder. It checks display strings, face, alignment, baselines, clip restoration, status preservation and shared chrome calls. The second adds local reference comparisons and separately compiles the production view against the Android 35 SDK. Neither command needs Gradle or a device.

## Capture findings

- Steps 007–039 and 103–106 supply 33 unobscured calculator frames. The check excludes the More overlays at 009 and 013 and error dialogs at 027 and 039. Steps 107 and 108 leave the calculator.
- Bank 58820 is the full 240 × 42 strip at (0, 248). Bank 58821 is the 28 × 30 selection tile at (4 + 34 × index, 254). Bank 58822 overlays all seven symbols at (4, 254). Steps 026, 037, 007, 011, 104, 020 and 008 show the selections in order.
- Steps 030 and 033 anchor nine digits at 16 px pitch. The three regular 30 px lines end at x=225 with baselines 168, 201 and 234. Memory in 010–012 fits the original bold 20 px face at (23, 99). Binary operators have a space before a following operand. Unary minus, fractions and percentages stay attached.
- The one-pixel black divider covers x=23 through 225 at y=205. The paper outline, offset edge and translucent interior use fitted alpha values from the original background and capture samples.

All 33 host comparisons passed. After icon channel conversion and LCD RGB565 expansion, all 9,026 pixels with a fully opaque top bank layer matched per frame. The worst mean absolute error across the entire strip was 0.270 per RGB channel on a 0–255 scale. The check also compares the outline, a text-free band of paper, the divider and the bounds of all four text rows.

Java2D and Android can rasterize text and blend translucent edges differently. The text test allows up to three pixels of horizontal and two pixels of vertical variation at the leading edges. Shared title and softkey drawing is checked at the call boundary. This test does not exercise Android rendering, controller transitions, options or dialogs.
