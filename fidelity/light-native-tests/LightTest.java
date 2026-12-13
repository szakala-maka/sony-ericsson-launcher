package dev.k770.nativeui.light;

import dev.k770.nativeui.OriginalIcon;
import dev.k770.nativeui.OriginalLanguage;
import dev.k770.nativeui.light.LightBackend.State;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import static dev.k770.nativeui.light.LightSession.*;

public final class LightTest {
    private static void check(boolean ok, String label) {
        if (!ok) throw new AssertionError(label);
    }

    private static final class Fake implements LightBackend, Timer {
        Listener listener;
        Runnable alarm;
        int starts, stops;
        State immediate;
        boolean releaseFailed;

        public void start(Listener callback) {
            starts++;
            listener = callback;
            if (immediate != null) callback.onState(immediate);
        }
        public void stop() {
            stops++;
            if (releaseFailed) throw new IllegalStateException("lost");
        }
        public void schedule(Runnable action, long millis) {
            check(alarm == null && millis == 60_000L, "one minute after acquisition");
            alarm = action;
        }
        public void cancel(Runnable action) { if (alarm == action) alarm = null; }
    }

    private static void modes() {
        Fake fake = new Fake();
        fake.immediate = State.ON;
        LightSession session = new LightSession(fake, fake, MINUTE, () -> {});
        session.select(OFF);
        check(fake.starts == 0 && fake.stops == 0 && session.checked() == OFF, "idle Off");
        session.select(TIMED);
        check(session.checked() == TIMED && fake.alarm != null, "synchronous ON");
        session.select(STEADY);
        check(session.checked() == STEADY && fake.alarm == null, "cancel expiry");
        session.select(TIMED);
        session.select(TIMED);
        check(fake.starts == 1 && fake.stops == 0, "change mode without toggling");
        fake.alarm.run();
        check(session.checked() == OFF && fake.stops == 1 && fake.alarm == null, "expired");
        session.select(STEADY);
        session.select(OFF);
        session.stop();
        check(fake.starts == 2 && fake.stops == 2 && session.checked() == OFF, "explicit Off once");
        session.select(TIMED);
        session.stop();
        session.stop();
        check(fake.stops == 3 && fake.alarm == null, "pause and destroy");
        fake.releaseFailed = true;
        session.select(STEADY);
        session.select(OFF);
        check(session.state() == State.UNAVAILABLE, "report release failure");
        session.stop();
        check(fake.stops == 4, "never retry after losing ownership");
    }

    private static void asynchronous() {
        Fake fake = new Fake();
        LightSession session = new LightSession(fake, fake, MINUTE, () -> {});
        session.select(TIMED);
        check(session.pending() && fake.alarm == null, "wait for acquisition");
        LightBackend.Listener old = fake.listener;
        session.stop();
        session.select(STEADY);
        session.select(TIMED);
        old.onState(State.ON);
        check(fake.starts == 2 && session.pending() && fake.alarm == null, "ignore cancelled request");
        fake.listener.onState(State.ON);
        check(session.checked() == TIMED && fake.alarm != null, "latest mode on acquisition");
        fake.listener.onState(State.IN_USE);
        check(session.checked() == OFF && session.state() == State.IN_USE && fake.alarm == null, "loss");
        session.stop();
        for (State result : new State[]{State.IN_USE, State.UNAVAILABLE, State.DENIED}) {
            fake.immediate = result;
            session.select(TIMED);
            check(session.state() == result && session.checked() == OFF && !session.pending(), "failed start");
            session.stop();
        }
        check(fake.stops == 1, "no release after refusal or ownership loss");
        session.permissionResult(false);
        check(session.state() == State.DENIED, "denied after dialog pause");
        session.permissionResult(true);
        check(fake.starts == 5 && session.state() == null && !session.pending(), "grant does not activate");
    }

    private static void assets(Path sony) throws Exception {
        int[] slots = {3571, 5462, 2244, 2242, 2270, 2976, 2250, 296, 3018, 5101};
        String[] english = {"Light", "On for 1 minute", "On", "Off", "Select", "Back",
                "Please wait", "Busy", "Not available", "No access"};
        for (String tag : new String[]{"en", "ar", "az", "ru", "tr", "uk"}) {
            Path file = sony.resolve("fs/tpa/preset/system/language/" + tag + ".lng");
            OriginalLanguage lng = OriginalLanguage.parse(Files.readAllBytes(file));
            for (int i = 0; i < slots.length; i++) {
                String text = lng.slot(slots[i]).text;
                check(!text.trim().isEmpty() && (!tag.equals("en") || english[i].equals(text)), tag + " " + slots[i]);
            }
        }
        for (int id : new int[]{60122, 58914, 60983}) {
            OriginalIcon icon = OriginalIcon.decode(Files.readAllBytes(sony.resolve("bank/" + id + ".icn")));
            check(icon.width == 25 && icon.height == 25, "icon " + id);
        }
    }

    public static void main(String[] args) throws Exception {
        modes();
        asynchronous();
        assets(Paths.get(args[0]));
        System.out.println("PASS Light modes, expiry, cancellation, ownership loss, permission, six LNG packs and icons");
    }
}
