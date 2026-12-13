package android.content;

import android.app.KeyguardManager;
import android.app.NotificationManager;
import android.media.AudioManager;
import android.telecom.TelecomManager;
import java.util.HashMap;
import java.util.Map;

public final class Context {
    public static final int MODE_PRIVATE = 0;
    public final SharedPreferences prefs = new SharedPreferences();
    public int permission;
    public boolean denied;
    public final Map<Class<?>, Object> services = new HashMap<>();

    public Context() {
        services.put(KeyguardManager.class, new KeyguardManager());
        services.put(NotificationManager.class, new NotificationManager());
        services.put(AudioManager.class, new AudioManager());
        services.put(TelecomManager.class, new TelecomManager());
    }

    public Context getApplicationContext() { return this; }
    public String getPackageName() { return "test"; }
    public SharedPreferences getSharedPreferences(String name, int mode) {
        assert name.equals("sony-answer-v1") && mode == MODE_PRIVATE;
        return prefs;
    }
    public int checkSelfPermission(String name) {
        assert name.equals("android.permission.READ_CONTACTS");
        if (denied) throw new SecurityException();
        return permission;
    }
    public <T> T getSystemService(Class<T> type) { return type.cast(services.get(type)); }
}
