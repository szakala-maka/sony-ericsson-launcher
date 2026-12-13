package android.content.pm;

public class ApplicationInfo {
    public static final int FLAG_SYSTEM = 1, FLAG_UPDATED_SYSTEM_APP = 128, FLAG_SUSPENDED = 1 << 30;
    public String packageName;
    public boolean enabled = true;
    public int flags = FLAG_SYSTEM;
}
