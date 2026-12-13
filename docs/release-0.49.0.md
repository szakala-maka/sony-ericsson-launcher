# Find files in subfolders with the keypad

In **File manager**, open the folder you want to search. Press **Star** or choose **More > Find files**. Enter **2583#6666** to find a file named *Blue Moon.txt*. Each digit stands for one letter. The hash key inserts a space.

| Key | Action |
| --- | --- |
| **Star** in the editor | Switch between keypad spelling and multi-tap text. |
| **Centre** in the editor | Search the current folder and its subfolders. |
| **Up / Down** | Move through results and wrap at either end. |
| **Information** | Inspect the name, folder and available file details. |
| **Go to** or **Centre** | Show the selected item in its containing folder. Press Centre again to open it. |
| **Back** | Cancel a scan, edit the query or go up a folder after using Go to. |

![Using the keypad to locate Blue Moon.txt](https://raw.githubusercontent.com/szakala-maka/sony-ericsson-launcher/v0.49.0-shell-preview/docs/find-files-0.49.0.gif)

Search matches file and folder names, including extensions. In multi-tap mode, start with **1** to type a dot and search for a suffix such as **.jpg**. You can combine that with other words. The existing **More > Search** command and typing directly in a folder still filter just that folder.

**Partial** means some results may be missing. Try starting in a smaller folder or entering a more specific name. The launcher shows up to 100 matches and skips inaccessible or unsafe entries. A match from an oversized folder can appear in the list even when the folder is too large to verify. In that case, use Information to see the path.

The launcher searches metadata on demand and keeps no separate index. Android providers can take time to respond. Go to checks the path again before changing folders. If a file moved or disappeared, you can rerun the search.

The K770 captures show the File manager icons and Information sheet. The original inset highlight in More can make the first letter of a selected command faint. Recursive search and its key assignments are Android additions. This preview needs no new permissions. Tests used temporary files on an Android 16 emulator. Physical Qin F22 keys, removable media and third-party storage providers remain unverified.
