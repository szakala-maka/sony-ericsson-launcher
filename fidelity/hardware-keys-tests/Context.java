package android.content;

public final class Context {
    private final SharedPreferences prefs;
    public Context(SharedPreferences prefs) { this.prefs = prefs; }
    public SharedPreferences getSharedPreferences(String name, int mode) {
        if (!"native-launcher".equals(name) || mode != 0) throw new AssertionError(name);
        return prefs;
    }
}
