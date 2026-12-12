package dev.k770.nativeui.profiles;

import android.graphics.Canvas;
import android.os.Bundle;
import android.os.Handler;
import dev.k770.nativeui.SonyApp;
import dev.k770.nativeui.SonyUi;
import java.lang.reflect.Field;
import java.nio.file.*;
import java.util.Arrays;
import java.util.concurrent.*;

/** Real controller/editor over test-only Android stubs and a synthetic audio device. */
public final class ProfileControllerTest {
    private static int checks;
    private static void check(boolean value, String label) { checks++; if (!value) throw new AssertionError(label); }
    private static Object field(Object owner, String name) throws Exception {
        Field field = owner.getClass().getDeclaredField(name); field.setAccessible(true); return field.get(owner);
    }
    private static ExecutorService worker(SonyProfilesApp app) throws Exception { return (ExecutorService) field(app, "worker"); }
    private static void settle(SonyProfilesApp app) throws Exception {
        worker(app).submit(() -> {}).get(10, TimeUnit.SECONDS); Handler.drain();
        check(!(Boolean) field(app, "busy"), "Bounded worker completed");
    }
    private static void key(SonyProfilesApp app, int key) { app.key(key, 0, 0); }
    private static void draw(SonyProfilesApp app) throws Exception { app.draw(new Canvas()); }
    private static void choose(SonyProfilesApp app, SonyUi ui, String prefix) throws Exception {
        draw(app); int target = -1;
        for (int i = 0; i < ui.rows.size(); i++) if (ui.rows.get(i).startsWith(prefix)) { target = i; break; }
        check(target >= 0, "Visible command " + prefix);
        int index = ui.selected;
        while (index < target) { key(app, SonyApp.DOWN); index++; }
        while (index > target) { key(app, SonyApp.UP); index--; }
        key(app, SonyApp.SELECT);
    }
    public static void main(String[] args) throws Exception {
        Path directory = Files.createTempDirectory("sony-profile-controller-"); Path file = directory.resolve("profiles.bin");
        SonyUi ui = new SonyUi(); ProfileDomainTest.Fake device = new ProfileDomainTest.Fake(); ProfileStore store = new ProfileStore(file.toFile());
        SonyProfilesApp app = new SonyProfilesApp(ui, store, device);
        try {
            check(app.appId().equals("profiles"), "Stable module registration id");
            check(!app.open("Sound_SetSilentMode_Id", new Bundle()) && !app.open("selectprofile_id", new Bundle()), "Only exact original profile route accepted");
            check(app.open("SelectProfile_Id", new Bundle()), "Original route accepted"); app.resume(); settle(app); draw(app);
            check(ui.rows.equals(Arrays.asList("Normal", "Meeting", "In car", "Outdoors", "Handsfree", "Home", "Office")), "Seven original rows in exact order");
            check(device.writes.isEmpty() && store.load().lastApplied == -1, "Open and initial baseline persistence never apply");
            choose(app, ui, "Meeting"); draw(app);
            check(ui.left.equals("Apply") && ui.body.contains("firmware defaults are not known"), "Profile selection opens honest explicit Apply review");
            key(app, SonyApp.RSK); check(device.writes.isEmpty(), "Cancel selection is read-only");
            key(app, SonyApp.RSK); choose(app, ui, "View and edit"); choose(app, ui, "Silent mode"); choose(app, ui, "Silent"); settle(app);
            check(store.load().profile(1).values.mode == 0 && device.writes.isEmpty(), "Editing saves local values without audio changes");
            key(app, SonyApp.LSK); choose(app, ui, "Meeting");
            app.key(SonyApp.LSK, 0, 1); check(device.writes.isEmpty(), "Repeated accept key cannot apply");
            key(app, SonyApp.LSK); settle(app); draw(app);
            check(device.values.mode == 0 && store.load().lastApplied == 1 && ui.body.contains("Applied and read back"), "Only explicit Apply changes device and saves verified history");
            int writeCount = device.writes.size(); key(app, SonyApp.LSK); key(app, SonyApp.RSK); choose(app, ui, "Rename"); draw(app);
            for (int i = 0; i < 7; i++) key(app, SonyApp.CLEAR);
            for (char c : "Synthetic".toCharArray()) app.key(0, c, 0);
            key(app, SonyApp.LSK); settle(app);
            check(store.load().profile(1).name.equals("Synthetic") && device.writes.size() == writeCount, "Physical editor rename persists without applying");
            key(app, SonyApp.LSK); key(app, SonyApp.RSK); choose(app, ui, "Reset profiles"); draw(app);
            check(ui.body.contains("all local profiles") && ui.body.contains("captured Android baseline"), "Reset scope and adaptation shown before confirmation");
            key(app, SonyApp.RSK); check(store.load().profile(1).name.equals("Synthetic"), "Reset No preserves data");
            choose(app, ui, "Reset profiles"); key(app, SonyApp.LSK); settle(app);
            check(store.load().profile(1).name.equals("Meeting") && store.load().profile(1).values.mode == 2 && device.writes.size() == writeCount,
                "Reset Yes restores all LOCAL profiles and leaves actual silent device unchanged");
            key(app, SonyApp.LSK); key(app, SonyApp.UP); key(app, SonyApp.RSK); choose(app, ui, "Rename"); draw(app);
            check(ui.body.contains("Normal profile name cannot be changed"), "Normal Rename remains unavailable");
            key(app, SonyApp.LSK); choose(app, ui, "View and edit"); choose(app, ui, "Increasing ring"); draw(app);
            check(ui.body.contains("no native Android implementation"), "Unsupported original field is honest native explanation");
            app.pause(); app.resume(); settle(app); draw(app);
            check(device.writes.size() == writeCount && ui.rows.size() == 7, "Resume reloads read-only root without replay");

            // Hold the worker, queue Apply, then pause before the operation starts.
            choose(app, ui, "Meeting"); CountDownLatch blocked = new CountDownLatch(1), release = new CountDownLatch(1);
            worker(app).submit(() -> { blocked.countDown(); try { if (!release.await(10, TimeUnit.SECONDS)) throw new AssertionError("Latch timeout"); }
                catch (InterruptedException interrupted) { throw new AssertionError(interrupted); } });
            check(blocked.await(5, TimeUnit.SECONDS), "Worker reached bounded queue blocker");
            key(app, SonyApp.LSK); Bundle saved = app.save(); app.pause(); release.countDown();
            worker(app).submit(() -> {}).get(10, TimeUnit.SECONDS); Handler.drain();
            check(device.writes.size() == writeCount && saved.size() == 1, "Paused queued Apply cancels; saved state contains selection only");
            app.restore(saved); app.resume(); settle(app); draw(app);
            check(device.writes.size() == writeCount && ui.rows.size() == 7 && ui.left.equals("Select"), "Restore cannot reopen confirmation or replay Apply");
            app.destroy(); check(worker(app).isShutdown(), "Destroy shuts down owned worker");

            // A fresh Activity/controller reads persisted edits and shows native access denial.
            ProfileModel.Catalog next = store.load(); next = next.replace(next.profile(1).values(new ProfileModel.Values(1, 2, 0))); store.save(next);
            SonyUi secondUi = new SonyUi(); ProfileDomainTest.Fake secondDevice = new ProfileDomainTest.Fake(); secondDevice.stored = false;
            SonyProfilesApp second = new SonyProfilesApp(secondUi, new ProfileStore(file.toFile()), secondDevice);
            try {
                second.open("SelectProfile_Id", new Bundle()); settle(second); choose(second, secondUi, "Meeting"); key(second, SonyApp.LSK); settle(second); draw(second);
                check(secondUi.left.equals("Access") && secondUi.body.contains("System settings access is required") && secondDevice.writes.isEmpty(),
                    "Denial visible natively before any audio mutation");
                check(secondUi.opened.isEmpty(), "Permission/setup never opened automatically");
                key(second, SonyApp.LSK); check(secondUi.opened.equals("ShellSetup"), "Explicit Access opens shared Sony setup");
                second.resume(); settle(second); check(secondDevice.writes.isEmpty(), "Returning from Access never retries failed Apply");
            } finally { second.destroy(); }
            // Corrupt local state remains untouched, with no silent baseline reset or Apply.
            byte[] corrupt = {1, 2, 3}; Files.write(file, corrupt);
            SonyUi thirdUi = new SonyUi(); SonyProfilesApp third = new SonyProfilesApp(thirdUi, new ProfileStore(file.toFile()), secondDevice);
            try {
                third.open("SelectProfile_Id", new Bundle()); settle(third); draw(third);
                check(thirdUi.rows.contains("Read error") && Arrays.equals(corrupt, Files.readAllBytes(file)) && secondDevice.writes.isEmpty(),
                    "Corrupt store preserved and presented as read error");
            } finally { third.destroy(); }
        } finally { app.destroy(); Files.deleteIfExists(file); Files.deleteIfExists(directory); }
        System.out.println("PASS " + checks + " native profiles controller/editor/lifecycle host checks; Android stubs and synthetic device only");
    }
}
