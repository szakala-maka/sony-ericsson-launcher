# K770 native launcher v0.23.0 preview

![Drafts, templates and conversations on the Android emulator](https://raw.githubusercontent.com/szakala-maka/sony-ericsson-launcher/v0.23.0-shell-preview/docs/messages-0.23.0.gif)

## Messaging

- Open **Drafts** and press **More > View** to read without editing. Up and Down scroll the text. Left and Right move between messages. **Edit** opens the body.
- **More > Save message > Templates** makes a named copy. Press **OK** to accept the suggested title. Use **More > Clear** to type a new one.
- In **Templates**, press **Use** to choose Text message, Picture msg or Email. **More** offers Preview, Edit template and Delete. Existing text templates keep their bodies. While composing an SMS, **More > Add item > Templates** inserts the body at the cursor.
- **Drafts > More > Mark several** shows checkboxes. Press Select to mark or unmark. **More > Delete marked** asks for confirmation. Unfinished edits and multimedia drafts stay separate. **Show size** displays text bytes in UTF-8.
- Inbox shows read and unread envelopes and remembers the selected conversation and message as new rows arrive. If Android access is missing, choose **SMS setup**. The MMS shortcut remains available.

Text drafts can be saved locally without the SMS role. Provider changes require Android access. Bulk deletion covers only saved text drafts in the loaded snapshot. A failure during deletion may leave a partially completed batch. **Send message** opens the editor. Sending an SMS requires a separate Send press on the review screen.

## Verification and limits

This debug-signed APK updates the preceding preview. The walkthrough uses synthetic messages and Android emulator frames with pauses for reading. The list, moving selection, expanding More menu, reader, template preview and confirmation artwork draw on original K770 resources and retained LCDs. Populated conversation layout, timing and some controls are inferred. Templates cover text only. Email requires a configured account. Real provider edits, carrier delivery, mail transport and physical Qin keys remain unverified.
