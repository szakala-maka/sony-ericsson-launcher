# SMS draft View and template Preview

Run `python -B android-launcher/fidelity/message-reader-tests/check.py` from the emulator root with JDK 17. Add `--api35` to compile the production renderer against SonyUi and the installed SDK. Add `--lcd` in the private workspace to check the original compressed PPMs directly. The host drawing spy rounds advances from the packaged Sony regular TTF. It checks wrapping, Unicode boundaries, line endings, cache reuse, extreme scroll requests, a 40,001-character body and drawing geometry. It does not verify Android rasterization.

Reuse one `MessageReader(ui)`. Draw the theme background and status bar separately. Reset scroll when opening a different item and keep the returned line index.

```java
scroll = reader.draw(c, "", recipient + "\n" + date + "\n" + body, scroll, edit, more);
scroll = reader.draw(c, templateTitle, body, scroll, ok, "");
```

The caller supplies localized labels. The original shows “(no recipient)” and “04-Dec-2026 01:38” above the draft, and “Template” above the preview. Only the body scrolls.

## Retained LCD evidence

- [Final local coverage](../../../docs/k770-offline-coverage-final-local.md) identifies the same 195-glyph body in draft and template. In `research/offline-final-local-native/runs/final-local-02`, draft frames 257, 259 and 261 have white paper from y=96 to 289 and thumb spans [97,250), [122,275), [136,289). Template frames 309 and 311 start at y=64 with spans [65,273) and [81,289). The nine-pixel track starts at x=231. Full rows contain 20 digits at 11-pixel intervals and a 24-pixel line pitch.
- [SMS counter study](../../../docs/k770-offline-sms-counter-native.md) identifies saved drafts of 145 and 161 glyphs. In `research/offline-sms-counter-native/runs/sms-counter-near-end-01`, frames 160 and 195 have 21 digits per full row and no scrollbar.

The observed scroll displacements are 0, 32 and 48 px for the draft, and 0 and 16 px for the template. Intermediate snapping to 16 px, percentage-based thumb sizing and placement, track blending and word breaks for other messages are inferred. The reader always aligns the final row to the bottom on overflow.
