package android.system;

import android.os.ParcelFileDescriptor;
import java.io.FileDescriptor;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

public final class Os {
    public static final CountDownLatch waiting = new CountDownLatch(8);
    public static final CountDownLatch release = new CountDownLatch(1);
    public static volatile boolean stalled;

    public static int poll(StructPollfd[] targets, int timeout) {
        assert timeout > 0 && timeout <= 30_000;
        assert targets.length == 1 && targets[0].events == OsConstants.POLLOUT;
        if (stalled) {
            waiting.countDown();
            try {
                if (!release.await(5, TimeUnit.SECONDS)) throw new AssertionError("Writers stuck");
            } catch (InterruptedException interrupted) {
                throw new AssertionError(interrupted);
            }
            return 0;
        }
        targets[0].revents = targets[0].events;
        return 1;
    }
    public static int write(FileDescriptor fd, byte[] bytes, int offset, int remaining)
            throws InterruptedIOException {
        assert remaining > 0 && remaining <= 4096;
        int count = Math.min(remaining, 3072);
        try {
            ParcelFileDescriptor.sink(fd).write(bytes, offset, count);
            return count;
        } catch (IOException closed) {
            throw new InterruptedIOException();
        }
    }
}
