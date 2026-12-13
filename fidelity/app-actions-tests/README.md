# Android app actions host checks

Run `python android-launcher/fidelity/app-actions-tests/check.py` from the repository
root with a JDK supporting `--release 8` and SDK platform 35 under `ANDROID_HOME`
or `ANDROID_SDK_ROOT`. The runner compiles AppActions against android.jar, then
runs that bytecode with synthetic LauncherApps data in a temporary directory.

The fixtures check current-user package and activity scope, dynamic, manifest
and pinned shortcuts, enabled state, label cleanup, loss of host access, service
failures and launch-time changes. The service deliberately returns mismatched
rows even for an ID-specific request. Only the matching fresh shortcut can start.

The list contains at most 16 distinct IDs, ordered by rank, label and ID.
Short and long labels use at most 64 and 160 UTF-16 units respectively.
IDs stay opaque. A rank change alone allows launch. Changes to either displayed
string require a fresh selection.

These checks do not exercise Android's permission grants, Binder, actual shortcut
publication, app launches or UI lifecycle. They cannot rule out a publisher
changing an action between the final check and Android starting it.
