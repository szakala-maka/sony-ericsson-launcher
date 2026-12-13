# K770 Native Launcher v0.26.0 preview

## Contacts

![Contacts on the Android emulator](https://raw.githubusercontent.com/szakala-maka/sony-ericsson-launcher/v0.26.0-shell-preview/docs/phonebook-0.26.0.gif)

Open **Contacts** and choose **New contact**, or highlight an existing contact and press **More > Edit contact**. Left and Right switch between five tabs. Up and Down move between fields.

- **Name and numbers** supports multiple numbers with Mobile, Home, Work, Fax and Other labels.
- **Email and web** stores an email address and a website.
- **Picture and ringtone** shows a thumbnail and ringtone status when available. Choose **Android** and confirm to open the system Contacts editor for a saved contact.
- **Work and home** includes a title, company and two postal addresses.
- **Info and birthday** stores notes and a birthday. Enter the date as DDMMYYYY.

Press **OK** to accept a field and **Save** to submit the card. Press **C** on a filled field to request removal. Back asks whether to save changes. Unsaved fields are held in memory and can be lost when Android recreates the screen.

## Finding and using contacts

- From **New contact**, choose **Options > Search**. For Eva, type **382**. You can also search by part of a number.
- In the contacts list, press Left or Right to switch numbers. Centre opens details. The left softkey calls the displayed number. **More > Default number** keeps a preferred number locally.
- In the reader, **More > Send message** opens an unsent draft. **Send to** on an email address starts a draft if you have an email account set up.
- Choose **Options > Groups** on the New contact row to create a private list, add members or open a member's contact. Groups stay in the launcher. Removing a member leaves their Android contact alone.

## Installation and limits

Install the debug-signed APK over the previous preview on Android 8 or later. No new permissions are required. Android controls access to contacts. After granting access, repeat Save if needed. Saving or deleting a synced contact can affect other devices.

The editor supports one writable raw contact. Merged or read-only records have a limited reader and can use the system editor when available. The card shows one value per email or website field. Extra provider rows are preserved. Voice tags, SIM synchronization and group messaging remain unavailable.

The Android 16 emulator tests used synthetic contacts, simulated editor handoffs and intercepted draft requests. No real address book was changed. Verify account permissions, picture and ringtone support, and physical keys on your phone before relying on them. Screen transitions and text rendering remain approximate.
