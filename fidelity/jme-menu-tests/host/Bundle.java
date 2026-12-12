package android.os;
import java.util.HashMap;

public final class Bundle {
    private final HashMap<String, Object> values = new HashMap<>();
    public void putString(String key, String value) { values.put(key, value); }
    public String getString(String key) { return (String)values.get(key); }
    public void putInt(String key, int value) { values.put(key, value); }
    public int getInt(String key) { return (int)values.getOrDefault(key, 0); }
    public void putBoolean(String key, boolean value) { values.put(key, value); }
    public boolean getBoolean(String key) { return Boolean.TRUE.equals(values.get(key)); }
    public boolean isEmpty() { return values.isEmpty(); }
}
