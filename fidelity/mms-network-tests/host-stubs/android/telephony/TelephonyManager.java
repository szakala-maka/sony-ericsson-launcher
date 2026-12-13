package android.telephony;

import android.os.Build;

public class TelephonyManager {
    public TelephonyManager scoped;
    public ServiceState service = new ServiceState();
    public int id = 7, count = 1, simState = 5, data = 2, radio = 13;
    public boolean roaming, revoked, switchSim;

    public TelephonyManager createForSubscriptionId(int subscription) {
        if (subscription != 7) throw new AssertionError("Unexpected SIM " + subscription);
        return scoped;
    }

    public int getSubscriptionId() { Build.require(30); return id; }
    public int getPhoneCount() { return count; }
    public int getSimState() { return simState; }
    public int getDataState() { return data; }
    public int getDataNetworkType() { return radio; }
    public ServiceState getServiceState() {
        if (Build.VERSION.SDK_INT >= 33) throw new AssertionError("Location redaction required");
        return service;
    }
    public ServiceState getServiceState(int location) {
        Build.require(33);
        if (location != 0) throw new AssertionError("Unexpected location request");
        return service;
    }
    public boolean isNetworkRoaming() {
        if (revoked) throw new SecurityException();
        if (switchSim) SubscriptionManager.activeData = 8;
        return roaming;
    }
}
