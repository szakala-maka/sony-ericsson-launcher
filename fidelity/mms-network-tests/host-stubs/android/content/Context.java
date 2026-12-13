package android.content;

import android.net.ConnectivityManager;
import android.telephony.SubscriptionManager;
import android.telephony.TelephonyManager;

public class Context {
    public String denied;
    public SubscriptionManager sims = new SubscriptionManager();
    public TelephonyManager phones = new TelephonyManager();
    public ConnectivityManager connections = new ConnectivityManager();

    public int checkSelfPermission(String permission) {
        return permission.equals(denied) ? -1 : 0;
    }

    public <T> T getSystemService(Class<T> type) {
        if (type == SubscriptionManager.class) return type.cast(sims);
        if (type == TelephonyManager.class) return type.cast(phones);
        if (type == ConnectivityManager.class) return type.cast(connections);
        throw new AssertionError(type);
    }
}
