package android.net;
public final class ConnectivityManager {
    public Network active = new Network();
    public NetworkCapabilities caps = new NetworkCapabilities();
    public Network getActiveNetwork() { return active; }
    public NetworkCapabilities getNetworkCapabilities(Network network) { return caps; }
}
