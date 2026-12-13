# K770 Native Launcher v0.28.0 preview

## File manager

![File manager on Android](https://raw.githubusercontent.com/szakala-maka/sony-ericsson-launcher/v0.28.0-shell-preview/docs/files-0.28.0.gif)

Open **File manager** and choose a storage location. **Choose folder** lets you grant access to one Android folder. You can also use **All files access** on supported devices. This update adds no permissions.

### Choose a layout

In a populated folder press **More > View mode**. Choose **5 x 5 thumbnails**, **3 x 3 thumbnails**, **Thumbnail list** or **List**. Switching views keeps the same file selected. The launcher remembers the most recent 96 folder choices on this device.

Left and Right move one cell in a grid. Up and Down move a row. In a list they move one item. Press Centre to open a file, or type a digit or letter to start searching.

### Work with several files

1. Choose **More > Mark > Mark several**. Press Centre to mark or unmark a file. **Mark all** selects every regular file in the current listing when there are at most 32.
2. Open **More** again. Choose **Send**, **Manage file > Copy**, **Manage file > Move** or **Delete**. Back leaves marking and clears the selection.
3. For Copy or Move, navigate to the destination and press **Paste**. Check the names and confirm. Existing names block the transfer. Send opens the Android chooser after confirmation.

**Delete is permanent.** Batches can include up to 32 regular files. If a batch stops, completed operations stay in effect. Check the result and destination before retrying. Folder trees cannot be marked or moved.

### Videos

Video files have thumbnails and filmstrip icons. Centre opens the launcher's video player. **More > Open with** offers an Android viewer. Format support depends on installed codecs and the storage provider.

### Compatibility

Install the debug-signed APK over the previous preview on Android 8 or later. Testing used an Android 16 emulator, a temporary Android document provider and bundled sample media. The test decoded a video frame without playing sound. Live storage grants, removable media, external receiving apps, audiovisual playback and physical Qin keys remain unverified. Mark indicators and some menu positions are approximations.
