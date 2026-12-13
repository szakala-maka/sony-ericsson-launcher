package android.content;

public final class SharedPreferences {
    public String value;
    public int writes;
    public String getString(String key, String fallback) {
        assert "groups.v1".equals(key);
        return value == null ? fallback : value;
    }
    public SharedPreferences edit() { return this; }
    public SharedPreferences putString(String key, String s) {
        assert "groups.v1".equals(key);
        value = s;
        return this;
    }
    public SharedPreferences remove(String key) { return putString(key, null); }
    public void apply() { writes++; }
}
