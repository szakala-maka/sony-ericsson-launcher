package android.telephony;

import android.os.Build;

public final class TelephonyManager {
    public String name = "Test Mobile", country = "ro";
    public int sim = 5, type = 13, data = 2;
    public boolean roaming = true, serviceDenied, radioDenied, unsupported;
    public int protectedReads;
    public ServiceState service = new ServiceState();

    public String getNetworkOperatorName() { return name; }
    public String getNetworkCountryIso() { return country; }
    public int getSimState() { return sim; }
    public boolean isNetworkRoaming() { return roaming; }
    public int getDataState() {
        if (unsupported) throw new UnsupportedOperationException();
        return data;
    }
    public int getDataNetworkType() {
        protectedReads++;
        if (radioDenied) throw new SecurityException();
        return type;
    }
    public ServiceState getServiceState(int location) {
        if (Build.VERSION.SDK_INT < 33 || location != 0) throw new AssertionError("Location access");
        return readService();
    }
    public ServiceState getServiceState() {
        if (Build.VERSION.SDK_INT >= 33) throw new AssertionError("Expected location redaction");
        return readService();
    }
    private ServiceState readService() {
        protectedReads++;
        if (serviceDenied) throw new SecurityException();
        return service;
    }
}
