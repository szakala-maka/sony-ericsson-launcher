package android.content;

import android.app.role.RoleManager;
import android.telephony.TelephonyManager;
import java.io.File;

public class Context {
    public RoleManager roles = new RoleManager();
    public TelephonyManager radio = new TelephonyManager();
    public File directory;

    public File getNoBackupFilesDir() { return directory; }

    public <T> T getSystemService(Class<T> type) {
        if (type == RoleManager.class) return type.cast(roles);
        if (type == TelephonyManager.class) return type.cast(radio);
        throw new AssertionError(type);
    }
}
