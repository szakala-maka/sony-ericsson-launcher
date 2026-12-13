package android.app;

import android.content.Intent;
import android.content.pm.PackageManager;
import android.telecom.TelecomManager;
import android.telephony.TelephonyManager;

public class Activity {
    public TelecomManager telecom = new TelecomManager();
    public TelephonyManager radio = new TelephonyManager();
    public final PackageManager packages = new PackageManager();
    public boolean phonePermission, finishing, destroyed, denyStart;
    public Intent launched;
    public int attempts;

    public String getPackageName() { return "dev.k770.launcher"; }
    public PackageManager getPackageManager() { return packages; }
    public boolean isFinishing() { return finishing; }
    public boolean isDestroyed() { return destroyed; }
    public int checkSelfPermission(String permission) {
        return phonePermission && "android.permission.READ_PHONE_STATE".equals(permission) ? 0 : -1;
    }
    public <T> T getSystemService(Class<T> type) {
        if (type == TelecomManager.class) return type.cast(telecom);
        if (type == TelephonyManager.class) return type.cast(radio);
        throw new AssertionError(type);
    }
    public void startActivity(Intent intent) {
        attempts++;
        if (denyStart) throw new SecurityException();
        launched = intent;
    }
}
