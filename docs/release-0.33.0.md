## Picture and voice message settings

Open **Messaging > Settings** and use the D-pad to select a setting.

- **Validity period** asks the carrier to retain an undelivered MMS for one hour, twelve hours, one day or one week. **Network maximum** leaves expiry to the carrier. Android controls SMS expiry separately.
- **Accept messages** lets you unmark **Advertisements** or **Anonymous**. Centre toggles each mark. The right softkey saves both. Back cancels. Filtered items stay in the private inbox for manual review without an alert or automatic download. Filtering depends on the headers the carrier supplies.
- **Auto download** starts in **Always ask**. Open a notification in the multimedia inbox and choose **Download** to retrieve it manually.

[View the Android walkthrough](https://raw.githubusercontent.com/szakala-maka/sony-ericsson-launcher/v0.33.0-shell-preview/docs/mms-settings-0.33.0.gif)

## Using mobile data

**Carrier charges may apply.** After a successful manual download, choose an automatic mode, check the SIM and server on the confirmation screen, then use the left softkey to approve. Changing the server requires fresh approval.

| Mode | On the home network | While roaming |
| --- | --- | --- |
| Always | Automatic | Automatic |
| Ask in roaming | Automatic | Alert and manual download |
| Not in roaming | Automatic | Quiet, manual download |
| Always ask | Alert and manual download | Alert and manual download |
| Off | Quiet, manual download | Quiet, manual download |

Automatic downloads require the default SMS role, messaging and phone-state permissions, the approved data SIM and server, a known cellular connection and an eligible notification within the configured size limit. Ambiguous network readings, Wi-Fi, VPN or missing metadata can leave a message for manual download. The launcher limits automatic attempts to one per minute. It does not automatically retry. Android and the carrier control actual routing and billing.

## Installation and verification

Install **K770-Native-Launcher-v0.33.0.apk** on Android 8 or later. This preview was built locally with the same debug signer as v0.32.0.

Android 16 passed 110 MMS settings checks using private fixtures and a simulated carrier. The settings use original Sony controls and labels from six language packs. The charge warning and manual-first default are launcher adaptations. Real carrier delivery, roaming transitions, billing, and the physical Qin F22 keypad remain unverified.
