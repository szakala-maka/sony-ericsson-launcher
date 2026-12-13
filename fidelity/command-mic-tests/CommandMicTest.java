package dev.k770.nativeui.phone;

import android.app.Activity;
import android.media.AudioRecord;
import android.media.AudioRecord.Plan;
import android.os.Handler;
import java.util.Arrays;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

public final class CommandMicTest {
    private static final Activity activity = new Activity();
    private static final CommandMic mic = new CommandMic(activity) {};

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private static final class Result implements CommandMic.Listener {
        int elapsed, levels, peak, terminal;
        short[] pcm;

        private void callback() {
            check(Thread.currentThread() == AudioRecord.main, "Off-main callback");
            check(terminal == 0, "Callback after terminal");
        }
        public void level(int ms, int value) {
            callback();
            check(ms > elapsed && ms <= 4000 && value >= 0 && value <= 32768, "Meter bounds");
            elapsed = ms;
            peak = value;
            levels++;
        }
        public void done(short[] data) {
            callback();
            check(data != null && data.length > 0, "Empty success");
            pcm = data;
            terminal++;
        }
        public void failed(String reason) {
            callback();
            check(reason != null && !reason.isEmpty(), "Missing error");
            terminal++;
        }
        void expect(short[] expected) throws InterruptedException {
            pump(() -> terminal == 1);
            check(Arrays.equals(pcm, expected), "Incorrect PCM or completion");
        }
        void silent() {
            check(terminal == 0 && levels == 0, "Stale callback");
        }
    }

    private static void pump(BooleanSupplier ready) throws InterruptedException {
        long start = System.nanoTime();
        while (!ready.getAsBoolean()) {
            check(System.nanoTime() - start < TimeUnit.SECONDS.toNanos(7), "Callback timeout");
            Runnable task = Handler.queue.poll(100, TimeUnit.MILLISECONDS);
            if (task != null) task.run();
        }
    }
    private static void await(CountDownLatch latch) throws InterruptedException {
        check(latch.await(2, TimeUnit.SECONDS), "Recorder timeout");
    }
    private static Result start(Plan plan) {
        AudioRecord.next = plan;
        Result result = new Result();
        mic.start(result);
        return result;
    }
    private static void released(Plan plan) throws InterruptedException {
        await(plan.released);
        check(plan.stops.get() == 1 && plan.releases.get() == 1, "Cleanup count");
    }
    private static void rejected() throws InterruptedException {
        Plan plan = new Plan();
        start(plan).expect(null);
        check(plan.constructed.getCount() == 1, "Recorder opened while disallowed");
    }
    private static void guards() throws InterruptedException {
        activity.denied = true; rejected(); activity.denied = false;
        activity.finishing = true; rejected(); activity.finishing = false;
        activity.destroyed = true; rejected(); activity.destroyed = false;
        activity.unfocused = true; rejected(); activity.unfocused = false;
        activity.lock.keyguard = true; rejected(); activity.lock.keyguard = false;
        activity.lock.device = true; rejected(); activity.lock.device = false;
        activity.lock = null; rejected(); activity.lock = new android.app.KeyguardManager();
        Plan plan = new Plan();
        plan.data = new short[] { 1 };
        Result result = start(plan);
        await(plan.exhausted);
        mic.finish();
        released(plan);
        activity.lock.keyguard = true;
        result.expect(null);
        activity.lock.keyguard = false;
    }
    private static void failures() throws InterruptedException {
        Plan invalid = new Plan();
        invalid.minimum = -2;
        start(invalid).expect(null);
        check(invalid.constructed.getCount() == 1, "Bad minimum accepted");
        for (int i = 0; i < 4; i++) {
            Plan plan = new Plan();
            if (i == 0) plan.state = 0;
            if (i == 1) plan.denyStart = true;
            if (i == 2) plan.recording = 1;
            if (i == 3) {
                plan.data = new short[] { 4 };
                plan.readError = true;
            }
            plan.throwStop = plan.throwRelease = true;
            start(plan).expect(null);
            released(plan);
        }
        Plan empty = new Plan();
        Result result = start(empty);
        await(empty.exhausted);
        mic.finish();
        result.expect(null);
        released(empty);
    }
    private static void manual() throws InterruptedException {
        Plan plan = new Plan();
        plan.data = new short[] { 1, -2, Short.MIN_VALUE, Short.MAX_VALUE, 0 };
        Result result = start(plan);
        await(plan.exhausted);
        pump(() -> result.peak != 0);
        check(result.elapsed >= 90 && result.elapsed < 1000 && result.peak == 32768, "First peak");
        int levels = result.levels;
        pump(() -> result.levels > levels);
        check(result.peak == 0, "Peak did not reset");
        mic.finish();
        mic.finish();
        result.expect(plan.data);
        released(plan);
    }
    private static void cap() throws InterruptedException {
        Plan plan = new Plan();
        plan.data = new short[65000];
        for (int i = 0; i < plan.data.length; i++) plan.data[i] = (short) i;
        start(plan).expect(Arrays.copyOf(plan.data, 64000));
        released(plan);
    }
    private static void cancellation() throws InterruptedException {
        Plan constructing = new Plan();
        constructing.pauseConstruction = true;
        Result first = start(constructing);
        await(constructing.constructed);
        mic.cancel();
        constructing.resume.countDown();
        released(constructing);
        check(constructing.starts.get() == 0, "Started after cancellation");
        cap(); // Drain the cancelled session's completion.
        first.silent();

        Plan replaced = new Plan();
        replaced.stall = true;
        Result superseded = start(replaced);
        await(replaced.exhausted);
        cap();
        released(replaced);
        superseded.silent();

        Plan blocked = new Plan();
        blocked.stall = true;
        Result second = start(blocked);
        await(blocked.exhausted);
        // Keep the main queue paused until both level and completion are pending.
        Runnable level = Handler.queue.poll(2, TimeUnit.SECONDS);
        check(level != null, "Missing meter");
        mic.finish();
        released(blocked);
        Runnable terminal = Handler.queue.poll(2, TimeUnit.SECONDS);
        check(terminal != null, "Missing completion");
        mic.cancel();
        level.run();
        terminal.run();
        activity.denied = true;
        Result denied = start(new Plan());
        activity.denied = false;
        cap(); // Replacement must discard the queued rejection as well.
        second.silent();
        denied.silent();
    }
    private static void deadline() throws InterruptedException {
        Plan plan = new Plan();
        plan.stall = true;
        plan.data = new short[] { -5, 6 };
        long before = System.nanoTime();
        Result result = start(plan);
        await(plan.exhausted);
        check(plan.released.await(6, TimeUnit.SECONDS), "Deadline depends on main or read");
        long ms = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - before);
        check(ms >= 3900 && ms < 5500, "Deadline ms " + ms);
        result.expect(plan.data);
        released(plan);
        check(result.levels >= 20 && result.levels <= 40, "Meter cadence");
    }

    public static void main(String[] args) throws InterruptedException {
        AudioRecord.main = Thread.currentThread();
        guards();
        failures();
        manual();
        cap();
        cancellation();
        deadline();
        System.out.println("PASS CommandMic guards, errors, PCM, meter, limits, cancellation and stalled read");
    }
}
