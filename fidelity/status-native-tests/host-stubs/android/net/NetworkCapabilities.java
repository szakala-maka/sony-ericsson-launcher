package android.net;
public final class NetworkCapabilities {
    public static final int TRANSPORT_CELLULAR = 0, TRANSPORT_WIFI = 1, TRANSPORT_BLUETOOTH = 2,
        TRANSPORT_ETHERNET = 3, TRANSPORT_VPN = 4;
    public final java.util.Set<Integer> transports = new java.util.HashSet<>();
    public boolean hasTransport(int type) { return transports.contains(type); }
}
