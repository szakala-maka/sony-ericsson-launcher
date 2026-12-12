# K770 native launcher v0.17.0 preview

![Display controls on the Android emulator](https://raw.githubusercontent.com/szakala-maka/sony-ericsson-launcher/v0.17.0-shell-preview/docs/display-0.17.0.gif)

## Settings > Display

- Open **Wallpaper > Picture** to choose **Camera album** or **Pictures**. Camera album asks Android to open the camera folder. The picker may start elsewhere. Pictures loads thumbnails progressively and plays the selected GIF. Choose From file to import a picture.
- **Themes** now reveals the rows and divider in sequence. Press **More > Information** to see a theme's version, byte size, author when available and artwork references. Inactive imports can be removed with confirmation.
- **Set** opens a preview. Left and Right cycle through theme samples, **0** hides the controls, and Back returns to the controls. Press Set again to apply. Up or Down switches between Home + lock and Home only when the theme supplies wallpaper.
- Wallpaper, Themes, startup, screen saver, clock size and line names use more of the phone's six language packs. Some Android-specific instructions and metadata remain in English.

## Animated themes

Imported .thm files can now animate navigation backgrounds, highlights, panel graphics and other GIF artwork. Theme colors also reach predictive text suggestions, dimmed file menus and the file copy progress bar. Animated artwork beyond the playback budget falls back to a still if Android can decode it.

Android receives a still for static wallpaper. Enable **Wallpaper > Application > K770 live wallpaper** through Android for motion on Home. Android policy may prevent changes. Arbitrary Flash programs and some theme properties remain unsupported.

The clip uses cropped Android test frames with reading pauses. Motion timing is estimated from firmware captures. This is a debug-signed preview. Physical keypad timing and external storage providers still need handset testing.
