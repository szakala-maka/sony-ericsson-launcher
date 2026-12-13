package dev.k770.nativeui.media;

import android.app.Activity;
import android.app.KeyguardManager;
import android.media.AudioRecord;
import android.media.AudioRecord.Plan;
import android.os.Handler;
import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

public final class SongMicTest {
    private static final Activity activity = new Activity();
    private static final SongMic mic = new SongMic(activity);

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private static final class Result implements SongMic.Listener {
        int elapsed, levels, peak, terminal;
        short[] pcm;

        private void callback() {
            check(Thread.currentThread() == AudioRecord.main, "Off-main callback");
            check(terminal == 0, "Callback after terminal");
        }
        public void level(int ms, int value) {
            callback();
            check(ms > elapsed && ms <= 6000 && value >= 0 && value <= 32768, "Meter bounds");
            elapsed = ms;
            peak = value;
            levels++;
        }
        public void done(short[] data) {
            callback();
            check(data != null && data.length > 0 && data.length <= 48000, "Invalid PCM length");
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
            check(System.nanoTime() - start < TimeUnit.SECONDS.toNanos(3), "Callback timeout");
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
        check(plan.stops == 1 && plan.releases == 1, "Cleanup count");
    }
    private static short[] pending() throws ReflectiveOperationException {
        // Retain a test-only reference so cancellation must actually erase queued PCM.
        Field current = SongMic.class.getDeclaredField("current");
        current.setAccessible(true);
        Object capture = current.get(mic);
        Field samples = capture.getClass().getDeclaredField("samples");
        samples.setAccessible(true);
        return (short[]) samples.get(capture);
    }
    private static void erased(short[] samples) {
        for (short value : samples) check(value == 0, "PCM retained");
    }
    private static Plan full() {
        Plan plan = new Plan();
        plan.data = new short[48200];
        for (int i = 0; i < plan.data.length; i++) plan.data[i] = (short) (i * 13 + 1);
        return plan;
    }
    private static void rejected() throws InterruptedException {
        Plan plan = new Plan();
        start(plan).expect(null);
        check(plan.constructed.getCount() == 1, "Recorder opened while disallowed");
    }
    private static void guards() throws Exception {
        activity.denied = true; rejected(); activity.denied = false;
        activity.finishing = true; rejected(); activity.finishing = false;
        activity.destroyed = true; rejected(); activity.destroyed = false;
        activity.unfocused = true; rejected(); activity.unfocused = false;
        activity.lock.keyguard = true; rejected(); activity.lock.keyguard = false;
        activity.lock.device = true; rejected(); activity.lock.device = false;
        activity.lock = null; rejected(); activity.lock = new KeyguardManager();

        Plan plan = full();
        Result result = start(plan);
        released(plan);
        short[] queued = pending();
        activity.lock.keyguard = true;
        result.expect(null);
        erased(queued);
        activity.lock.keyguard = false;

        Plan blocked = new Plan();
        blocked.stall = true;
        Result listening = start(blocked);
        await(blocked.exhausted);
        activity.denied = true;
        listening.expect(null);
        released(blocked);
        activity.denied = false;
    }
    private static void failures() throws Exception {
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
            plan.throwCleanup = true;
            Result result = start(plan);
            short[] samples = pending();
            result.expect(null);
            released(plan);
            erased(samples);
        }
    }
    private static void formats() throws InterruptedException {
        Plan plan = full();
        Result result = start(plan);
        result.expect(Arrays.copyOf(plan.data, 48000));
        released(plan);
        mic.cancel();
        check(result.pcm[0] == 1, "Caller lost ownership");
        Arrays.fill(result.pcm, (short) 0);

        for (int rate : new int[] { 16000, 48000, 44100 }) {
            Plan fallback = new Plan();
            fallback.rate = rate;
            fallback.minimum = 64;
            fallback.data = new short[rate * 6];
            short[] expected = new short[48000];
            // Alternating 10 ms intervals line up at all supported rates.
            for (int i = 0; i < 600; i++) {
                short value = i % 2 == 0 ? Short.MIN_VALUE : Short.MAX_VALUE;
                Arrays.fill(fallback.data, i * rate / 100, (i + 1) * rate / 100, value);
                Arrays.fill(expected, i * 80, (i + 1) * 80, value);
            }
            if (rate == 16000) {
                fallback.data[0] = 4;
                fallback.data[1] = -8;
                expected[0] = -2;
            }
            Result converted = start(fallback);
            converted.expect(expected);
            released(fallback);
            Arrays.fill(converted.pcm, (short) 0);
        }
    }
    private static void cancellation() throws Exception {
        Plan constructing = new Plan();
        constructing.pauseConstruction = true;
        Result first = start(constructing);
        await(constructing.constructed);
        mic.cancel();
        constructing.resume.countDown();
        released(constructing);
        check(constructing.starts == 0, "Started after cancellation");
        rejectedAfterCancel();
        first.silent();

        Plan blocked = new Plan();
        blocked.data = new short[] { Short.MIN_VALUE, 6 };
        blocked.stall = true;
        Result superseded = start(blocked);
        await(blocked.exhausted);
        short[] samples = pending();
        erased(blocked.scratch);
        Runnable meter = Handler.queue.poll(2, TimeUnit.SECONDS);
        check(meter != null, "Missing meter");
        Plan replacement = full();
        Result last = start(replacement);
        meter.run();
        released(blocked);
        erased(samples);
        last.expect(Arrays.copyOf(replacement.data, 48000));
        Arrays.fill(last.pcm, (short) 0);
        superseded.silent();

        Plan queued = full();
        Result second = start(queued);
        released(queued);
        Runnable completion = Handler.queue.poll(2, TimeUnit.SECONDS);
        check(completion != null, "Missing queued completion");
        short[] data = pending();
        check(data[0] == 1, "Missing queued PCM");
        mic.cancel();
        mic.cancel();
        erased(data);
        completion.run();
        rejectedAfterCancel();
        second.silent();
    }

    private static void rejectedAfterCancel() throws InterruptedException {
        activity.denied = true;
        Result denied = start(new Plan());
        activity.denied = false;
        Plan replacement = full();
        Result last = start(replacement);
        last.expect(Arrays.copyOf(replacement.data, 48000));
        Arrays.fill(last.pcm, (short) 0);
        denied.silent();
    }
    private static void deadline() throws Exception {
        Plan plan = new Plan();
        plan.data = new short[] { Short.MIN_VALUE, 6 };
        plan.stall = true;
        long before = System.nanoTime();
        Result result = start(plan);
        await(plan.exhausted);
        short[] samples = pending();
        pump(() -> result.peak != 0);
        check(result.peak == 32768 && result.elapsed >= 100, "Signed peak");
        pump(() -> result.peak == 0);
        check(plan.released.await(8, TimeUnit.SECONDS), "Deadline depends on main or read");
        long ms = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - before);
        check(ms >= 5900 && ms < 7800, "Deadline ms " + ms);
        result.expect(plan.data);
        released(plan);
        erased(samples);
        Arrays.fill(result.pcm, (short) 0);
        check(result.levels >= 20 && result.levels <= 60, "Meter cadence");
    }

    public static void main(String[] args) throws Exception {
        AudioRecord.main = Thread.currentThread();
        guards();
        failures();
        formats();
        cancellation();
        deadline();
        System.out.println("PASS SongMic guards, errors, PCM, rate conversion, cancellation, wiping, meter and deadline");
    }
}
