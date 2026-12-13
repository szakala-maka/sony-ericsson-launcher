# Send and receive business cards

Open **Contacts**, highlight a saved name, then press **More > Send contact**. You can also open a contact, press More and choose Send contact.

![K770 contact sharing and import using a synthetic contact on Android](https://raw.githubusercontent.com/szakala-maka/sony-ericsson-launcher/v0.40.0-shell-preview/docs/business-cards-0.40.0.gif)

## Share a contact

- **As text message** opens an editable draft with the name and preferred number. Add the recipient yourself.
- **Share vCard** opens Android's share chooser after review. Choose a compatible app, such as Bluetooth if available.
- **Save to file** opens Android's picker to create a copy named Contact.vcf.

For a vCard, the name and preferred number start checked when available. Use **Up/Down** to browse the fields and **Centre** to mark or unmark one. Each number has its own check box. Each address is a single choice. **Right** or **Continue** opens the review. Scroll with the D-pad. **Back** lets you change the selection. Confirm with **Send** or **Save**.

K770 gives the receiving app read access to a temporary copy. It expires after ten minutes, when the launcher process ends or when eight newer copies replace it. A receiving app can keep its own copy. A document saved with Android Files remains where you put it.

## Open a .vcf file

Open it in **File manager**, or highlight **New contact** in Contacts, press the right softkey and choose **Import vCard**. For several contacts, select a name first. All supported fields start checked. Unmark any you want to omit, then press **Continue > Edit**.

Check the details in the five-tab **New contact** editor. Press **Save** to create a new contact. If Android asks for permission, check the form and press Save again. Existing contacts stay separate, so importing the same person twice can make duplicates. **Back > No** discards the edited copy. You can return to the list to choose another contact.

## Other contact actions

**More > Send message** offers text and picture drafts for the displayed number. **Make video call** opens the K770 number editor for Android's dialer. Dialer and carrier support vary.

## Compatibility

K770 writes UTF-8 vCard 3.0 and reads supported UTF-8 fields from 2.1, 3.0 and 4.0. Limits are 1 MiB per file, 100 contacts, and 100 numbers per person. Only the first supported value of each single-value field is kept. Photos, ringtones and custom fields are omitted. For some linked or read-only contacts, the phonebook can only offer the visible name and numbers.

The field checklist, transfer choices and document picker adapt the K770 controls to Android. Some labels are in English. Tests used synthetic contacts, a temporary Android document provider and an intercepted share chooser. Physical Qin keys, third-party receivers, a live phonebook and carrier operations still need hardware verification.

Install **K770-Native-Launcher-v0.40.0.apk** over v0.39.0. The debug signer is unchanged.
