# Play sounds inside File manager

Open **File manager**, choose a music folder and highlight a song. Press **Play** or the centre key. Use **Choose folder** to give the launcher access to a single folder through Android. If you already use all-files access, you can also browse mounted storage.

![Playing sounds in File manager on an Android emulator](https://raw.githubusercontent.com/szakala-maka/sony-ericsson-launcher/v0.43.0-shell-preview/docs/sounds-0.43.0.gif)

| Key | Action |
| --- | --- |
| Centre or left softkey | Pause, resume or replay |
| Left or Right | Previous or next sound in the visible list, skipping other file types |
| Up or Down | Seek forward or back five seconds |
| Right softkey | Open More |
| Back | Dismiss More or stop playback and return to the highlighted file |
| End | Stop the preview and go to standby if Android delivers the key |

**More > Play all** starts with the first sound in the current folder or filtered list. **Loop on** repeats one sound or the whole list during Play all. **Information** shows details including the duration when the file has loaded. **Send** and **Open with** lead to confirmation before handing the file to Android.

File manager playback is temporary. It stops when you leave the launcher, and it keeps the Music player queue separate. Use Music player for background playback. If a file changed after the folder opened, refresh the folder before trying again.

## What was checked

The original Music folder shows **Play** and **More** on sound files. The playback screen adapts the K770 Music player design. The original captured sequence ends before playback.

The Android 16 checks used a muted emulator and a temporary Android document provider. Codec support depends on the phone. The preview needs a seekable file with a known or measurable length. Some cloud providers supply only a stream. Use **More > Open with** in that case.

The APK uses the same signing certificate and Android permissions as v0.42.0.
