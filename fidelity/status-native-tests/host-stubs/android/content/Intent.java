package android.content;
public final class Intent {
    public static final String ACTION_BATTERY_CHANGED = "battery";
    public boolean present = true;
    public int level = 72, scale = 100;
    public boolean getBooleanExtra(String key, boolean fallback) { return "present".equals(key) ? present : fallback; }
    public int getIntExtra(String key, int fallback) {
        return "level".equals(key) ? level : "scale".equals(key) ? scale : fallback;
    }
}
