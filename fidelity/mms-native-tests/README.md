# Native MMS host verification

Run from the android-launcher directory with the project JDK and Android SDK configured.

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File fidelity/mms-native-tests/Test-Mms.ps1 -Api35
python fidelity/messages-native/verify_messages.py
```

The MMS runner checks synthetic PDUs, location validation, private storage,
folder filtering, stale draft writes, dual picture and sound edits, fractional
slide timing and one-shot operations with an in-memory transport. The API 35
step compiles production MMS code with the real shared UI source path.
The Messages controller tests check both folder routes and the
picture, voice and email chooser targets.

Inbox includes all non-draft private records, including outgoing results.
Drafts includes only records with Draft status. Save and delete refresh the
filtered list. A paused editor cannot overwrite a pending record or recreate
a deleted draft. MMS Send requires a newly pressed left softkey after review
has drawn. Restoring a review returns to the reader. A matching picker result
can wait for the private draft to reload after recreation.

Device checks remain necessary for Android permission dialogs, media pickers,
playback, URI grants, telephony callback timing, carrier behavior and rendering.
Neither host command sends a message, opens a network connection or operates
an Android device.
