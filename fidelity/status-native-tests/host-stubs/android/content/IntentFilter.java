package android.content;
public final class IntentFilter {
    public IntentFilter(String action) {
        if (!Intent.ACTION_BATTERY_CHANGED.equals(action)) throw new AssertionError(action);
    }
}
