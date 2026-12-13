# Find texts and use phone numbers with the D-pad

Open **Messaging** and choose Inbox, Drafts, Outbox, Sent messages or Saved messages. Start typing or choose **More > Find**. In the Inbox you can find an older text even when a newer one is shown for the same sender. Open a conversation first to search both directions of that thread.

![Searching for Meet and selecting a number in the K770 message reader](https://raw.githubusercontent.com/szakala-maka/sony-ericsson-launcher/v0.45.0-shell-preview/docs/mail-0.45.0.gif)

| Key | In Find |
| --- | --- |
| 0–9 | Enter digits. For example, 6338 finds “meet” and phone numbers containing 6338. |
| * | Switch between keypad digits and multi-tap letters |
| # | Insert a space |
| Centre | Run the search or open the highlighted result |
| Left or Right in a result | Read the previous or next matching text |
| Back | Return to results, edit the query, then return to the original list |

## Numbers in a text

Press **Down** to highlight an underlined number. Press **Centre** to review it. **More > Use number** or the physical Call key in the reader opens a list that also includes the sender or recipient when available.

- **Call** opens the dial editor.
- **Send message** opens an empty text with the recipient filled in.
- **Save number** opens a new contact for editing.

Check the digits before proceeding. Each editor needs a separate action to call, send or save. The reader skips ambiguous numbers and carrier commands where recognized. Long digit strings can be underlined with Call disabled.

## Scope

Search runs locally on up to 1,000 loaded SMS rows. It includes local drafts and excludes MMS and email. SMS access still depends on Android permissions and roles. No new permissions are required.

The draft reader follows the original LCD captures for underlines and selected digits. Search and the number action menu adapt those controls to Android. The Android 16 checks use synthetic texts. They verify the numbers passed to the dial and contact editors and separately open both editors without calling or saving. Real carrier messaging and physical phone keys remain unverified.

One existing emulator issue remains. TrackID's local example sometimes exceeded 20 seconds while the display refreshed continuously. Both examples passed with the test display redrawn on demand. This release leaves the player and TrackID unchanged.
