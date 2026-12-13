# Passive MMS network checks

From the repository root run `python android-launcher/fidelity/mms-network-tests/verify_network.py` with JDK 17 and Android SDK platform 35 under `ANDROID_SDK_ROOT` or `ANDROID_HOME`.

The verifier compiles the production reader against API 35 with Java 8 compatibility and warnings treated as errors. It then runs that bytecode against local Android service doubles. Temporary classes stay inside this directory and are removed after the run. The API 35 compile and 72 host checks passed on Windows with JDK 17.

## Decision and limits

- Only an explicit, active, ready SIM matching the default data subscription is eligible. API 30+ also checks the active data and scoped manager IDs and requires a registered cellular packet service. Earlier releases lack the active data ID query, so only slot zero on a single-phone device is eligible.
- The scoped phone must have service and connected cellular data. The default route must be cellular. Wi-Fi, VPN, absent service, permission failures, contradictory readings and detected SIM or route changes yield `UNKNOWN`. A separate MMS route might still be usable in these cases.
- API 28+ checks suspension and roaming on the route. API 33+ requests service state without location. API 34+ also checks network-reported registration and roaming. API 35 rejects satellite service and conflicts in visible route subscription IDs. An empty ID set can reflect redaction, so SIM attribution then relies on the telephony checks.
- The reader uses existing phone-state and network-state grants. It never prompts, requests a network or initiates a transfer. A snapshot cannot guarantee that conditions will remain unchanged or predict carrier billing. The caller must keep automatic retrieval disabled for `UNKNOWN`.
- Tests simulate API 26 through 35, including conflicting roaming reports, missing service, permission revocation and route or SIM changes. They do not establish device behavior, carrier routing or end-to-end MMS delivery.
