package android.telephony;

import android.os.Build;

public class TelephonyManager {
    public boolean denied;
    public boolean isEmergencyNumber(String value) {
        assert Build.VERSION.SDK_INT >= 29;
        if (denied) throw new SecurityException();
        return "118".equals(value);
    }
}
