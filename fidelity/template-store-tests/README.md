# Text template store

Run `python android-launcher/fidelity/template-store-tests/run.py` from the project root
with Python 3 and JDK 17 on PATH. The host test compiles the production store against
an in-memory preferences double and removes the temporary classes afterward.

Legacy `templates.count` and `template.N` bodies stay in place. Optional
`template.title.N` names default to a single-line body preview. Tests cover reopening,
edits, deletion, stale keys and indices, unrelated preferences, and the 30-entry cap.
The 64-unit title and 4000-unit body limits follow SonyEditor's UTF-16 counting.
