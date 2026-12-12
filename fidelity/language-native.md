# K770 original language packs

`SonyLanguagePack.load(assets, tag)` returns an `OriginalLanguage` for exactly
`ar`, `az`, `ru`, `tr` or `uk`. It reads the pinned byte count plus one EOF
probe from `sony/fs/tpa/preset/system/language/<tag>.lng` and verifies SHA-256
before decoding. Unknown tags, missing files, changed bytes and invalid
structures raise `IOException`. Keep English on its existing verified path.
Use the English index to locate English text and the selected pack to decode
the resulting ID.

## What matches

The six files under
`artifacts/android-launcher/fidelity-resources/extracted-v3/original-fs/tpa/preset/system/language/`
have 8,898 resource entries each. ID 0 is empty. Long strings point to extra
words after the resource entries. Those words and compressed bit offsets vary
by language. Only the resource IDs transfer between packs.

| Tag | Name in original | Bytes | Extra words | Menu strings differing from English | Phone language (3736) | Tips and tricks (3790) |
|---|---|---:|---:|---:|---|---|
| en | English | 154598 | 21 | 0/300 | Phone language | Tips and tricks |
| ar | العربية | 157726 | 21 | 290/300 | لغة الهاتف | النصائح والحيَل |
| az | Azərbaycan dili | 158754 | 27 | 289/300 | Telefonun dili | Məsləh. və fəndlər |
| ru | Русский | 173753 | 24 | 289/300 | Язык телефона | Советы |
| tr | Türkçe | 167162 | 25 | 286/300 | Telefon dili | İpuçları ve hileler |
| uk | Українська | 186553 | 34 | 287/300 | Мова телефону | Поради та підказки |

The original MAIN table resolves `MENU_LANGUAGE_TXT` to 3606,
`MENU_SET_LANGUAGE_TXT` to 3736, `MENU_SETTINGS_TXT` to 3741,
`MENU_SUG_TXT` to 3757 and `MENU_TT_TXT` to 3790. Prefer the actual symbol
where available. English “Settings” also occurs at 3652 for email. Russian
distinguishes “Параметры” (3741) from “Параметры э/п” (3652).

All 33 strings in the tips group (7321–7353) differ from English in each
translation. The first and last tutorial headings are 7328 and 7326.
English line breaks cannot be applied by word count across languages.
For example, Arabic 7331 has two spaces in “أسماء/أرقام>الخيارات> الاتصال السريع”,
too few for the English four-word break.

**Azerbaijani exception.** ID 8897 is “Last label.” in the other five files.
The original Azerbaijani entry requests 11 units starting at bit 980127,
with only 49 bits before the index. Decoding it raises `EOFException`.
The parser keeps this boundary intact. No menu or tip references this ID.
All six files have contiguous decoded extents through ID 8896.

## Host verification

Run `python android-launcher/fidelity/language-native-tests/verify_packs.py`
with Python 3, a JDK supporting `--release 8`, the extracted originals and
the packaged assets. The test compiles a host-only AssetManager stub, compares
the source and packaged bytes, resolves 300 original menu symbols and checks
their English labels. It checks every translated resource boundary, exact
sample translations, the terminal exception, and rejection of missing,
oversized, truncated, modified and unsupported packs.

The decoded reference digests came from a separate Python bit reader over
the extracted originals. Each digest covers the concatenated UTF-16LE text
in ID order, each string followed by one UTF-16 NUL, including the empty
first slot and excluding the unreadable Azerbaijani terminal entry.
These checks cover resource identity and decoding. Visual layout, shaping
and right-to-left navigation require separate UI checks.
