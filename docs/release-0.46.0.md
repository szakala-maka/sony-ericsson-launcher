# Fewer redraws on static screens

The launcher now waits between redraws when a screen is still. D-pad presses, softkeys and new results can update it immediately. Animated standby keeps its normal timer. The menu schedules the next icon pulse and scrolling labels resume after their pauses.

This affects the main menu, Android app drawer, original menu lists and selected screens in Music player, TrackID, Contacts and Messaging. Active calls, audio recording, Now playing, animated themes and picture previews keep frequent updates.

## What changed on Android 16

These are counts of Android drawing passes over five seconds on the same emulator. Each screen had time to settle first.

| Screen | v0.45.0 | v0.46.0 |
| --- | ---: | ---: |
| Animated standby | 37 | 37 |
| Main menu with pulsing icon | 35 | 13 |
| Entertainment list | 31 | 5 |
| TrackID home | 42 | 5 |

With the normal launcher timer enabled, the two local TrackID examples finished in 18.74 and 11.54 seconds. The first example repeatedly exceeded the 20-second test limit on v0.45.0. Both builds used the same bundled audio and the same limit.

These are individual emulator runs. Battery life, physical display latency, and performance on a Qin F22 still need handset testing. The music decoder is unchanged.

No new permissions or setup steps are required.
