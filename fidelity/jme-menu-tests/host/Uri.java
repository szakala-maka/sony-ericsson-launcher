package android.net;

public final class Uri {
    private final String uri;
    private Uri(String uri) { this.uri = uri; }
    public static Uri fromParts(String scheme, String name, String fragment) {
        if (fragment != null) throw new AssertionError(fragment);
        return new Uri(scheme + ":" + name);
    }
    @Override public String toString() { return uri; }
}
