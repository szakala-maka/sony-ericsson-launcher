# Android app alert checks

Run `python verify_alerts.py` from this directory with JDK 17 on PATH and Android SDK platform 35 under `ANDROID_SDK_ROOT` or `ANDROID_HOME`.

The verifier compiles the service against API 35 with Java 8 compatibility and a minimal stand-in for the shell's preferences accessor. It checks which notification and preference members the bytecode uses, then runs the same service bytecode with synthetic Android classes. No device or notification access is needed.

The checks cover the API 26 component match and newer access API, default-off selection, profile and package isolation, filtered posts, ranking changes, immutable counts, distinct arrivals, edits, removal, configuration changes, revocation, reconnect and cleanup. The host checks cannot verify Android binding, callback delivery or the settings UI.

The service is registered in the launcher's process with the Android notification listener action and `android.permission.BIND_NOTIFICATION_LISTENER_SERVICE` on the service. Call `subscribe` on the main thread at start or resume and `unsubscribe` on stop. Use `refresh` if returning from access settings while still subscribed. Changes to `app-alerts` and `alert-packages` trigger a silent refresh automatically. The framework supplies the opaque keys used to recognize edits. Only immutable per-package counts and an arrival flag reach subscribers.
