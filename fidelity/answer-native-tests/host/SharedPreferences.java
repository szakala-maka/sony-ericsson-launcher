package android.content;

import java.util.HashMap;
import java.util.Map;

public final class SharedPreferences {
    public final Map<String, Boolean> values = new HashMap<>();
    public boolean getBoolean(String key, boolean def) { return values.getOrDefault(key, def); }
    public SharedPreferences edit() { return this; }
    public SharedPreferences putBoolean(String key, boolean flag) { values.put(key, flag); return this; }
    public void apply() {}
}
