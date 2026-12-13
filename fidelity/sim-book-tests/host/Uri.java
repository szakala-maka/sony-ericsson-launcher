package android.net;

// Opaque test token. Production builds URIs through the framework only.
public final class Uri {
    public final int subscription, type;
    public Uri(int subscription, int type) {
        this.subscription = subscription;
        this.type = type;
    }
}
