package android.telephony;

import android.os.Build;
import java.util.ArrayList;
import java.util.List;

public class ServiceState {
    public int state;
    public boolean roaming;
    public final List<NetworkRegistrationInfo> records = new ArrayList<>();

    public int getState() { return state; }
    public boolean getRoaming() { return roaming; }
    public List<NetworkRegistrationInfo> getNetworkRegistrationInfoList() {
        Build.require(30);
        return records;
    }
}
