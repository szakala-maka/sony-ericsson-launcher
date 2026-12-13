## Music player crash fix

Fixed a crash when starting a track on Android 9-11. The player now waits for Android to prepare the track before registering for audio output changes. If a device rejects that optional listener, playback can continue. Player setup failures return to the music screen with an error message.

Press **Centre** to play or pause and **Left** or **Right** to switch tracks. Use **Music player > Sony Ericsson** to try the three built-in tracks without granting library access.

## Accept calls

Open **Settings > Calls > Manage calls > Accept calls**. The launcher starts with **All callers**. You can edit and test the list before choosing a caller ID app.

### Set up the list with physical keys

1. Highlight **Only from list** and press **Right** or **Edit**. Select **New** and choose Contacts or Enter phone no. You can also start typing digits on New.
2. Review the number and select **Save**. Use **Right** on a saved entry to see its number. The list stores up to 32 private number copies. It displays contact names when access is available. If a number changes, delete its entry and add it again.
3. Press **Back** and select **Only from list**. Android 10 and later can ask you to make K770 the caller ID and screening app. This replaces any previous screening app and lets Android share call details with K770. Previously saved filtering rules resume if access is restored.
4. After returning, check the selected mode. Select the desired mode and confirm with **Yes** or **Up** then **Centre**. A red handset marks active filtering when space allows.

### What the modes do

| Choice | Effect |
| --- | --- |
| All callers | K770 leaves ringing unchanged. |
| Only from list | K770 requests silence for eligible callers outside your list. Removing the last number restores All callers. |
| None | K770 requests silence for all eligible callers. |

**Calls remain answerable.** Android chooses which calls reach the service. Saved contacts can bypass screening without Contacts permission. Restricted numbers, short codes, detected emergency calls and uncertain service checks pass through. The filter works locally and keeps no screening history. It cannot guarantee that a phone stays silent.

On **All callers** or **None**, press **Right** or **More**. **Test number** previews your saved rule without placing a call. **Screening access** shows the role status. **Android settings** opens the existing system options for Do Not Disturb and calling settings. Android 8 and 9 retain the list, preview and settings handoff.

### Other changes

- Seven nested Settings menus now use the narrow Sony selection bar and contextual softkeys. **Right** opens **Info** when available. Voice control dims **Delete all** when there are no commands or shortcuts to clear.
- The four-row Manage calls menu follows the captured handset order. Call waiting and Restrict calls remain available for Android handoff. The Sony flight-mode capture dims those rows.
- The list uses Sony artwork and translated labels. Android access prompts and some new actions are in English. The empty-list guard, review, extra softkeys and silence policy are launcher adaptations.

[Watch the keypad walkthrough using sample data](https://raw.githubusercontent.com/szakala-maka/sony-ericsson-launcher/v0.37.0-shell-preview/docs/accept-calls-0.37.0.gif)

Install **K770-Native-Launcher-v0.37.0.apk** on Android 8 or later and choose it as Home. This local preview uses the same debug signer as v0.36.0. On Android 9, the first song crashed v0.36.0 and played successfully in v0.37.0. Muted playback tests passed on Android 9 and Android 16. Call tests used simulated role access and synthetic contacts. Real incoming calls, OEM ringing, headset audio and physical Qin keys remain unverified.
