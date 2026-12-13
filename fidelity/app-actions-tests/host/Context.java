package android.content;

import android.content.pm.LauncherApps;

public class Context {
    public LauncherApps apps = new LauncherApps();

    public <T> T getSystemService(Class<T> type) {
        if (type != LauncherApps.class) throw new AssertionError(type);
        return type.cast(apps);
    }
}
