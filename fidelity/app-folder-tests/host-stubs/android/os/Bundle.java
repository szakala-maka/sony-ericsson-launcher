package android.os;

import java.util.HashMap;
import java.util.Map;

public final class Bundle {
    private final Map<String, Object> values = new HashMap<>();
    public void putString(String key, String value) { values.put(key, value); }
    public void putInt(String key, int value) { values.put(key, value); }
    public void putBoolean(String key, boolean value) { values.put(key, value); }
    public void putBundle(String key, Bundle value) { values.put(key, value); }
    public String getString(String key, String fallback) { return (String) values.getOrDefault(key, fallback); }
    public int getInt(String key, int fallback) { return (Integer) values.getOrDefault(key, fallback); }
    public int getInt(String key) { return getInt(key, 0); }
    public boolean getBoolean(String key, boolean fallback) { return (Boolean) values.getOrDefault(key, fallback); }
    public boolean getBoolean(String key) { return getBoolean(key, false); }
    public Bundle getBundle(String key) { return (Bundle) values.get(key); }
}
