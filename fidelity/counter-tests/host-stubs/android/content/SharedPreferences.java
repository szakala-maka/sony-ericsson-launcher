package android.content;
import java.util.HashMap;
public final class SharedPreferences extends HashMap<String, Long> {
    public long getLong(String key, long fallback) { return getOrDefault(key, fallback); }
    public SharedPreferences edit() { return this; }
    public SharedPreferences putLong(String key, long value) { put(key, value); return this; }
    public void apply() {}
}
