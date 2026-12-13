package android.content;

public final class Context {
    public static final int MODE_PRIVATE = 0;
    public final SharedPreferences prefs = new SharedPreferences();
    public SharedPreferences getSharedPreferences(String name, int mode) {
        assert "phone_contact_groups".equals(name) && mode == MODE_PRIVATE;
        return prefs;
    }
}
