# K770 native launcher v0.19.0 preview

![K770 alarm controls on Android](https://raw.githubusercontent.com/szakala-maka/sony-ericsson-launcher/v0.19.0-shell-preview/docs/alarms-0.19.0.gif)

## Setting an alarm

1. Open **Alarms**, choose one of the five slots and press **Edit**. Enter the time as four digits in 24-hour format.
2. Open **Recurrent** and mark the weekdays. Press **Done**. Leaving every day clear sets a one-time alarm.
3. Choose **Alarm signal > Sounds**. **Play** previews the selected clip. **Select** adds it to the draft. The picker includes twelve original sounds, with Ringtones and VideoDJ folders.
4. Press Right to edit the alarm text, attach a picture or select **Silent mode > No alarm sound**. Personal photos stay hidden on the Android lock screen.
5. Press **Save** to turn the alarm on. Press **Turn off** on the list to keep its settings for later. Back leaves an unsaved draft without committing changes.

The original list and tabs now animate. The walkthrough uses Android emulator frames with reading pauses and a simulated ringing screen. Timing is estimated from K770 captures.

## Android access and updates

Press **star** on the alarm list for notification settings, precise timing, full-screen permission, extra alarms or a confirmed reset. The launcher retains earlier alarms and their Android default sound. Organizer storage upgrades to version 3 on write. Older builds cannot read the upgraded file.

This debug-signed preview uses Android notification channels. Channel overrides, alarm volume, Do Not Disturb, battery restrictions and permission settings affect delivery. FM radio alarms are unavailable. The Android emulator tests used temporary records with scheduling disabled. Verify an alarm on your phone before relying on it.
