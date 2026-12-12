# K770 native launcher v0.10.0 preview

![Time and date editors, phonebook and SMS review options](https://raw.githubusercontent.com/szakala-maka/sony-ericsson-launcher/v0.10.0-shell-preview/docs/clock-0.10.0.png)

## Time, date and display

- Open **Settings > General > Time & date**. Left and Right select fields. Type digits or use Up and Down. The original clock and calendar illustrations are back.
- **Format** selects 12 hours, 24 hours or the Android default, plus 13 date formats. The preferences apply to the launcher. Android clock changes require a separate confirmation and appropriate Shizuku access.
- Time zone selection groups Android regions by current GMT offset and previews the proposed local time. **#** in the clock editor opens access and automatic time options.
- Physical softkeys now use the theme's pressed artwork and text colors. Brightness uses the Sony input panel. The status bar shows the original silent-mode icon when space allows.

## Contacts and SMS

- Jump to a contact by keypad initial. Original number-type icons identify mobile, home, work and fax numbers. **More > Send contact** opens an editable SMS with the selected contact's name and preferred number. It starts without a recipient.
- **More** in the number editor offers Copy all, Paste and Contacts look-up. The review menu lets you edit or remove the number, pick a contact or return to the message. A fresh **Send** press on the review screen is still required.

## Test scope

Debug-signed Android preview. API 36 tests used synthetic contacts, isolated preferences and canceled clock changes. No real SMS or calls were made. Full firmware equivalence, physical Qin behavior, live provider updates and privileged clock writes remain unverified.
