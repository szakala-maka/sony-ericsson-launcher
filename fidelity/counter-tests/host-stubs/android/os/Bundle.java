package android.os;
import java.util.HashMap;
public final class Bundle extends HashMap<String, Object> {
    public boolean getBoolean(String key) { return Boolean.TRUE.equals(get(key)); }
    public void putBoolean(String key, boolean b) { put(key, b); }
    public void putInt(String key, int i) { put(key, i); }
    public void putString(String key, String s) { put(key, s); }
}
