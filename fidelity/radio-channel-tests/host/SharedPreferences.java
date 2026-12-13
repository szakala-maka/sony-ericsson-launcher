package android.content;

/** Host-only subset of the Android API used by RadioChannels. */
public interface SharedPreferences {
    int getInt(String key, int fallback);
    String getString(String key, String fallback);
    Editor edit();

    interface Editor {
        Editor putInt(String key, int value);
        Editor putString(String key, String value);
        Editor remove(String key);
        void apply();
    }
}
