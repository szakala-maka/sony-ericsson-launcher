# Display settings and standby

The native shell registers `SonyIdleApp` as `idle` before generic Settings. One Back returns to the preceding page. The picker, editor and previews keep unfinished choices separate from saved settings.

## Firmware evidence

The original menu in `native-shell/src/main/assets/sony/fs/tpa/preset/system/menu/menu.ml` identifies the four internal routes. The slots below are from the packaged English LNG. Capture names refer to local development evidence under `artifacts/` in the emulator checkout. They are unnecessary for building or exercising the launcher.

| Entry | English slot | Evidence and observed behavior |
| --- | --- | --- |
| `Settings_Greeting_Id` | 3585 | `native-offline-settings/third/024-startup-screen.png`, 032 and 033 show Picture, Default and None, with Default originally selected. Help slot 3584 refers to an image or animation on power-up. |
| `Settings_ScreenSaver_Id` | 3722 | `native-offline-settings-followup/first/` captures 046–050 and 055–056 show Picture/None, Camera album/Pictures, selection of Call, a full-screen idle picture and a return to standby. Captures 062–064 restore None. |
| `Settings_ClockSize_Id` | 3405 | The same series, 032, 035 and 043–044, shows Small/Large and the oversized translucent clock below the operator with the date drawn over it. The original layout declares fonts 100 for 24-hour time, 75 for 12-hour time and 40 for AM/PM. |
| `Display_SetLineTags_Id` | 3626 | Help slot 3625 specifies editing names for lines 1 and 2. Availability on the original phone was conditional. Standby visibility is a launcher preference and makes no SIM or carrier change. |

The choice lists use the original 25×25 bank icons 58914 and 60983. Matching opaque RGB samples in 047 at (4,68) and (4,99) against the channel-swapped bank selected 58928 (tied with 58930) and 58940. Image 055 has a black surround with the 176×144 Call image at (32,88). A local comparison of the source JPEG decoded by System.Drawing against that region gave a mean absolute difference of 2.49 per RGB channel before LCD quantization. No pixel outside that region was nonblack. This compares the source with the firmware capture. It does not measure a rendered Android frame.

Original bytes come from the extracted FS `tpa/preset/system/settings/STARTUP_IMAGE_SEMC` and `tpa/user/picture/{Call.jpg,Contour.jpg,Sony Ericsson.gif}`, plus the customization file `tpa/preset/custom/Picture_Sony Ericsson_6023.1.png`. The host test pins all five hashes. The startup GIF contains 17 frames of 130 ms each with no loop extension. The other GIF has 15 frames and loops. Both run through `OriginalGif`. Playback has no audio.

## Controls and Android adaptations

- **Start-up screen** opens on Default for a fresh install. Only an explicit saved choice enables playback on the first focused standby of a new launcher process. Default lasts 2.21 seconds. A picture or text lasts three seconds. None disables playback. More → Preview shows the highlighted choice and More → Text opens the multi-tap editor.
- **Screen saver** starts disabled. From None, press Up, Select, Down, Select, Select to use Call. The grid opens on Call. Use Right for Contour and the other positions for the remaining original pictures. View previews a picture. Select applies it. From file replaces the legacy carrier download shortcut. Both From file and Camera album use the Android document picker. Select accepts the imported preview and Cancel discards it.
- **More** also offers text, Screen timeout and Delay. Screen timeout dispatches the same ID with `idle-timeout` to generic Settings. Delay changes the standby interval separately. The initial 18 seconds follows one observed wait in `docs/k770-offline-coverage-final-local.md`. The precise handset threshold remains unverified. Android may dim or sleep first. The shell never holds a wake lock or changes system timeout automatically.
- **Clock size** uses Select to apply or Preview to inspect the highlighted size. The large clock is an approximation using the original font and the capture's baseline. The small clock remains the shared launcher rendering.
- **Edit line names** supports two local labels. Saving a name displays it below the operator. Show/Hide changes visibility. Saving a blank name clears the label. The line editor limit of 16 characters, the text option with its 64-character limit and the additional softkey actions are launcher choices.

The importer accepts a user-selected content URI or a local picture passed internally by File manager. It caps the stream at 16 MiB and source size at 100 million pixels, downsamples, applies EXIF orientation, and saves an LCD-sized private still after confirmation. A system recreation during decoding returns to the selection page. A completed preview can be restored while its temporary file exists. Cancelling leaves the previous preference in place.

## Phone language

The four headings use menu symbols. The rows use explicit LNG slots from `IdleLabel`, including 3406/3404 for Small/Large, 3420/3410/3419 for Picture/Default/None and 3309/3311 for Line 1/2. Preview uses 3943 on a softkey and 3944 in the list. Camera album uses the shorter 1098. Azerbaijani Show (6192) is blank, so it uses the Display verb (1984). Selection and preview use stable options. The saved picture names, None/Text preference values and user text remain unchanged across language switches.

Launcher additions retain their English wording in English. Other packs use the closest original actions, including Insert text (5595), Set timeout (7739) for the Android timeout link, Timeout (3286) for the saver delay and sec. (2269) for its units. Import status and errors use Please wait, Saving failed, Cannot open item and File not found. These are launcher mappings. The firmware captures do not establish this wording for those actions. The shared picture grid owns its heading and Select label. Stock file names and Android picker language are independent of these mappings.

## Checks

The host test resolves idle labels in all six packs and checks choice order with and without saved text. It estimates row, heading and paired softkey widths using the packaged regular font. It reports missing glyph coverage separately. Android fallback fonts, Arabic shaping, actual clipping and physical key dispatch require device checks.

From the Android launcher directory run `python fidelity/idle-native-tests/verify_idle.py --api35` with JDK 17 and the configured Android SDK. Omit `--api35` for the host checks alone. These exercise the production standby state machine and resource decoders. They do not simulate Android storage providers or launcher input dispatch.

For a device check, leave a menu open past the configured delay, then return to standby. Confirm the full interval elapses, wake with Menu, Back, a digit and Select in separate runs, and verify that wake neither opens a menu nor enters a digit. The next physical key should act normally. Pause and resume the activity, repeat with None, reopen each choice, and verify cancellation and saved state after process restart. Frozen comparison frames bypass overlays.
