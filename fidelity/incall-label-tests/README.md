# K770i voice call labels and keys

Run `.venv\Scripts\python.exe android-launcher\fidelity\incall-label-tests\verify.py`
from the repository root with a JDK on PATH. The host test compiles the production
decoder and label helper for Java 8 with a minimal SonyUi double. It checks each
mapped slot and alias against en, ar, az, ru, tr and uk in
`native-shell/src/main/assets/sony/fs/tpa/preset/system/language`, changing the
pack on the same helper. It also checks missing text, I/O errors, unmapped input
and the English key hints. No device or live call is involved.

## Key evidence

The numbers below refer to decoded en.lng slots and printed pages of the
Sony Ericsson K770i User's Guide. The linked viewer is two pages ahead.

- [Pages 13](https://www.manualslib.com/manual/163763/Sony-Ericsson-K770i.html?page=15)
  [and 14](https://www.manualslib.com/manual/163763/Sony-Ericsson-K770i.html?page=16)
  describe the delete key and side volume buttons. During a call, volume up/down
  changes earpiece volume. When ringing, either volume button or # silences
  the ringtone (7335). Two quick presses of a volume button reject (7339).
- [Page 19](https://www.manualslib.com/manual/163763/Sony-Ericsson-K770i.html?page=21)
  specifies **Answer** (848) and **Busy** (850). Use Busy for incoming rejection.
  Slot 7339 also mentions No, but the model-specific guide says Busy for both
  first and second calls. The separate Reject label (2254) is available.
- Hold C to mute until the icon appears (7333). Hold C again or select
  **More → Turn on mic.** (7348) to resume. The voice call menu supplies
  Turn off mic. / Turn on mic. (925/926), Turn on speaker / Turn off speaker
  (923/921). Page 19 confirms **More → Turn on speaker**.
- [Page 26](https://www.manualslib.com/manual/163763/Sony-Ericsson-K770i.html?page=28)
  describes **More → Hold** (2163) and **More → Switch** (2165). A waiting
  call beeps. Answer holds the first call, Busy continues it, and Replace
  active call (6156) ends it and takes the second. Join calls (3296) and
  Transfer call (7320) are separate actions.
- [Page 27](https://www.manualslib.com/manual/163763/Sony-Ericsson-K770i.html?page=29)
  gives **End call → Yes** to resume a held call and **End call → No** to
  end both. The bank includes Retrieve call? (6182).

## Limits of the evidence

The guide establishes actions, not exact softkey positions, menu order or
timings. Slot matches document available wording. They do not prove which
resource the original firmware displayed in every state.

- On hold uses Holding call (902), the closest English call status found.
  Call ended (5818) occurs among push-to-talk resources. Its Azerbaijani
  entry is one space, so the helper falls back to the English request.
- Calling (617) and Connecting (1737) avoid embedded Ukrainian line breaks
  in duplicate slots 619 and 1006. End call (2198) uses the shorter softkey
  form compared with 2199. Unknown (995) and Withheld (997) match call history.
- Android-specific terms such as Calling account pass through unchanged.
  The helper only supplies text. Hardware behavior was researched separately
  from testing the label lookup.
