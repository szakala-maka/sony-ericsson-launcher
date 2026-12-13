# Accept calls screening checks

Run `python android-launcher/fidelity/accept-service-tests/check.py` with a JDK
supporting `--release 8` and Android SDK platform 35 under `ANDROID_HOME` or
`ANDROID_SDK_ROOT`. The runner compiles the production service and store against
the SDK. It runs that bytecode on the host with synthetic call details, role and
radio doubles, and the AtomicFile double from the adjacent store tests. Only
temporary test settings are written. No device, calls, permissions or network
access are needed.

## Behavior

- The preview checks the saved policy alone. The store accepts 7 to 20 digits
  with an optional leading plus sign and rejects dial instructions. All allows
  every number. None requests silence for a valid number. List first checks
  canonical equality. Android 12 and later use `areSamePhoneNumber` with the
  network country. Android 10 and 11 compare Android E.164 conversions. No
  suffix matching is used. A missing country or failed E.164 conversion leaves
  mixed local and international forms ringing.
- The service screens presented inbound telephone numbers only. It excludes
  self-managed, external, conference, emergency callback and network-identified
  emergency calls. It checks the radio's emergency classification for the
  canonical number and again without a leading plus. Missing services,
  exceptions including denied emergency access, unreadable settings and loss
  of the screening role leave the ringer alone. The service checks the role
  again before returning a positive decision.
- Each callback has a separate response and three-second deadline, leaving
  time within Telecom's five-second window. Two process-wide workers accept
  checks without a queue. A busy pool gets one more handoff after 30 ms.
  Saturation, timeout and teardown return a default
  allow response. A canceled check cannot respond again even if a platform
  lookup ignores interruption. The only optional response flag is silence.
  The service stores no call records.

## Test boundaries

The fixtures test policy, invalid handles, restricted presentation, outgoing
and unknown directions, special call properties, denied or unavailable
emergency checks, role changes, storage errors, overlap, overload, late
completion and teardown. The radio double models synthetic emergency results
and the number comparison double models US fixture numbers. These checks
cannot verify carrier data, Android's actual numbering metadata, role grants,
which details Telecom supplies, Binder delivery or audible device behavior.
