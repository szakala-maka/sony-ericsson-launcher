# Remote control

The original Entertainment entry `MenuItem_Bt_HID` opens `SonyRemoteApp` (module `remote`). Profiles come from Desktop.hid, MediaPlayer.hid and Presenter.hid in the K770 local connectivity archive. Each contains a KCF and an illustration. The Android UI shows the command artwork and a scrollable list for the phone's physical keys. The pointer area shows movement feedback in local coordinates. It does not mirror the computer's screen or cursor location.

## Controls

**Help** opens the offline guide. **Try** opens practice. Neither reads paired devices, asks for permission, or loads a Bluetooth profile. Use Back to return. Profile selection opens a snapshot of existing classic-capable bonds. Select **New device** to pair through Android, then return and select a profile again. Computers can be misclassified, so the list includes other classic devices too. The computer must be a compatible HID host.

After selecting a device, the prompt shows its Bluetooth address and profile. Scroll to the bottom if necessary. Left then Centre confirms, as does the Yes softkey. The default Centre action cancels. Approval creates one session with a twenty-second connection timeout. A completed connection accepts physical inputs only while the launcher is active and focused and the live panel has been drawn. Back, Clear, End, Activity menu, launcher options, window focus loss, pause, disconnect and failure close the session. No automatic reconnect. Saved state excludes the address and connection. A restored live screen returns to the profile list.

D-pad presses produce relative motion and held arrows accelerate. Centre or left softkey clicks the left button and the right softkey clicks the right button. Each mapped shortcut emits a fixed key press and release. A held key does not repeat the shortcut. Volume keys are mapped only in Media player and Presenter. The guide and pointer display, D-pad approval, speed curve and exact prompt sequence are Android adaptations. The original L and R legends support the softkey mapping. The available evidence does not establish exact handset movement behavior.

## Verification

Run the following from the Android-only checkout. Use Java 17 and Android SDK platform 35.

```powershell
python fidelity/remote-profile-tests/run.py
python fidelity/remote-profile-tests/check_art.py
python fidelity/remote-label-tests/check.py
python fidelity/remote-link-tests/verify_remote_link.py --api35
```

With the local research archive, add `--private` to both profile scripts. The first checks each KCF entry against the production tables. The artwork check uses Pillow to reproduce all 29 crops and compare RGBA pixels. The public checkout contains only the resulting command art. See [language evidence](remote-label-tests/README.md).

The host Bluetooth test reads the input report descriptor, checks the keyboard and mouse fields, and exercises busy profiles, stale callbacks, permissions, disconnects, protocol rejection and cleanup against test doubles. On a disposable emulator with both debug APKs installed, run the launcher integration fixture.

```powershell
adb shell am instrument -w dev.k770.launcher.test/dev.k770.nativeui.remote.RemoteDeviceTest
```

It uses a simulated paired list and connection, confirms physical-key routing for all shortcuts and pointer movement, and checks consent, timeout, interruption, restoration and failure handling. It never uses the Bluetooth adapter or sends input to a computer. Live bonding, Android profile availability, host software handling and vendor key interception require device qualification.
