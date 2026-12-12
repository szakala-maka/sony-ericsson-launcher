# K770 Display

The seven named Display entries are handled by SonyDisplayApp, SonyIdleApp and SonySettingsApp. Original menu order and tab focus remain in NativeNavigation. The second row shows the focused setting where available. Hardware Back is independent from RSK.

## Display motion and theme images in v0.17.0

A new offline firmware run recorded the Display, Wallpaper and Themes screens.
The guest ran in compatibility mode. In the Themes burst, the hourglass was
visible at 93 ms, the blank list at 468 ms, Browse's original store entry
and part of Aperture at 515 ms, and the final rows by 812 ms. The rule
continued moving through 906 ms. Down moved the highlight from Aperture to
Clarity across the samples at 125, 187, 234 and 281 ms. The launcher
uses the shared menu animation clock. It does not impose guest loading
latency. Timing on the physical K770 is unknown.

Wallpaper uses LNG 3451 and options 3449, 3450, 3447, 3448. The original
Picture submenu shows Camera album and Pictures, with icons 58928 and
58940. The offline guest returned No files. Android delegates Camera album
to the system document picker with a starting URI hint. Pictures uses a
local library and the File manager's measured reveal and caption model.
A separate 12 MiB animation pixel budget applies to each thumbnail page.
Unselected images are stills. From file opens the Android image picker.

The original Themes list has Set. The launcher adds More for Preview,
Information and confirmed removal of unused imports. The summary reads
archive declarations without changing the active skin. Imported animated
images update in place. The main LCD and temporary preview use independent
playback clocks. Resized panels watch the source bitmap generation, so
a changing highlight does not leave a cached first frame on screen.
[Playback checks and limits](theme-animation-tests/README.md) cover the
fallback policy. The three Progress_bar colors now track copied bytes,
with a moving indicator for unknown lengths. Completion still requires
verification. Candidate text, its selection and scrollbar use Input_popup
colors when provided. Popup_dim supplies the file overlay tint.

### API 36 comparison

DisplayDeviceTest passed 799 checks, including a synthetic theme with
the bundled Sony Ericsson GIF bound to Background_image and
Morelist_highlight_image. The test checks the mutable Android bitmap
generation, a resized popup sample, live navigation and preview isolation.
The regular test uses an isolated system wallpaper callback. Six language
packs rendered Wallpaper, Themes and Start-up screen. The Arabic layout
retains left-side row icons. Full bidirectional layout and every
translated option have not been verified.

Run `python fidelity/display-native-tests/compare_display.py ORIGINAL FRAMES`
with Pillow and NumPy, using the developer display17 capture directory and
the Android display-checks directory. Only RGB at y28 through y289 is
compared. System status and softkeys are excluded. This includes all body
pixels, including the replaced store shortcut.

| Firmware reference | Android frame | Equal pixels out of 62,880 |
| --- | --- | ---: |
| themes | display-themes | 54,179 |
| focus | display-clarity | 54,013 |
| wallpaper | display-wallpaper | 55,312 |
| pick | display-folders | 56,218 |

All four 118-pixel rules matched. The remaining differences include the
selection bar blend, text raster and substituted labels. The offline probe
reached the final focus capture and later timed out waiting for a command.
The guest closed and both input flash hashes were unchanged. An earlier
key sequence landed in Ring volume. Its original 5 was restored before
capturing Display. This is a screen comparison, not a clean boot test.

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
