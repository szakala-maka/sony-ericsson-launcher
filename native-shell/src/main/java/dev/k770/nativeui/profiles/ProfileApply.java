package dev.k770.nativeui.profiles;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

/** Explicit Apply transaction policy; platform operations are never atomic. */
final class ProfileApply {
    interface Device {
        Snapshot read() throws Exception;
        void volume(int value) throws Exception;
        void mode(int value) throws Exception;
        void vibration(int value) throws Exception;
    }
    static final class Snapshot {
        final ProfileModel.Values values;
        final int minimum, maximum;
        final boolean fixedVolume, dndAccess, storedAccess, vibrator, audioAccess;
        Snapshot(ProfileModel.Values values, int minimum, int maximum, boolean fixedVolume,
                 boolean dndAccess, boolean storedAccess, boolean vibrator, boolean audioAccess) {
            this.values = values; this.minimum = minimum; this.maximum = maximum;
            this.fixedVolume = fixedVolume; this.dndAccess = dndAccess; this.storedAccess = storedAccess; this.vibrator = vibrator; this.audioAccess = audioAccess;
        }
    }
    static final class Result {
        final boolean success, accessRequired, rollbackAttempted, restored;
        final String message;
        final Snapshot observed;
        Result(boolean success, boolean accessRequired, boolean rollbackAttempted, boolean restored, String message, Snapshot observed) {
            this.success = success; this.accessRequired = accessRequired; this.rollbackAttempted = rollbackAttempted;
            this.restored = restored; this.message = message; this.observed = observed;
        }
    }
    static String preflight(Snapshot before, ProfileModel.Values target) {
        if (target.volume < before.minimum || target.volume > before.maximum) return "Ring volume is outside this device's range.";
        if (before.fixedVolume && target.volume != before.values.volume) return "This Android device has fixed ring volume.";
        if (target.mode == 1 && !before.vibrator || target.vibration == 1 && !before.vibrator)
            return "Android reports no vibrator. This profile cannot enable vibration.";
        boolean audioChange = target.mode != before.values.mode || target.volume != before.values.volume;
        if (audioChange && !before.audioAccess) return "Modify audio settings access is required. No settings were changed.";
        boolean muteVolumeChange = target.volume != before.values.volume && (target.volume == 0 || before.values.volume == 0);
        if (audioChange && (before.values.mode == 0 || target.mode == 0 || muteVolumeChange) && !before.dndAccess)
            return "Do Not Disturb access is required for this mute/silent-mode transition. Open Access, then return and press Apply again.";
        if (target.vibration >= 0 && target.vibration != before.values.vibration) {
            if (before.values.vibration < 0) return "Android did not report the call-vibration setting. Its previous value cannot be restored safely; no changes were made.";
            if (!before.storedAccess) return "System settings access is required for call vibration. Open Access to allow Modify system settings or connect authorized Shizuku, then press Apply again.";
        }
        return null;
    }
    static Result apply(Device device, ProfileModel.Values target, BooleanSupplier permitted) {
        Snapshot before = null, after = null; boolean attempted = false, vibrationAttempted = false;
        try {
            check(permitted); before = device.read(); check(permitted);
            String refusal = preflight(before, target);
            if (refusal != null) return new Result(false, refusal.contains("access is required"), false, true, refusal, before);
            if (target.volume != before.values.volume) { check(permitted); attempted = true; device.volume(target.volume); }
            if (target.vibration >= 0 && target.vibration != before.values.vibration) {
                check(permitted); attempted = true; vibrationAttempted = true; device.vibration(target.vibration);
            }
            // Volume setters may also change ringer mode; set mode last, then read all three together.
            check(permitted); after = device.read();
            check(permitted);
            if (after.values.mode != target.mode) { check(permitted); attempted = true; device.mode(target.mode); }
            check(permitted); after = device.read();
            check(permitted);
            if (!target.matches(after.values)) throw new IllegalStateException("Android did not retain all requested values.");
            return new Result(true, false, false, false,
                "Applied and read back.\n" + ProfileModel.describe(after.values) +
                "\nAndroid applies these settings separately. Call vibration behavior remains dependent on the device.", after);
        } catch (Exception failure) {
            String message = detail(failure); boolean access = failure instanceof SecurityException;
            if (!attempted || before == null) return new Result(false, access, false, true, "No setting writes were attempted.\n" + message, before);
            List<String> errors = new ArrayList<>();
            // Attempt every restoration even if an earlier setter failed after changing its value.
            final Snapshot original = before;
            restore(() -> device.volume(original.values.volume), "ring volume", errors);
            if (vibrationAttempted) restore(() -> device.vibration(original.values.vibration), "call vibration", errors);
            restore(() -> device.mode(original.values.mode), "ringer mode", errors);
            boolean restored = false;
            try { after = device.read(); restored = before.values.equals(after.values); }
            catch (Exception readFailure) { errors.add("Readback: " + detail(readFailure)); after = null; }
            String report = "Apply did not complete.\n" + message + "\nRollback attempted: " +
                (restored ? "previous values verified." : "previous values could not all be verified. Check Device values.");
            for (String error : errors) report += "\n" + error;
            if (after != null) report += "\nNow:\n" + ProfileModel.describe(after.values);
            report += "\nSystem changes are not atomic.";
            return new Result(false, access, true, restored, report, after);
        }
    }
    private interface Step { void run() throws Exception; }
    private static void restore(Step step, String name, List<String> errors) {
        try { step.run(); } catch (Exception error) { errors.add("Restore " + name + ": " + detail(error)); }
    }
    private static void check(BooleanSupplier permitted) { if (!permitted.getAsBoolean()) throw new IllegalStateException("Apply canceled because the profile screen is no longer active."); }
    private static String detail(Exception error) { return error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage(); }
}
