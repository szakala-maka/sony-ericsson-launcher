package android.os;

public final class CancellationSignal {
    public volatile boolean cancelled;
    public void cancel() { cancelled = true; }
    public void throwIfCanceled() {
        if (cancelled) throw new IllegalStateException("cancelled");
    }
}
