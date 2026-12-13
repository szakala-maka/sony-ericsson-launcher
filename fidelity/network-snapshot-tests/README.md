# N25 network snapshot checks

Run `python android-launcher/fidelity/network-snapshot-tests/verify_snapshot.py` from the repository root with JDK 17 and Android SDK platform 35 under `ANDROID_SDK_ROOT` or `ANDROID_HOME`.

The verifier compiles the production reader against the SDK with Java 8 compatibility and warnings treated as errors. It then runs the same bytecode with local Android service doubles. The temporary classes are removed after the run.

## Evidence

On 2026-12-13 the command passed both the API 35 compile and the host checks on Windows with JDK 17.0.21. The checks cover

- A single default network read, Wi-Fi, VPN over Wi-Fi, mobile transport, validation and temporary unmetered access.
- No default network, lost capabilities, denied access and missing services.
- SIM, service, radio and mobile data readings, including unsupported data, denied phone access and simulated API 26 and 35 paths.
- Bounded single-line operator names and rejection of sample phone numbers, addresses and numeric identifiers.
- USB charging, full and paused states, AC power, missing battery details and host-device counts without device names.

## Interpretation

The manifest needs `ACCESS_NETWORK_STATE`. Protected service and radio reads use an existing `READ_PHONE_STATE` grant. No permission prompts occur. Android 13 and above use the location-redacted service state query.

Wi-Fi transport and internet validation describe Android's default network. Other networks, Wi-Fi radio settings and end-to-end reachability are outside the sample. USB charging uses the sticky battery status. Host devices are the peripherals visible to Android's USB host API. Neither reading establishes a USB data link to a computer.

This evidence covers host behavior only. Device responses and screen rendering remain unverified here.
