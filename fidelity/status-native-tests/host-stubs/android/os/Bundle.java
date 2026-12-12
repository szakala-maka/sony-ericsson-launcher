package android.os;
import java.util.HashMap;
public final class Bundle {
    private final HashMap<String,Object> fields = new HashMap<>();
    public void putInt(String k, int v) { fields.put(k, v); }
    public int getInt(String k) { return (int) fields.getOrDefault(k, 0); }
    public void putBoolean(String k, boolean v) { fields.put(k, v); }
    public boolean getBoolean(String k) { return Boolean.TRUE.equals(fields.get(k)); }
    public int size() { return fields.size(); }
}
