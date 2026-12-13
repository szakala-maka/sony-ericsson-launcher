package android.telephony;

import android.os.Build;

public class SubscriptionManager {
    public static int defaultData, activeData;
    public SubscriptionInfo sim = new SubscriptionInfo();

    public SubscriptionInfo getActiveSubscriptionInfo(int id) {
        if (id != 7) throw new AssertionError("Unexpected SIM " + id);
        return sim;
    }

    public static int getDefaultDataSubscriptionId() { return defaultData; }
    public static int getActiveDataSubscriptionId() { Build.require(30); return activeData; }
}
