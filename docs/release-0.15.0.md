# K770 native launcher v0.15.0 preview

![Writing language animation captured on Android](https://raw.githubusercontent.com/szakala-maka/sony-ericsson-launcher/v0.15.0-shell-preview/docs/writing-0.15.0.gif)

## Try it on a physical keypad

- Open **Settings > General > Language > Writing language**. Mark the modes you want with centre, then press the right softkey to save. This setting is independent of the phone language.
- In an SMS body or an Organizer text field, **hold #** for the language picker. A short # cycles space, line break and paragraph break. Standard abc also offers # and *. A short * changes case.
- Choose English, Turkish, Russian, Arabic or Ukrainian for multi-tap or prediction. **Standard abc** offers the extended alphabet. **123...** enters digits directly.
- Open **More > Writing options > Dictionary (T9) > On** in an SMS. Notes has **More** directly. Try **43556** for Hello. **4663** offers Good and Home. Press Up or Down to cycle alternatives, centre to accept, or Clear to correct the last key. Press Back to dismiss a list. Sending still needs a separate review and explicit confirmation.
- **My words > Spell word** adds a private spelling to the current language. Select an entry to edit or delete it. **Next word pred.** offers a following word after a space when a match exists. **Suggestions** controls the candidate display.

![Writing options, candidates and five writing languages](https://raw.githubusercontent.com/szakala-maka/sony-ericsson-launcher/v0.15.0-shell-preview/docs/keypad-0.15.0.png)

## Motion and compatibility

The writing menu reveals its rows in sequence. The highlight travels between choices. Long focused names pause, scroll to the end and return in the original menus, Settings tabs, Android app list and shared lists. The GIF samples the Android renderer at fixed times. Travel timing is approximate.

This debug-signed preview starts with prediction off. The Dictionary (T9) label follows Sony. Suggestions use a local index of original language strings, common words and explicitly saved spellings. The original Tegic vocabulary and ranking remain undecoded. Messages and notes never train the index. Mixed-direction editing, other apps, original timing and physical Qin keys still need comparison. Back retains normal navigation.
