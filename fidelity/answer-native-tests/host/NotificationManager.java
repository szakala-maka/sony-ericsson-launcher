package android.app;

public final class NotificationManager {
    public static final int INTERRUPTION_FILTER_ALL = 1;
    public int filter = INTERRUPTION_FILTER_ALL;
    public int getCurrentInterruptionFilter() { return filter; }
}
