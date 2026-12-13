# Message alert chooser

From the checkout root with JDK 17, Android SDK 35 and the packaged Sony assets, run

```
python android-launcher/fidelity/message-tone-view-tests/check.py
python android-launcher/fidelity/message-tone-view-tests/check.py --original
```

The second command also reads the private 240 × 320 LCD identified by
`observed.message-alert` in the offline feature inventory. Its path is
`artifacts/native-offline-apps/cell24-apps/66-text-message-settings.png`.
The adjacent step 67 is the SMS settings list.

## What the LCD shows

The heading reads “Message alert”. The first visible row is “Click”, followed
by “Message alert 1” through “Message alert 6”. The image shows a space before
each numeral, which the inventory transcription omits. Select and Play appear
at the left and right softkeys. The second row has both the highlight and dot.

* The bank icons are 25 × 25 at x=4 and y=68 + 31 × row. Icon 58914 is
  checked and 60983 is empty. All 896 opaque pixels across seven placements
  match after the launcher channel swap and LCD RGB565 quantization.
* The bar starts at (15, 95) and extends through x=214. The last visible
  fill at x=205 is y=126. The shared renderer sizes the theme image to
  200 × 33. Text starts at x=31 with baselines 88 + 31 × row. The original
  shows no horizontal divider below the seventh row.
* The original beveled thumb spans x=232–238 and y=90–262. The capture
  establishes neither the hidden entries nor their order. The Android list
  starts with the seven visible choices and appends the controller's extra
  entries. The shared renderer computes its flat thumb from that list. With
  two test entries appended, the thumb spans y=65–238 at the top and
  y=115–288 at the bottom.

## Host coverage

The check compiles the production view and SonyUi against API 35 with
`javac --release 8`. It reuses the MMS settings host canvas and artwork
loaders to record settled draws, including the default theme highlight, radio
images, title and softkey arguments. Java2D checks that the English rows fit
the 184 px selected text area in the 25 px Sony regular font. Synthetic cases
cover a separate preview cursor, no installed choice, offscreen and appended
choices, translated labels, and a short list with a divider at y=173.

The optional LCD check compares opaque icon pixels and samples the original
bar edges, gap and scrollbar. It does not compare Android glyph rasterization,
animation, or a full rendered framebuffer. Preview playback belongs to the controller.
