package android.content;

public final class IntentFilter {
    public IntentFilter(String action) {
        if (!"android.intent.action.BATTERY_CHANGED".equals(action)) throw new AssertionError(action);
    }
}
