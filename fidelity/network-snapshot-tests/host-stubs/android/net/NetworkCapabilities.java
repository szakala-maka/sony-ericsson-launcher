package android.net;

import java.util.HashSet;
import java.util.Set;

public final class NetworkCapabilities {
    public final Set<Integer> transports = new HashSet<>();
    public final Set<Integer> flags = new HashSet<>();
    public boolean hasTransport(int type) { return transports.contains(type); }
    public boolean hasCapability(int flag) { return flags.contains(flag); }
}
