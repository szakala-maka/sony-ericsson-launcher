# K770 native launcher v0.11.0 preview

![Display previews, Clarity, brightness and SMS selection](https://raw.githubusercontent.com/szakala-maka/sony-ericsson-launcher/v0.11.0-shell-preview/docs/display-0.11.0.png)

## Display and themes

- Open **Settings > Display > Themes**. Use **Left** and **Right** to see how standby, the main menu, Display, a message, the More menu and the exit dialog will look. Press **0** to hide the controls. A softkey or Back brings them back.
- On the preview controls, choose **Home only** or **Home + lock** with Up or Down when the theme supplies wallpaper. Press **Set** to apply. Android policy can restrict system wallpaper changes.
- The importer now handles gzip-compressed TAR themes, GNU long filenames, more XML attribute spellings and bare six-digit colors. Unrecognized Flash programs still cannot run.
- Display tabs, the scrollbar, the Themes title and the brightness bars use more of the original artwork and theme colors.

## Messages

**More > Copy & paste > Mark & copy** highlights selected text in the editor. Short presses of **#** show the current choice of space, line break or paragraph break.

## Test scope

The five maximum-brightness bars matched all 10,260 original pixels in the comparison. The default Display scrollbar matched all 1,113 pixels. Clarity uses the lighter slider from its theme descriptor. The # candidate strip matched 977 of 1,104 pixels, with remaining glyph differences.

Debug-signed Android preview. API 36 tests use isolated message data and a wallpaper callback. The compressed-theme test repacks a factory theme. Full third-party compatibility, physical Qin behavior, live wallpaper activation and exact handset timing remain unverified.
