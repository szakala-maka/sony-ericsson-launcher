package android.content;

import android.telephony.SubscriptionManager;
import android.telephony.TelephonyManager;

public class Context {
    public int checkSelfPermission(String name){return 0;}
    public SubscriptionManager subscriptions=new SubscriptionManager();
    public TelephonyManager phone=new TelephonyManager();
    public <T> T getSystemService(Class<T> type){
        if(type==SubscriptionManager.class)return type.cast(subscriptions);
        if(type==TelephonyManager.class)return type.cast(phone);
        throw new AssertionError("Unexpected system service");
    }
}
