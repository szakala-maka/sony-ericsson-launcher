# Factory picture messages

Run `python android-launcher/fidelity/stock-mms-tests/run.py` from the repository
root with Python 3 and JDK 17. The test reads the English originals under
`artifacts/android-launcher/fidelity-resources/extracted-v3/original-fs/tpa/system/messaging/templates/`.
It compiles the production loader and model with a host-only AssetManager,
checks the slides against the original SMIL and media, and verifies that edits
to one draft leave the next draft unchanged.

Call `StockMms.load(assets, index)` from the MMS package. Index 0 selects
`Good morning` (4000 and 4500 ms), and 1 selects `Good night` (4000 and 4000 ms).
Each call returns a fresh, unaddressed Draft with the original title as subject.
Both slides use `media` for the JPEG. Only the first has AMR in `audio`.

Package each folder unchanged under `sony/fs/tpa/system/messaging/templates/`.
The loader checks exact lengths and a SHA-256 over the following files in order
before applying the fixed layout from the verified SMIL.

    mms.smil  title.txt  Slide1.jpg  Slide1.txt  Slide1.amr  Slide2.jpg  Slide2.txt

Invalid indices and missing, truncated, oversized or altered files raise
`IOException`. The host tests exercise each failure without changing the originals.
