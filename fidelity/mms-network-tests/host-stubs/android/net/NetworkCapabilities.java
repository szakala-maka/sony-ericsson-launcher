package android.net;

import android.os.Build;
import java.util.Collections;
import java.util.Set;

public class NetworkCapabilities {
    public boolean cellular = true, notRoaming = true, suspended;
    public int extraTransport = -1;
    public Set<Integer> ids = Collections.emptySet();

    public boolean hasTransport(int transport) {
        if (transport == 10) Build.require(35);
        return (transport == 0 && cellular) || transport == extraTransport;
    }

    public boolean hasCapability(int capability) {
        Build.require(28);
        if (capability == 21) return !suspended;
        if (capability != 18) throw new AssertionError(capability);
        return notRoaming;
    }

    public Set<Integer> getSubscriptionIds() { Build.require(35); return ids; }
}
