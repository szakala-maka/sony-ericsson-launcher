# Picture-message composer

From the project root with JDK 17, run `python -B android-launcher/fidelity/mms-composer-tests/check.py`. Add `--api35` for the installed SDK and production SonyUi. Add `--lcd` in the private workspace to compare opaque bank pixels at the renderer's coordinates with eleven retained original LCDs. The drawing spy checks layout and calls. It does not rasterize Android fonts, wrap paragraphs or verify alpha blending.

Reuse one `MmsComposerView(ui)`. Draw the theme background first and supply the cached current picture or null. The caller owns navigation, preview and both translated softkeys. Pass `-1` for text, `-2` for picture and `0..5` for the raised toolbar. Text and picture use Continue or Save with More. Toolbar focus uses Select with More.

| Index | Launcher action | Bank icon, idle / focused |
|---|---|---|
| 0 | Add picture or Picture options | 62151 / 62150 |
| 1 | Slide | 62157 / 62156 |
| 2 | Add sound | 62153 / 62152 |
| 3 | Camera | 62149 / 62148 |
| 4 | Edit text | 62155 / 62154 |
| 5 | Preview | 62160 / 62159 |

[Original route](../../../docs/k770-offline-messaging-route.md) under `research/offline-messaging-route/runs`

- `mms-local-route-01` frames 090/091 show Add picture and Add video. The launcher retains Slide at index 1. Captions 2–5 follow launcher actions. The selected artwork for those slots is inferred from adjacent bank pairs.
- Writer 109/130 anchor top and bottom text. Frames 141/169 show the one-pixel vertical offset with two slides and both green navigation arrows. Writer 346 and `mms-local-route-cold-02` frame 023 agree below the status bar. Cold 025/039/043 show the picture outline and the offset when editing two lines.
- Sizes estimate one KB of overhead plus rounded-up media and whole KB of UTF-8 text. The original resized draft showed 5KB and later 18KB. The estimate has no effect on sending limits. Other image ratios, longer fields, the sound badge, scrollbar and end-of-text caret are approximations. The input indicators represent the captured English case and T9 appearance.
