# Video dialer host checks

Run `python android-launcher/fidelity/video-dialer-tests/check.py` from the repository root.
Use a JDK with `--release 8` and Android SDK platform 35 under `ANDROID_HOME`
or `ANDROID_SDK_ROOT`. The script compiles VideoDialer against the platform jar
and runs that bytecode with host doubles for API levels 26 through 35.

The tests cover number validation, passive account status, launcher exclusion,
system handler selection, emergency checks, a changed target, launch refusal
and the exact intent. They make no device requests.

## Integration limits

- Pass the original input to `number`. It accepts ASCII spaces, periods, parentheses
  and hyphens as formatting. Only pass its nonempty canonical result to `open`.
- Account status requires existing phone-state access. An enabled tel account can
  report video support without currently advertising video calling. Neither flag
  guarantees carrier service or recipient support. Status is informational.
- Android 10 and later must identify the system dialer. On Android 8 and 9 the
  helper requires a unique eligible external system handler. Ambiguous results,
  package visibility restrictions or unavailable emergency checks can prevent launch.
  Emergency detection depends on platform rules, with additional checks for 112 and 911.
- A successful return only confirms that Android accepted the dialer intent.
  The dialer may ignore the video hint. These tests cannot verify vendor handling,
  real package visibility, device emergency lists or network availability.
