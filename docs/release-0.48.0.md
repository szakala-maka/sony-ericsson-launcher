# Keypad music search and large libraries

Start typing in **Music player** or choose **Tracks > More > Find**. Search looks through the loaded track titles, artists and albums on your phone. You can try it with the bundled Wonderful alarm even without granting access to Android music.

| Key | Action |
| --- | --- |
| **2?9** | Type one digit per letter. Try **966337385** for Wonderful. |
| **#** | Insert a space between words. |
| **Star** | Switch between keypad search and multi-tap text. |
| **Centre** | Search, then play the highlighted result. |
| **Left / Right** | Move seven rows in long lists or move the cursor in the editor. |
| **More** | View track information, add to a playlist, send or edit the search. |
| **Back** | From Now playing, return to the selected result. Back again returns to the query. |

Title matches come first. Duplicate titles stay separate, and the player uses the selected file's Android identity. Search supports Latin and Cyrillic keypad spelling. The launcher stores no separate search index.

![Searching for music with the keypad](https://raw.githubusercontent.com/szakala-maka/sony-ericsson-launcher/v0.48.0-shell-preview/docs/search-0.48.0.gif)

## Playback changes

The browser reads just the visible rows when drawing a long list. Selecting a fresh queue lets the service skip checking obsolete files from a previous session. A rapid second press while the service loads the queue keeps the selected track. Queue bookmarks now save on a separate thread. A slow write can no longer hold up the player?s own audio thread. Large queues store shorter display hints while retaining the full file identities. Playback still uses a window of up to 2,000 tracks around the selection.

The Android 16 emulator tests used synthetic libraries and a real private MediaStore MP3 with embedded artwork. They cover duplicate titles, a missing file and returning to the playable track. One cold start timed out on the emulator before a full pass with the original 15-second deadline. The reported crash on a personal device remains unconfirmed. Physical Qin F22 performance and audio routing still need testing.

As in the original More menu, the highlight starts slightly to the right of the text. Some first letters are faint. The original K770 screens establish the music lists and Play and More controls. Numeric search and seven-row jumps are additions for Android libraries. This update requires no new permissions.
