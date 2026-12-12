# MusicDJ

The original MidiComposer entry opens a four-lane editor for Drums, Basses,
Chords and Accents. Select opens the pattern list. More provides editing,
tempo and file commands. Play is explicit. Export uses Android's document
picker. Local projects are separate from exported MIDI files.

## Evidence

Run `python android-launcher/fidelity/build_musicdj_pack.py .` from the
workspace root to verify and copy the four extracted SEM0 banks and the
factory MusicDJ demo. The decoder uses 32 patterns per lane, with one or
more original MIDI subtracks per pattern. The tempo range is 50 to 200 BPM.
The 256-column cap is an Android implementation bound.

`python android-launcher/fidelity/musicdj-native-tests/verify_musicdj.py`
passed 3,797 host checks including MIDI parsing, pattern round trips,
editing and persistence. The API 36 IntegratedAppsDeviceTest loaded the
composer, opened the picker, selected a block and rendered the composer again.

The factory demo comparison found 2,502 matching events and 85 additional
bank events. Original voice selection, sound reproduction, picker positioning,
handset audio focus and file interchange with a physical K770 remain open.
