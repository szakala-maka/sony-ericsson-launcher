# Hardware key host tests

From this directory run `python run.py` with Python 3, JDK 17 on PATH and
`ANDROID_HOME` or `ANDROID_SDK_ROOT` pointing to an SDK with platform 35.

The runner compiles the production helper against Android 35 with Java 8
language and library checks. It then uses SDK constants, a simulated KeyEvent
and in-memory preferences to exercise all targets, defaults, legacy aliases,
conflicts, scan codes, numpad locks and event metadata. Actual device key
delivery and Unicode lookup require Android.

Each `keypad.alias.<target>` integer holds a positive Android keycode or the
negative scan code of an UNKNOWN key. A softkey falls back to its legacy
`left-key` or `right-key` until changed or cleared. Reset removes only these
bindings. No event history is stored.
