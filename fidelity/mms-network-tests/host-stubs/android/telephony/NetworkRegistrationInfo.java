package android.telephony;

import android.os.Build;

public class NetworkRegistrationInfo {
    public int transport = 1, domain = 2;
    public boolean registered = true, networkRegistered = true, roaming, networkRoaming, satellite;

    public int getTransportType() { return transport; }
    public int getDomain() { return domain; }
    public boolean isRegistered() { return registered; }
    public boolean isRoaming() { return roaming; }
    public boolean isNetworkRegistered() { Build.require(34); return networkRegistered; }
    public boolean isNetworkRoaming() { Build.require(34); return networkRoaming; }
    public boolean isNonTerrestrialNetwork() { Build.require(35); return satellite; }
}
