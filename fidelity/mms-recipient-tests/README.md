# MMS and voice recipient picker

Run the focused checks from the workspace root with JDK 17 and Android SDK 35 installed.

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File android-launcher/fidelity/mms-recipient-tests/Test-MmsRecipient.ps1 -Api35
```

The JVM tests use the production picker, message rules, contact builder, search and MMS validator. A recording UI, permission double, serial reader and manually drained main queue exercise the lifecycle without a device. The optional `-Api35` step compiles the picker against its real dependencies in a separate output directory. Both steps use the SDK jar.

## Synthetic source for an emulator harness

Pass a non-null `MmsRecipientPicker.Source` to the three-argument constructor. Its synchronous callback runs on the reader thread. The two-argument production constructor uses the device provider when permission is available.

```java
MmsRecipientPicker.Source source = rows -> {
    rows.add(1, 11, "Ada", "+1 (202) 555-0100");
    rows.add(1, 12, "Ada", "2025550101");
    rows.add(2, 21, "Bob", "2025550102");
};
```

Wait for the list and each changed selection to draw before pressing Select.

- Type `232`, Select, Down, Select. The editor should receive `2025550101`.
- Type `0102`, Select. The editor should receive `2025550102`.
- Type `232`, Select, Back. The filtered list should remain. Back again should cancel.
- Pause while choosing Ada's second number, then resume. The full list should appear with no selected recipient returned.
- Type `01029` to get no match, then press Clear to find Bob.

The picker inherits the repository's 5,000-row scan limit and T9 mapping for Latin A–Z. It accepts one optional leading plus and 1–20 digits after shared formatting normalization. Cancellation interrupts the task and discards late results. A platform provider may continue an in-flight query until it returns. Host checks do not verify device permissions, real provider behavior, display pixels or the parent editor.
