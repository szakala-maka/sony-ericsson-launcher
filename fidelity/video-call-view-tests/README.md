# Video call LCD evidence

Run `python -B android-launcher/fidelity/video-call-view-tests/check.py` from the repository root with JDK 17 and Android API 35 available through ANDROID_HOME or ANDROID_SDK_ROOT. Temporary classes stay under this directory. The script compiles the production view with `javac --release 8`, then recompiles it with recording UI and drawing doubles. It uses the real SonyEditor, icon, language, symbol and PNG decoders.

## Original resources

The packaged `sony/fs/tpa/preset/system/menu/menu.ml` declares `MultimediaTelephony` under Organizer with the internal link, title `MENU_MMT_TXT` (3642), left icon `LIST_MENU_VIDEO_CALL_ICN` and shortcut `RN_SHORTCUT_LIST_VT_ICN`. The two video icons have byte-identical bank records. The checks resolve the symbols through `sony/linked/text.tbl` and `icons.tbl` and decode the numbered `sony/bank` files.

| Use in this view | Original symbol | Bank ID | Pixels |
| --- | --- | ---: | --- |
| Enter number and review | LIST_MENU_VIDEO_CALL_ICN | 60455 | 25×25 |
| Shortcut comparison | RN_SHORTCUT_LIST_VT_ICN | 61038 | 25×25 |
| Contacts | RN_SHORTCUT_LIST_PHONEBOOK_ICN | 61031 | 25×25 |
| Video apps | ORGANIZER_MENU_APPLICATIONS_ICN | 60885 | 25×25 |
| Info | INFORMATION_ICN | 60313 | 26×24 |

## LCD observations and adaptations

The retained LCDs in `artifacts/native-offline-apps/apps-interactive` show Video call in the second Organizer row. The entry is dim in `34-organizer-list.png`. In `35-organizer-second.png` the selector moves to that row and the left key reads Info. In each frame all 294 opaque pixels of 60455 match at (4,99) after the shell's icon channel swap and RGB565 expansion.

The four actions use SonyUi.securityRows with the original 31-pixel pitch. The numeric field uses SonyUi.smallEditor with the 110×80 phone illustration 60185 and the shared numeric indicator 60314. In `artifacts/native-offline-exhaustive/pim-followup-01/step-794.png` the original contact number editor matches all 2,573 opaque phone pixels at (10,80) and 600 indicator pixels at (128,76). Video call uses its own title and omits the contact field caption.

No active Video call interior was verified. The menu choices, editor reuse and review layout are Android adaptations. The controller supplies the translated titles, rows and keys. The Android confirmation warning and empty-label fallback are English. Review fits the entire number on one line and shortens only an overlong dialer label. The view handles no launches or calls.

## Host results

The API 35 compilation passed. The host checks passed for all four selections in six LNG packs, cursor positions including out-of-range values for lengths 0 through 21, short and full numbers, the dialer label and warning bounds. The four LCD comparisons matched 3,761 opaque pixels total. Private LCD checks report a skip when their capture directories are absent. Java AWT estimates advances with the packaged Sony regular font. These checks cover arguments to the shared menu and editor, plus review drawing. Android rasterization, device input and controller behavior remain outside this suite.
