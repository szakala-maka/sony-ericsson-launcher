# K770 Native Launcher v0.25.0 preview

## Activity menu

Aperture, Clarity and Grid line now use the full Activity window. The
scrollbar and fifth shortcut fit inside the background. Press F3 to open
the menu, or hold Menu and choose Activity menu.

![Activity menu in Aperture, Clarity and Grid line, previous version above and corrected version below](https://raw.githubusercontent.com/szakala-maka/sony-ericsson-launcher/v0.25.0-shell-preview/docs/activity-0.25.0.png)

## More controls

![Light, answering modes, network status and Bluetooth on the Android emulator](https://raw.githubusercontent.com/szakala-maka/sony-ericsson-launcher/v0.25.0-shell-preview/docs/connectivity-0.25.0.gif)

## Light

Open **Organizer > Light**. Select **On for 1 minute**, **On** or **Off**. Both modes release the torch when you leave the screen. If Android asks for Camera access, select the option again after granting it.

## Answering calls

- In **Settings > Calls > Handsfree > Answering mode**, select **Any key** to answer with 0-9, star or the D-pad on the incoming call screen. **#** still silences ringing. **Normal** is the default. Automatic pickup is unavailable.
- **Settings > General > Voice control > Play caller name** can read a saved contact name aloud. It starts off. It needs the default phone role, Contacts permission, an installed offline voice and an unlocked phone with audible ringing. Hidden numbers, call waiting and Do Not Disturb suppress speech.

## Connectivity

- **Settings > Connectivity > Bluetooth** shows paired devices and connected headset or stereo audio profiles. Press **Details** for a device or **More** for pairing and refresh. Android handles pairing and visibility. Nearby devices permission may be needed.
- **Settings > Calls > Manage calls > Call waiting** offers Android call settings and a read-only network report. Press **Help** for guidance. Diversion, barring and caller ID options depend on the carrier and Android dialer.
- Under **Connectivity**, inspect the USB connection, data or Wi-Fi status. Choose a settings row to open the corresponding Android controls for accounts, network selection, access points or tethering. Changes happen in Android. Some phones expose file transfer only through a USB notification.

## Installation and testing

Install the debug-signed APK over the previous preview on Android 8 or later. These screens use the physical D-pad and softkeys. No additional Android permissions were added.

Tested on an Android 16 emulator using simulated calls, Bluetooth devices, network readings and torch states. System destinations were checked without opening them. Live carrier services, speech output, real hardware and Qin key delivery still need device testing.
