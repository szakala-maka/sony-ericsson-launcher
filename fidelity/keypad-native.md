# Standby keys and Security

## Physical keys

- Type a number in standby. Clear or Delete removes a digit. One Back clears the number. The separate Dial editor retains its Clear softkey.
- More opens Save number, Main menu, Make video call and Send message. Up from the top wraps to Send message. Right or Select opens the message types. The video call row is disabled. Save number starts a new contact draft with the number already entered. The original opened a Contacts picker first. Text, picture and voice messages go to their respective composers. These actions require explicit completion.
- Hold 0 for +, 1 for voicemail review or 2 through 9 for a contact initial. Hold # to open the ringer screen with Silent or Sound selected. Confirm the change explicitly. Android policies can restrict silent mode. The original Tips describe immediate toggling and voicemail dialing. The Android adaptation keeps review steps.
- A single digit followed by Call still reviews an assigned speed dial number. The held digit shortcut requires the first digit in standby and at least 850 ms on an Android repeat or release event. Key delivery and timings vary by device.
- In standby press * and then the right softkey to lock. Repeat * and then the right softkey marked Unlock within three seconds to release. Another key, leaving the foreground or activity recreation cancels a pending unlock. With touch, tap the locked display and then Unlock. Settings > General > Security > Automatic keylock enables the standby timer. The default is Off.

This is an accidental input guard in the launcher. Android screen locking, credentials, emergency access and other apps remain under Android control. The timer only counts foreground standby. The screen saver or start-up image consumes its own wake key first. Keep using Android screen security for protection. The Android lock delay screen remains under Locks > Phone protection where available.

## Firmware evidence

These observations use the project's offline compatibility image in Flight mode. Timing is sampled guest output and varies with emulation speed.

| Evidence | Measured behavior |
| --- | --- |
| keys13/star, lock and finish | Phone artwork 60185 at (-3,27), lock notice 60921 at (22,109), key symbol 60443 at (32,2), original Unlock label. |
| keys13b/star, move, digit and plus | A short 2 opens CallInput. More highlights travel while the rows stay fixed. A long 2 reaches Contacts and held 0 becomes +. The title appears before the Contacts rows and divider. |
| keys13c/send, submenu and save | Send message has three types. Its arrow uses 60220 at (215,260). Save number opens Contacts. |
| keys13g/choice, tutorial and auto | The original On choice was selected and the tutorial dismissed. The gold key appeared at 26,859 ms after the dismissal press and the bare locked screen at 28,531 ms. The port uses 26.5 seconds of standby and a 1.65 second notice. The unlock prompt timeout is inferred. |
| native-offline-settings-followup/first 005 to 019 | The Security list exposes Info and the automatic switch uses radio icons 58914 and 60983. |
| settings-deep-a 310 to 331 | Certificates has trusted, Java and client rows. Entrust.net Root and Sony Ericsson show scrollable details. |

The Android app list and grid borrow list and desktop motion. Android app artwork and entry order come from the Android package manager. See [menu motion](menu-motion.md) and [Tips](tips-native.md).

## Certificates

The factory catalog reproduces the eight trusted and four Java records from the original default.xml security section. The viewer presents names, subject, issuer, UTC validity dates, X.509 version, serial number and fingerprints. SHA-1 is included for visual comparison with the historical screen. SHA-256 is an additional identifier. Up and Down scroll. Left and Right move by eight lines. Back returns to the list.

These are historical display records. They do not indicate current trust or active status. Only metadata ships in factory-ca.json. The launcher never installs these roots, modifies Android trust or enumerates private credentials. Client certificates offers an explicit Android security settings handoff. Original WIM, activation, deletion and client certificate operations are unavailable.

## Verification

KeyGuardTest.java compiles with KeyGuard.java using Java 8. The catalog verifier uses Python 3.12 and the original local extraction. Run it without arguments for byte comparison. The displayed manufacturer fingerprint prefix is checked against frame 330. DisplayDeviceTest includes KeypadDeviceChecks. It temporarily changes only the test launcher's automatic keylock preference, restores it, exercises both lock paths, walks nine tips and twelve details, and checks dial menus without saving or calling. ShellImprovementsDeviceTest provides synthetic contact rows to the deferred keypad search.

On the API 36 emulator, all nine progress strips matched the corresponding firmware captures across 6,720 pixels each. The 26 by 24 pixel key region matched 622 of 624 pixels. The dial More panel matched 25,568 of 28,196 pixels. Text rasterization, panel colors and motion timing still differ.

In a separate installed-app check, Right from standby and 25625 selected Clock. Centre launched Android DeskClock. Back restored the same filtered list. Android System UI showed a timeout during the emulator's initial full-screen prompt and recovered after Wait.
