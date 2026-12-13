package android.telecom;

import android.os.Build;
import java.util.ArrayList;
import java.util.List;

public class TelecomManager {
    public String system = "system.phone";
    public List<PhoneAccountHandle> accounts = new ArrayList<>();
    public boolean denied;
    public int reads;
    public List<PhoneAccountHandle> getCallCapablePhoneAccounts() {
        reads++;
        if (denied) throw new SecurityException();
        return accounts;
    }
    public PhoneAccount getPhoneAccount(PhoneAccountHandle handle) { return handle.account; }
    public String getSystemDialerPackage() {
        assert Build.VERSION.SDK_INT >= 29;
        return system;
    }
}
