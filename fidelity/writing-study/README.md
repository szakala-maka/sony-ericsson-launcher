# K770 writing controls

Run `python -B android-launcher/fidelity/writing-study/verify.py` with NumPy and Pillow.
This read-only test uses the sibling editor study's decoder, 44 original frames and
11 original bank records pinned in `sources.sha256`. It needs no device, guest or build.
Paths below are relative to `artifacts/native-offline-exhaustive/` unless stated.
Numbered steps mean `step-NNN.png`. Coordinates are 240Ã—320, zero-based, with
exclusive right/bottom. Origins include the asset's transparent margins.

## Controls and modes

| Visible control | Firmware ID | Asset origin | Exact opaque pixels |
|---|---|---|---:|
| Unchecked | 58912 or 58913 | 4,68 + 31 Ã— row | 256 |
| Checked | 58916 | 4,68 + 31 Ã— row | 268 |
| Radio set | 58914 | 18,90 + 31 Ã— row | 128 |
| Radio clear | 60983 | 18,90 + 31 Ã— row | 128 |
| Spell word book | 60188 | 10,80 | 3462 |
| A / a / Aa / 123 | 60324 / 60318 / 60323 / 60314 | 128,76 small or 138,32 SMS | 600 |
| T9 | 60322 | 159,76 small or 169,32 SMS | 600 |

Checks and radios are 25Ã—25, the book 110Ã—80 and indicators 30Ã—24. Each replay
compares every alpha-255 pixel after swapping bank R/B and flooring to RGB565
then expanding to 8 bits per channel. 58912 and 58913 have identical bytes.
These are visual matches. Requested alias, alpha composition and symbolic
names remain unresolved. Numeric and uppercase A are verified in small editors
only. No SMS numeric body or SMS suggestion popup is assumed from Notes.

## Observations

- General > Language > Writing language in `artifacts/native-offline-settings/third/`
  shows English, Turkish, Russian, Arabic, Ukrainian, Standard abc, 123...
  with Unmark / Save. 076 and 079 have all seven checked. 077 shows Turkish
  cleared during a transition, so only English is pixel-tested there. In 078
  English and Turkish are clear, focus is Russian. See
  `docs/k770-offline-settings-checks.md` for Save and reopen.
- In `settings-finish-ui-reference-05/`, `sms-hash-held.png` shows six languages
  through Standard abc, English set, Select. `text-input-final-01/` 008 agrees.
  009 starts at Turkish and highlights Standard abc with no visible radio set.
  014 starts at Russian with Standard abc set. 015 highlights English with
  Standard abc still set. Scroll thumb spans y82â€“241 or y110â€“269 at x219.
  010 and 016 briefly show Standard and English. `alarms-deep-retry/` 094â€“097
  shows the chooser, 123... highlighted, 123... banner and numeric 2.
- SMS `more-selection.png` highlights Writing options. `writing-options.png`
  lists Writing language, Dictionary (T9), disabled My words, Next word pred.,
  Suggestions, with Select / Info. `dictionary-options.png` has On set.
  `dictionary-off.png` and `sms-off-first-letter.png` show Aa then a, with
  720 plain pixels in the former T9 rectangle. In
  `artifacts/native-offline-editors/first/` 69â€“70 the cursor moves to Off
  while On stays set. The same distinction holds for Next word pred. in
  `pim-deep-01/` 096â€“098. Selection alone does not establish persistence.
- In `pim-deep-01/`, 102â€“105 show Spell word, WA, Added to My words,
  and return to Note. 143â€“149 show enabled My words, WA with Edit / Delete,
  Spell word changing WA to WAd, WAd in the list and return to Test after
  deletion. The prior run lost its action report. Sequence interpretation
  follows `docs/k770-offline-deep-pim.md` and its saved outcomes.
- Notes candidates in 106, 108 and 134 share black bounds [76,114,164,204).
  The 76Ã—29 selected area starts at (77,115), RGB (148,145,148). Two more rows
  use (213,210,213). In 134 the Test / Vest / Vert ink boxes are
  [79,120,127,136), [77,149,129,165), [77,178,128,194). The track fills
  [153,115,162,202) with (180,182,213), thumb [154,116,161,166). In
  `text-input-final-01/` 022 Be / Ad / Cd has a shorter thumb. 017 fil / dil
  has no track and a divider [96,187,135,188). The captures establish layout,
  not a prediction algorithm or a firmware ID for the panel.


## Android preview 0.15.0

Run `display.DisplayDeviceTest` on an isolated launcher fixture. Export
`files/display-checks/keys-*.png` at native size, then run
`python -B compare_device.py <export-folder>` with Pillow and NumPy in
the original research workspace. The public Android-only source tree
does not include the guest LCD archive.

| Android frame | Matching opaque icon pixels | Differences across the full crop |
| --- | ---: | ---: |
| Writing language, seven marked | 1,876 of 1,876 | 7,591 of 52,080 |
| English and Turkish unmarked | 1,852 of 1,852 | 7,587 of 52,080 |
| Held # picker | 768 of 768 | 5,425 of 50,055 |
| Writing options | No icons compared | 6,237 of 49,020 |

The original bank and guest agree under the study's RGB565 conversion.
Frame crops include Android font rasterization, panel edges, scrollbar,
wallpaper and different underlying editor states. My words remains usable
when empty so the user can add a spelling. The original shows it disabled.
The Android default is prediction off. The captured dictionary had On set.

The API 36 run dispatches short and repeated physical key events and verifies
saved marks, filtered picker, cancellation, short # cycling, literal digits,
predictive greetings in five languages, correction, word selection,
My words add/edit/delete, editor restoration and Notes. It does not send.
11 samples at 45 ms intervals gave 11 distinct reveal frames. 11 samples
at 20 ms intervals gave 10 distinct picker frames. The release GIF uses
these Android frames with added reading pauses. The frame counts establish
visible motion on Android. They do not measure physical handset cadence.
The offline guest showed a staggered Messaging list entry and delayed
Write new divider. The guest did not reach a live Notes editor on this run.

Focused overflowing rows pause for one second, travel at 50 LCD pixels
per second, hold the far endpoint for 800 ms and return. This timing is
inferred. The host checks cover the endpoints, selection reset, unchanged
short labels and disabled motion. The renderer honors Android animation
settings. Text movement is limited to plain original menus, tab labels,
the Android apps list and shared SonyUi.list rows.

## Input limitations

See [keypad tables](../keypad-letters-tests/README.md) and
[local prediction](../word-index-tests/README.md). A small starter list
works while a background thread indexes the original language pack.
Following words come from consecutive words in those strings. Only the
first eight distinct successors are offered. Typed messages are never
training input. My words stores up to 512 explicit spellings per language
in private preferences. Words are folded to lowercase. Reopening an
editor retains the visible text and discards transient suggestion menus.
Mixed bidirectional cursor positions and selection spans still need work.
The original T9 data, candidate order, animations in other applications
and physical long-press thresholds remain open.
