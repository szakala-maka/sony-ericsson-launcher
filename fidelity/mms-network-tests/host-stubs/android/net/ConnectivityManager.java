package android.net;

public class ConnectivityManager {
    public Network active = new Network();
    public NetworkCapabilities caps = new NetworkCapabilities();
    public boolean switchRoute;
    private int reads;

    public Network getActiveNetwork() {
        return switchRoute && ++reads > 1 ? new Network() : active;
    }

    public NetworkCapabilities getNetworkCapabilities(Network network) {
        if (network != active) throw new AssertionError("Unexpected network");
        return caps;
    }
}
