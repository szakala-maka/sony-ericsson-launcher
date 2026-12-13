package android.app;

public class Activity {
    public KeyguardManager lock = new KeyguardManager();
    public boolean finishing, destroyed, unfocused, denied;
    public boolean isFinishing() { return finishing; }
    public boolean isDestroyed() { return destroyed; }
    public boolean hasWindowFocus() { return !unfocused; }
    public int checkSelfPermission(String permission) {
        if (!"android.permission.RECORD_AUDIO".equals(permission)) throw new AssertionError(permission);
        return denied ? -1 : 0;
    }
    public <T> T getSystemService(Class<T> type) { return type.cast(lock); }
}
