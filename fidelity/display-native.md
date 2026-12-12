# K770 Display

The seven named Display entries are handled by SonyDisplayApp, SonyIdleApp and SonySettingsApp. Original menu order and tab focus remain in NativeNavigation. The second row shows the focused setting where available. Hardware Back is independent from RSK.

## Preview and settings artwork in v0.11.0

Left and Right cycle through six samples. Press 0 to hide controls. In full screen the softkeys, Centre and Back restore controls. The normal preview still requires Set to commit, and Back cancels. Restoring a saved activity returns to the list. The samples share the launcher's standby, menu, tab and SMS renderers. They use independent navigation and a temporary editor containing "Sony Ericsson". The editor has no address, message store or send operation. Drawing restores the installed artwork in a finally block and uses a separate popup cache. This six-screen browser is a launcher feature.

Original Display captures 011 and 021 show a seven-pixel scrollbar thumb at x232 and y97 through 255. Its track leaves the underlying artwork visible. Other list lengths use proportional sizing. The thumb follows Scrollbar_slider, which produces a lighter result for Clarity than the retained frame after switching themes. Tab headings now read Tab_text independently of Title_text. Themes uses the small title backing when present.

Brightness follows original settings/third 030. The bars begin at x26 with pitch 38, use Volume_staples inside the measured one-pixel borders, and rise by 19 pixels each. The dimmed opacity below maximum brightness is inferred. The API 36 test changes the draft and backs out without writing Android brightness.

API 36 DisplayDeviceTest passed 593 checks, including a gzip repack of Clarity that was applied through an isolated wallpaper callback and reloaded. In the 240 by 320 LCD export, the five maximum-brightness bar rectangles at x26 + 38i, y247 - 19i, width 36 and bottom 266 matched all 10,260 pixels of frame 030. The panel from y64 through 170 matched 25,458 of 25,680. The scrollbar rectangle [232,97,239,256) matched 1,113 of 1,113 pixels for VanillaGlow against frame 011 and 0 of 1,113 for Clarity against frame 021. The Clarity slider is white in the descriptor and grey in this original frame. These counts apply to the stated regions only.

## Feedback and clock in v0.10.0

The launcher uses Softkey_text_left_pressed and Softkey_text_right_pressed while a mapped physical softkey is down. Clarity and Grid line also provide original pressed strips. A canceled Menu release clears the visual without activating an action. Pause and loss of focus clear the state too. The four bundled themes were exercised with Menu down and canceled release on API 36. Physical handset button latency remains unmeasured.

The silent ringer indicator uses 61091 at (32,2), confirmed against the original Time frame. It appears for Android silent mode when there is room beside the signal indicator. Android vibration mode is distinct. Brightness now uses the original Input_small_image panel. The clock-size preview follows [Time and date](settings-native.md).

## Imported color themes

The Activity menu uses the Home_screen image, tab, highlight, text and scrollbar bindings. Explicit solid colors can supply missing Activity, popup title, input, status bar, softkey and title artwork. A desktop color takes precedence over a generic navigation background if no desktop image is present. DisplayDeviceTest builds a small color-only THM in memory, reopens it after applying and checks that the existing framed picture is preserved without a system wallpaper request. Custom Flash scripts, unknown theme properties and arbitrary handset-specific layouts remain unsupported.

## Evidence and controls

The retained original captures under native-offline-settings/third include 011, 012, 019, 020, 022 and 030. They show the focused Wallpaper summary, Picture / From theme / Application / None, the factory theme list, Clarity applied and a five-bar brightness screen. Files-deep-a 185 through 190 show the current picture and restoration. The factory store shortcut has been replaced by local Browse. Under Wallpaper, Application opens Android live wallpaper controls. Picture uses the grid layout from the idle picker. Imported stills retain their original file in private storage and are sampled for the LCD and Android. The animated GIF decoder retains source frame delays with a 50 ms fallback for zero.

The four Themes icons matched the opaque pixels of original capture 019 after the existing LCD color conversion.

| Asset | Bank ID | Position | Exact opaque pixels |
| --- | ---: | --- | ---: |
| Globe | 58934 | 4,68 | 188 |
| Palette | 59942 | 4,99 | 272 |
| Phone | 59952 | 31,99 | 318 |
| Heading | 60012 | 68,35 | 363 |

## Theme format and persistence

- OriginalTheme.forDisplay validates the TAR and parses the Sony_Ericsson_theme descriptor. The exact factory Aperture descriptor contains a stray CA byte at offset 160. Only its known SHA-256 allows the single-byte space correction in memory. OriginalTheme.read retains strict decoding.
- ThemeSkin prepares bounded image bindings, color values, desktop and standby artwork before a choice can be saved. Source files stay intact. The flash renderer recognizes the two original standby movies and the external factory Aperture desktop. Unrecognized Flash programs do not execute. See the SWF recovery report for approximate timing, color phases and random sequences.
- Files use SHA-256 names under private storage. A preview, canceled picker or restored activity does not apply anything. The user can delete inactive imports. A theme without standby artwork retains the previous wallpaper and protects its source. Limits are 8 MiB per theme, 512 TAR members, 256 KiB for the descriptor, 24 MiB per picture and 128 MiB for imports. Decoded artwork and animation have additional pixel limits.
- A wallpaper change requests both Android home and lock by default. Up or Down in the preview selects home only. The optional K770 WallpaperService follows saved revisions and draws only when visible. Android requires user confirmation to enable a live wallpaper. With a static wallpaper, the first GIF frame or a later Flash frame becomes the system still. Device policy can deny the system change while retaining the launcher selection.
- The shell uses its own Sony screens and does not reskin other Android applications. Flash Lite extensions, unsupported media codecs, arbitrary theme scripts, every optional XML binding and original handset pixel equivalence are unverified. Android and handset behavior can differ.

## Verification

Run `python fidelity/display-native-tests/verify_themes.py` from the Android launcher directory for all four bundled descriptors, the pinned Aperture correction, a custom color-only theme and eleven malformed imports.

DisplayDeviceTest runs through the production launcher, checks the four themes and 12 desktop selections, advances animation time, checks imported Clarity restoration, missing standby fallback, corrupt archives and denied system changes. It exercises the storage disclosure without granting access. The ordinary run isolates stored choices and uses a wallpaper callback. An explicit emptyEmulatorWallpaper argument of yes additionally tests Android wallpaper ID change on an emulator without an existing custom wallpaper, then clears the fixture. The instrumentation output folder is files/display-checks. The idle, sounds, file manager and SWF reports describe their separate tests.

## Picture framing in v0.8.0

A picture preview offers 5 to adjust framing. Star zooms out as far as Fit with black borders. Hash zooms in up to 400 percent of Fill. Arrows move through the available crop and 0 resets it. Back cancels the adjustment. Done stages it for Set. This is a keypad adaptation. Theme standby movies retain their authored framing. The saved frame is shared by the launcher and K770 live wallpaper. Android receives a still with the same 3:4 crop and may apply further device-specific scaling. No source picture is rewritten. See [THM imports](thm-import.md) for descriptor and TAR compatibility.

The extended DisplayDeviceTest uses the actual Sony picker, an isolated theme store and picture session, an intercepted Android app launch and the installed app catalog. The picture session supplies original images in memory without granting shared storage access. It checks grid selection, landscape, Use as, Information and cancellation of a delete prompt.
