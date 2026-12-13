package android.content;

import android.telephony.TelephonyManager;

public final class Context {
    public TelephonyManager phone = new TelephonyManager();
    public boolean granted = true;
    public int checks, lookups;

    public int checkSelfPermission(String permission) {
        if (!"android.permission.READ_PHONE_STATE".equals(permission)) throw new AssertionError(permission);
        checks++;
        return granted ? 0 : -1;
    }

    public <T> T getSystemService(Class<T> type) {
        if (type != TelephonyManager.class) throw new AssertionError(type);
        lookups++;
        return type.cast(phone);
    }
}
