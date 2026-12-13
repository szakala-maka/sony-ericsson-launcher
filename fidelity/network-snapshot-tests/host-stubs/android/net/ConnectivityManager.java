package android.net;

public final class ConnectivityManager {
    public Network active = new Network();
    public NetworkCapabilities caps = new NetworkCapabilities();
    public boolean denied;
    public int reads;
    public Network getActiveNetwork() {
        reads++;
        if (denied) throw new SecurityException("private network error");
        return active;
    }
    public NetworkCapabilities getNetworkCapabilities(Network network) {
        if (network == null || network != active) throw new AssertionError("Wrong network");
        return caps;
    }
}
