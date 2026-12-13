package android.content;

public final class SharedPreferences {
    public Object enabled;
    public int writes;
    public boolean getBoolean(String key, boolean fallback) {
        if (!"recent-enabled".equals(key) || fallback) throw new AssertionError(key);
        return enabled == null ? fallback : (Boolean) enabled;
    }
    public Editor edit() { return new Editor(); }
    public final class Editor {
        private boolean value;
        public Editor putBoolean(String key, boolean flag) {
            if (!"recent-enabled".equals(key)) throw new AssertionError(key);
            value = flag;
            return this;
        }
        public void apply() { enabled = value; writes++; }
    }
}
