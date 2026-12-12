# K770 menu motion

![Launcher LCD samples](../docs/motion-0.12.0.gif)

These are Android LCD frames at controlled time offsets. The sequence shows the grid, a focus change and pulse, the Settings tabs, Messaging and Write new. Pauses between examples are shortened.

## What moved on the K770

The reference was the running K770 firmware in the project's offline emulator with the Vanilla Glow theme. The study sampled consecutive 240 by 320 LCD frames after physical key events, including a 5.5 second hold. It used the five-byte compatibility image, a synthetic SIM and Flight mode. The source images stayed unchanged. Guest scheduling, key delivery and frame readback all contribute to wall time. Intervals below are relative to visible motion. They are estimates.

| Screen | Reference observations | Launcher behavior |
| --- | --- | --- |
| Main menu | Corner frame appears early. Icons become opaque quickly and spread outward over about 340 ms. | Original normal and selected icon records approach the recovered WFX slots. The title and softkeys remain stationary. |
| Left and right | Corner frame travels about 75 pixels in 165 to 190 ms. The two icon variants change size and opacity. | The frame travels for 165 ms. The icon mix lasts 180 ms. Repeated input redirects travel immediately. |
| Held selection | The corner width contracts from 91 to about 61 pixels. Consecutive contractions began near 1.41, 2.99 and 4.58 seconds in one hold. | After the first delay a 340 ms pulse repeats every 1.58 seconds. The selected icon shrinks less than the corners. |
| General and Messaging | Labels enter from above, in order. Neighboring tab icons appear in succession. | A 50 ms row stagger with a short rise and fade. A direction press interrupts the cascade. |
| Display | Header changes before the body arrives from the right. Focus moves while label colors update. | The list slides and fades over 260 ms. Reverse travel is inferred. Shared lists and radio rows reuse the moving highlight. |
| Write new | Popup frame and items appear together. The line underneath appears later at y213 and settles at y226. Moving down shifts the highlight about 31 pixels while the labels stay put. | A delayed divider moves and fades in. Popup and More lists interpolate the highlight separately from the rows. |

## Boundaries and verification

MenuMotion samples monotonic Android uptime while the launcher is active. Only drawing is interpolated. No key event, selection, call, message or underlying app action waits on an animation. Disabling Android animators suppresses these decorative effects. Aperture uses its own original Flash desktop renderer. The controls do not change playback of theme movies or GIFs.

The curves, first pulse delay, reverse slide, and reuse on related lists are reconstructions. The phone's original drawing scheduler, all other app transitions and physical device frame pacing remain unverified.

Run `fidelity/native-tabs/Test-NativeTabs.ps1` for the motion model and original tab geometry checks. With both Android APKs installed, run the launcher instrumentation `dev.k770.launcher.test/dev.k770.nativeui.display.DisplayDeviceTest` on a test AVD with the default theme. MotionDeviceChecks samples the real compositor at explicit offsets, compares final pixels to the stationary render, checks a second pulse, exercises rapid refocus and exports LCD frames under the private display-checks directory. A separate live View draw verifies Android animator gating. The offsets are reproducible inputs. These checks do not measure frame rate.

The host suite passed 188 motion and 88 tab checks. In the API 36 samples, the rightward frame traveled from x75 to x150. At maximum contraction its bounds were [165,122,226,169) compared with [165,123,226,169) on the original. The second sample 1,580 ms later was identical to the first Android pulse.
