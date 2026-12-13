package android.media;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** Host-only source of synthetic, deliberately unaligned reads. */
public class AudioRecord {
    public static final class Plan {
        public int rate = 8000, minimum = 4096, state = 1, recording = 3;
        public boolean denyStart, stall, readError, pauseConstruction, throwCleanup;
        public short[] data = {}, scratch;
        public final CountDownLatch constructed = new CountDownLatch(1);
        public final CountDownLatch resume = new CountDownLatch(1);
        public final CountDownLatch exhausted = new CountDownLatch(1);
        public final CountDownLatch released = new CountDownLatch(1);
        public int starts, stops, releases, offset;
    }

    public static volatile Plan next;
    public static Thread main;
    private final Plan plan = next;

    private static void worker() {
        if (Thread.currentThread() == main) throw new AssertionError("Audio call on main");
    }

    private static void await(CountDownLatch latch) {
        try {
            if (!latch.await(10, TimeUnit.SECONDS)) throw new AssertionError("Recorder timeout");
        } catch (InterruptedException error) { throw new AssertionError(error); }
    }

    public static int getMinBufferSize(int rate, int channels, int encoding) {
        worker();
        if (channels != 16 || encoding != 2) throw new AssertionError("Expected mono PCM16");
        return next.rate == rate ? next.minimum : -2;
    }

    public AudioRecord(int source, int rate, int channels, int encoding, int bytes) {
        worker();
        if (source != 1 || rate != plan.rate || channels != 16 || encoding != 2
                || bytes < plan.minimum || bytes < rate / 5) throw new AssertionError("Recorder format");
        plan.constructed.countDown();
        if (plan.pauseConstruction) await(plan.resume);
    }

    public int getState() { return plan.state; }
    public int getRecordingState() { return plan.recording; }
    public void startRecording() {
        worker();
        plan.starts++;
        if (plan.denyStart) throw new SecurityException();
    }

    public int read(short[] dst, int start, int size) {
        worker();
        plan.scratch = dst;
        int n = Math.min(Math.min(size, 137), plan.data.length - plan.offset);
        if (n > 0) {
            System.arraycopy(plan.data, plan.offset, dst, start, n);
            plan.offset += n;
            return n;
        }
        plan.exhausted.countDown();
        if (plan.stall) await(plan.released);
        return plan.readError || plan.released.getCount() == 0 ? -3 : 0;
    }
    public void stop() {
        worker();
        plan.stops++;
        if (plan.throwCleanup) throw new IllegalStateException();
    }
    public void release() {
        worker();
        plan.releases++;
        plan.released.countDown();
        if (plan.throwCleanup) throw new IllegalStateException();
    }
}
