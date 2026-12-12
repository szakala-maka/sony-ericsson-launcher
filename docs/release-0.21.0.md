# K770 native launcher v0.21.0 preview

![Applications, keypad search and Android folders](https://raw.githubusercontent.com/szakala-maka/sony-ericsson-launcher/v0.21.0-shell-preview/docs/apps-0.21.0.gif)

Open **Organizer > Applications > Android apps**. FaceWarp and Photo Mate remain first. Standby **Right** still opens Android apps directly with the default shortcuts.

## Find and open an app

Type one digit per letter, including any digits in the name. For example, 946642 finds Zinnia. The search uses the K770 writing tables for Latin, Turkish, Russian, Ukrainian and Arabic letters. It also matches initials, and a hardware keyboard can search text and package names. Results prefer full names, prefixes and words over substrings. The search does not transliterate scripts.

Use the D-pad and centre key to open an app. Returning with Back keeps the same launcher activity selected when it is still available. Press Clear to remove one character. Back clears a search, leaves favourites, exits a folder and returns to the previous menu one level at a time. Home starts fresh.

## Organize apps with physical keys

- **More > Add favourite** marks the selected app with a star. Choose **Favourites** to show just those apps.
- **More > Folders > New folder** opens the multi-tap editor. Save the name, select **Add** and then **Open**. You can also add the selected app to an existing folder.
- **Remove** only changes membership. Deleting a folder asks for confirmation and leaves apps installed. Membership stays on the device and can reappear when the same component is reinstalled.
- **More > Grid view** shows twelve icons per page. Use star and hash to change pages. **List view** restores names beside the icons.

## Sony Applications and Games

The lists use the original suite icons, globe, key and moving highlight. A long selected name scrolls after a pause. **More** shows suite information and the adapter's permissions. The Sony Ericsson web heading is decorative. The timing is estimated from captures. Android folders and the read-only More actions are launcher adaptations.

## Verification and limits

This debug-signed APK updates the preceding preview. The walkthrough uses cropped emulator frames with reading pauses. Zinnia is a test app in the separate instrumentation package. A real launch and return were checked on the API 36 emulator. Physical Qin keys, vendor restrictions and third-party app behavior may vary. The launcher can only list activities visible to Android's package manager. No new access permissions are required.
