# v0.3.2-shell-preview

Adds an alternative Shizuku connection for ROMs where permission is granted but
the separate settings service never starts.

After startup failure/timeout, the launcher probes Android's settings service
directly through the already-authorized Shizuku Binder. It does not start ADB,
command executables or a new privileged application process. Connecting only
reads a value. Successful recovery shows **settings compatibility mode**.

Compatibility mode supports the validated stored system settings: brightness,
timeout, rotation, key sounds/vibration, automatic time/time zone and lock delay.
Writes require matching real readback. **Privileged radio toggles, manual clock/
time-zone changes and APN queries remain unsupported in compatibility mode.**
Android/OEM restrictions still apply; this does not promise every setting works
on the F22 or make the remaining firmware apps complete.

Validation:17 direct settings checks and28 existing Back/connection recovery
checks passed on API26 using Shizuku13.6.0.r1086.2650830c. This includes a real
direct privileged brightness write/readback/restoration and recovery when the
separate service deliberately never connects. App/test assembly, lint and APK
v2 signature verification passed. Actual Qin F22/Android11 validation is pending.

Install over the existing build, open **System access → Shizuku → Connect**,
and allow it to try compatibility mode if normal service startup times out.

APK SHA256: `1342747d50959d5d7ecbe7011e4c5a40503422911ff6858a735ebc524e9863b2`.
