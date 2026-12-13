package android.media;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

public class AudioRecord {
    public static class Plan {
        public int minimum = 4096, state = 1, recording = 3;
        public boolean denyStart, throwStop, throwRelease, stall, readError, pauseConstruction;
        public short[] data = {};
        public final CountDownLatch constructed = new CountDownLatch(1);
        public final CountDownLatch resume = new CountDownLatch(1);
        public final CountDownLatch exhausted = new CountDownLatch(1);
        public final CountDownLatch released = new CountDownLatch(1);
        public final AtomicInteger starts = new AtomicInteger(), stops = new AtomicInteger();
        public final AtomicInteger releases = new AtomicInteger();
    }

    public static volatile Plan next;
    public static Thread main;
    private final Plan plan = next;
    private int offset;

    private static void worker() {
        if (Thread.currentThread() == main) throw new AssertionError("Audio call on main");
    }

    private static void await(CountDownLatch latch) {
        try {
            if (!latch.await(8, TimeUnit.SECONDS)) throw new AssertionError("Stuck recorder");
        } catch (InterruptedException error) { throw new AssertionError(error); }
    }

    public static int getMinBufferSize(int rate, int channels, int encoding) {
        worker();
        if (rate != 16000 || channels != 16 || encoding != 2) throw new AssertionError("Format");
        return next.minimum;
    }

    public AudioRecord(int source, int rate, int channels, int encoding, int bytes) {
        worker();
        if (source != 6 || rate != 16000 || channels != 16 || encoding != 2 || bytes < plan.minimum)
            throw new AssertionError("Wrong source, format or buffer");
        plan.constructed.countDown();
        if (plan.pauseConstruction) await(plan.resume);
    }
    public int getState() { return plan.state; }
    public int getRecordingState() { return plan.recording; }
    public void startRecording() {
        worker();
        plan.starts.incrementAndGet();
        if (plan.denyStart) throw new SecurityException();
    }
    public int read(short[] dst, int start, int size) {
        worker();
        int n = Math.min(Math.min(size, 137), plan.data.length - offset);
        if (n > 0) {
            System.arraycopy(plan.data, offset, dst, start, n);
            offset += n;
            return n;
        }
        plan.exhausted.countDown();
        if (plan.stall) await(plan.released);
        return plan.readError || plan.released.getCount() == 0 ? -3 : 0;
    }
    public void stop() {
        worker();
        plan.stops.incrementAndGet();
        if (plan.throwStop) throw new IllegalStateException();
    }
    public void release() {
        worker();
        plan.releases.incrementAndGet();
        plan.released.countDown();
        if (plan.throwRelease) throw new IllegalStateException();
    }
}
