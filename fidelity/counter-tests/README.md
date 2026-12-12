# Call timers and Messages counter

Run `python android-launcher/fidelity/counter-tests/verify_counters.py --api35` from the repository root with API 35 and cached debug shell classes. Omit the option for host tests alone. The tests use doubles for Android services, real language files and the original clock. When B266 is available, the test compares the clock pixels against that capture.

## Device fixture

Use the androidTest counters package and the launcher’s SonyUi on the main thread.

```java
CounterFixture fake = new CounterFixture();
SonyCountersApp app = fake.create(ui);
app.open(SonyCountersApp.CALLS, new Bundle());
app.resume();
```

Wait for `app.ready()` across main-loop turns before drawing. Repeat open and resume with `SonyCountersApp.MESSAGES` for B270. Pause when leaving and destroy when finished. The default fake yields the original zero screens with no Android provider or preference access. Before resume, optionally call `fake.addCall(epochMillis, outgoing, seconds)` or `fake.addMessage(epochMillis, mms)`. Set `fake.fail` for a read error or `fake.granted = false` for the access prompt. LSK increments `fake.requests`. Simulate the result by setting `fake.granted` and calling `app.permissionResult(fake.lastRequest, null, null)`.

- Calls use RSK for More (B267), then optionally Down for Reset outgoing. Select or LSK opens confirmation. Back dismisses More (B268).
- Messages use RSK for reset confirmation. In either confirmation only a fresh LSK (Yes) resets. RSK or Back cancels.
- LSK or Select exits a loaded summary. Root Back returns false to the shell.

## History limits

The summary reflects retained Android history. It can change if other apps remove records. It counts up to 5,000 newest incoming/outgoing call rows and 5,000 each of sent SMS and sent MMS rows. One extra row per query detects truncation, which adds a partial-history notice. Providers may ignore the query limit, so cursor iteration also stops at the extra row. A missing MMS store shows Unavailable if SMS can still be counted.

Last call uses the newest incoming or outgoing record, including zero duration. Total and outgoing timers have independent local reset timestamps. Message reset shares one timestamp for both types. The original picture-message field counts sent MMS requests of any media type. Reading attachments to classify pictures would require extra access to content. SMS counts provider rows, which may represent multipart messages. MMS timestamps have one-second precision, so the entire reset second is excluded. No provider data is changed.

The original captures establish the zero summaries and More menu. Permission, error and local reset confirmation screens are Android adaptations. The clock uses bank 62209 at (9,97) and repeats at 49-pixel intervals. Host checks cover those coordinates and the original labels. Device rendering and live provider behavior require separate verification.
