package android.telephony;

import android.telephony.emergency.EmergencyNumber;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class TelephonyManager {
    public Map<Integer, List<EmergencyNumber>> lists = new LinkedHashMap<>();
    public RuntimeException failure;
    public int reads;

    public Map<Integer, List<EmergencyNumber>> getEmergencyNumberList() {
        reads++;
        if (failure != null) throw failure;
        return lists;
    }
}
