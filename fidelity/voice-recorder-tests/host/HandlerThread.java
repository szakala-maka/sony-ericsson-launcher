package android.os;

public final class HandlerThread {
    public HandlerThread(String name) {}
    public void start() { Looper.worker = new Looper(); }
    public Looper getLooper() { return Looper.worker; }
    public boolean quitSafely() { Looper.worker.quitting = true; return true; }
}
