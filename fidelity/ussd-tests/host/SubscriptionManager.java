package android.telephony;

import java.util.List;

public class SubscriptionManager {
    public static final int DEFAULT_SUBSCRIPTION_ID=Integer.MAX_VALUE;
    public List<SubscriptionInfo> active;
    public List<SubscriptionInfo> getActiveSubscriptionInfoList(){return active;}
}
