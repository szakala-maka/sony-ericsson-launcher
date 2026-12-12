package dev.k770.nativeui.profiles;

import dev.k770.nativeui.OriginalLanguage;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

public final class ProfileDomainTest {
    private static int checks;
    private static void check(boolean value, String label) { checks++; if (!value) throw new AssertionError(label); }
    private interface Checked { void run() throws Exception; }
    private static void refuses(Checked action, String label) throws Exception {
        try { action.run(); throw new AssertionError(label); } catch (IOException | IllegalArgumentException expected) { checks++; }
    }
    static final class Fake implements ProfileApply.Device {
        ProfileModel.Values values = new ProfileModel.Values(2, 4, 1);
        boolean fixed, dnd = true, stored = true, vibrator = true, audio = true, coupled, ignoreMode, failVibration, refuseRollback;
        int reads;
        final List<String> writes = new ArrayList<>();
        Runnable readHook, volumeHook;
        @Override public ProfileApply.Snapshot read() {
            reads++; if (readHook != null) readHook.run();
            return new ProfileApply.Snapshot(values, 0, 7, fixed, dnd, stored, vibrator, audio);
        }
        @Override public void volume(int value) {
            writes.add("volume:" + value); values = values.volume(value);
            if (coupled) values = values.mode(0);
            if (volumeHook != null) volumeHook.run();
        }
        @Override public void mode(int value) {
            writes.add("mode:" + value); if (!ignoreMode) values = values.mode(value);
        }
        @Override public void vibration(int value) {
            writes.add("vibration:" + value);
            if (refuseRollback && value == 1) throw new SecurityException("Synthetic rollback denial");
            values = values.vibration(value);
            if (failVibration) { failVibration = false; throw new SecurityException("Synthetic denial after mutation"); }
        }
    }
    private static ProfileApply.Result apply(Fake fake, ProfileModel.Values target) { return ProfileApply.apply(fake, target, () -> true); }
    private static void denied(Fake fake, ProfileModel.Values target, String label) {
        ProfileApply.Result result = apply(fake, target);
        check(!result.success && fake.writes.isEmpty() && !result.rollbackAttempted, label);
    }
    public static void main(String[] args) throws Exception {
        OriginalLanguage language;
        try (InputStream input = Files.newInputStream(Paths.get(args[0]))) { language = OriginalLanguage.read(input); }
        String[] order = {"Normal", "Meeting", "In car", "Outdoors", "Handsfree", "Home", "Office"};
        for (int i = 0; i < order.length; i++) {
            check(ProfileModel.originalName(i).equals(order[i]), "Original observed order " + i);
            check(language.slot(ProfileModel.NAME_SLOTS[i]).text.equals(order[i]), "Actual original LNG name " + i);
        }
        ProfileModel.Values baseline = new ProfileModel.Values(2, 4, 1);
        ProfileModel.Catalog initial = ProfileModel.Catalog.initial(baseline, 42);
        for (ProfileModel.Profile profile : initial.profiles()) check(profile.values.equals(baseline), "No invented per-profile defaults");
        ProfileModel.Catalog custom = initial.replace(initial.profile(5).rename("Synthetic Home").values(new ProfileModel.Values(0, 1, 0))).applied(5);
        check(custom.profile(5).name.equals("Synthetic Home") && initial.profile(5).name.equals("Home"), "Immutable rename");
        check(custom.replace(custom.profile(5).values(baseline)).lastApplied == -1, "Editing applied profile clears stale history");
        check(custom.reset().profile(5).name.equals("Home") && custom.reset().profile(5).values.equals(baseline)
            && custom.reset().baselineTime == 42 && custom.reset().lastApplied == -1, "Reset all local data to captured baseline");
        refuses(() -> initial.profile(0).rename("Other"), "Normal rename refused");
        refuses(() -> initial.profile(1).rename(" "), "Blank rename refused");
        refuses(() -> initial.profile(1).rename("two\nlines"), "Control text refused");
        refuses(() -> initial.profile(1).rename("\ud800"), "Unpaired surrogate refused");
        check(initial.profile(1).rename("A \ud83d\ude00").name.equals("A \ud83d\ude00"), "Paired Unicode accepted");
        refuses(() -> new ProfileModel.Values(3, 0, 0), "Invalid mode refused");
        refuses(() -> new ProfileModel.Values(2, -1, 0), "Invalid volume refused");
        refuses(() -> new ProfileModel.Values(2, 1, 2), "Invalid vibration refused");
        byte[] encoded = ProfileStore.encode(custom); ProfileModel.Catalog decoded = ProfileStore.decode(encoded);
        check(decoded.lastApplied == 5 && decoded.profile(5).name.equals("Synthetic Home") && decoded.profile(5).values.equals(new ProfileModel.Values(0, 1, 0)), "Versioned round trip");
        check(decoded.baseline.equals(baseline) && decoded.baselineTime == 42, "Baseline survives encode/decode");
        byte[] damaged = encoded.clone(); damaged[30] ^= 1;
        refuses(() -> ProfileStore.decode(damaged), "Corruption refused");
        refuses(() -> ProfileStore.decode(Arrays.copyOf(encoded, encoded.length - 1)), "Truncation refused");
        refuses(() -> ProfileStore.decode(Arrays.copyOf(encoded, encoded.length + 1)), "Trailing byte refused");
        byte[] future = encoded.clone(); future[7] = 2;
        refuses(() -> ProfileStore.decode(future), "Future version refused");
        Path directory = Files.createTempDirectory("sony-profile-storage-test-"); Path file = directory.resolve("profiles.bin");
        try {
            ProfileStore store = new ProfileStore(file.toFile()); check(store.load() == null, "Missing store is distinguishable");
            store.save(custom); check(new ProfileStore(file.toFile()).load().profile(5).name.equals("Synthetic Home"), "Fresh store instance reads retained data");
            byte[] committed = Files.readAllBytes(file);
            ProfileStore failed = new ProfileStore(file.toFile(), pending -> { throw new IOException("Synthetic interruption before replace"); });
            refuses(() -> failed.save(initial), "Interrupted save reported");
            check(Arrays.equals(committed, Files.readAllBytes(file)), "Interrupted save preserves committed bytes");
            check(!Files.exists(directory.resolve("profiles.bin.pending")), "Interrupted pending file removed");
            Files.write(file, damaged); refuses(store::load, "Corrupt on-disk state refused");
            check(Arrays.equals(damaged, Files.readAllBytes(file)), "Malformed storage preserved");
            Files.write(file, new byte[16385]); refuses(store::load, "Oversize store refused without reset");
        } finally { Files.deleteIfExists(file); Files.deleteIfExists(directory); }

        Fake fake = new Fake(); ProfileModel.Values target = new ProfileModel.Values(1, 2, 0);
        ProfileApply.Result result = apply(fake, target);
        check(result.success && fake.values.equals(target) && fake.reads >= 3, "Apply observes final combined state");
        check(fake.writes.equals(Arrays.asList("volume:2", "vibration:0", "mode:1")), "Only requested changes, mode last");
        fake = new Fake(); result = apply(fake, fake.values);
        check(result.success && fake.writes.isEmpty(), "Already-matching profile is read-only");
        fake = new Fake(); fake.stored = false; denied(fake, target, "Stored access denial before ANY audio write");
        fake = new Fake(); fake.audio = false; denied(fake, target, "Audio permission preflight");
        fake = new Fake(); fake.dnd = false; denied(fake, target.mode(0), "Silent DND transition preflight");
        fake = new Fake(); fake.dnd = false; denied(fake, target.mode(2).volume(0), "Zero-volume mute may change DND; preflight before writing");
        fake = new Fake(); fake.dnd = false; check(apply(fake, target).success, "Sound/vibrate transition does not unnecessarily require DND enrollment");
        fake = new Fake(); fake.fixed = true; denied(fake, target, "Fixed-volume preflight");
        fake = new Fake(); denied(fake, target.volume(8), "Device volume range preflight");
        fake = new Fake(); fake.vibrator = false; denied(fake, target, "Missing vibrator mode preflight");
        fake = new Fake(); fake.values = baseline.vibration(-1); denied(fake, target, "Absent original setting cannot be safely restored");
        fake = new Fake(); fake.values = baseline.vibration(-1); result = apply(fake, target.vibration(-1));
        check(result.success && fake.writes.stream().noneMatch(s -> s.startsWith("vibration:")), "Unknown target preserves absent setting");
        fake = new Fake(); fake.coupled = true; result = apply(fake, target);
        check(result.success && fake.values.equals(target), "Volume-induced ringer transition corrected before final readback");
        fake = new Fake(); fake.failVibration = true; result = apply(fake, target);
        check(!result.success && result.accessRequired && result.rollbackAttempted && result.restored && fake.values.equals(baseline), "Setter mutated then threw; all prior values restored and read back");
        check(result.message.contains("not atomic") && result.message.contains("previous values verified"), "Partial apply and rollback honestly reported");
        fake = new Fake(); fake.failVibration = true; fake.refuseRollback = true; result = apply(fake, target);
        check(!result.success && result.rollbackAttempted && !result.restored && result.message.contains("could not all be verified"), "Rollback denial never claims restored success");
        check(fake.values.mode == 2 && fake.values.volume == 4, "Remaining rollback steps attempted despite vibration denial");
        fake = new Fake(); fake.ignoreMode = true; result = apply(fake, target);
        check(!result.success && result.rollbackAttempted && result.restored, "OEM no-op readback triggers rollback");
        AtomicBoolean permitted = new AtomicBoolean(false); fake = new Fake(); result = ProfileApply.apply(fake, target, permitted::get);
        check(fake.reads == 0 && fake.writes.isEmpty() && !result.success, "Canceled queued action does not touch device");
        permitted.set(true); fake = new Fake(); fake.volumeHook = () -> permitted.set(false);
        result = ProfileApply.apply(fake, target, permitted::get);
        check(!result.success && result.rollbackAttempted && result.restored && fake.values.equals(baseline), "Lifecycle cancellation after first write rolls back");
        permitted.set(true); fake = new Fake(); final Fake finalRead = fake;
        fake.readHook = () -> { if (finalRead.reads == 3) permitted.set(false); };
        result = ProfileApply.apply(fake, target, permitted::get);
        check(!result.success && result.rollbackAttempted && result.restored, "Cancellation during final readback cannot claim success");
        System.out.println("PASS " + checks + " profile model, actual LNG, persistence and apply-policy host checks; synthetic device only");
    }
}
