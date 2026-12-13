# K770 message alerts

Use **Messaging > Settings > Message alert** or **Settings > Sounds & alerts > Message alert**. Both routes use the same choice for new SMS and MMS notifications received by K770. The setting does not affect incoming calls or other apps.

![Sony message alert picker with an isolated test preference](https://raw.githubusercontent.com/szakala-maka/sony-ericsson-launcher/v0.39.0-shell-preview/docs/message-alerts-0.39.0.gif)

## Choose a tone

- Move with **Up** and **Down**. The highlight follows your selection. The radio dot marks the saved choice.
- Press **Right** or **Play** to preview Click, Message alert 1 through 6 or Drops message. Moving the highlight, pressing Stop or leaving the screen stops the preview. Silent mode, volume and Do Not Disturb apply.
- Press **Centre** to review, then **Save** or **Centre** to confirm. Back cancels the review. The phone-wide sound stays unchanged.
- Choose **No sound** for a visible, quiet notification, **Android default** for the original Messages channel or **Off** to suppress future incoming notifications. Off preserves messages and does not hide send errors or reply prompts.
- Press **#** or select **More** for the current setting, channel controls and Android notification settings. The previous phone-wide sound picker remains available under **Phone-wide tones**. Applying a tone there changes the Android default after confirmation.

## How Android handles alerts

Existing installations keep their previous setting. With Android default selected, the first highlight is Message alert 1. Scroll down to see the saved radio dot or press **# > Current setting**. Choosing any tone turns incoming alerts on.

Android 8 and later store notification sounds by channel. K770 uses a fixed channel for each Sony sound and a quiet channel. Android can create a channel when the first notification arrives or when you open its settings. K770 leaves existing channels intact. If Android blocks the original Messages channel or the selected channel, incoming alerts stay blocked. A quiet original channel keeps an otherwise audible selection quiet.

K770 needs permission to post notifications and must receive the messages, normally as the default SMS app. Other messaging apps control their own alerts. Android settings can change or silence the sound. A preview plays the original clip.

## Checks and limits

The keypad picker uses the original radio artwork and labels in six language packs. The extra rows, scrolling, review and Android settings controls are launcher adaptations. Some prompts are in English.

The Android 16 emulator decoded all eight sounds without audio output. Tests used isolated preferences and a temporary notification channel. No real message, audible notification or physical Qin handset was used.

Install **K770-Native-Launcher-v0.39.0.apk** over v0.38.0. The debug signer is unchanged.
