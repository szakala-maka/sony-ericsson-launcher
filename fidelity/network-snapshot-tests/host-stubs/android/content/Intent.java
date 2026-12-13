package android.content;

public final class Intent {
    public int plugged = 2, status = 2;
    public int getIntExtra(String key, int fallback) {
        if ("plugged".equals(key)) return plugged;
        if ("status".equals(key)) return status;
        throw new AssertionError(key);
    }
}
