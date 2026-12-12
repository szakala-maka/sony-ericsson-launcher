package android.net;
public final class Uri {
    public final String path;
    public Uri(String path) { this.path = path; }
    public Uri buildUpon() { return this; }
    public Uri appendQueryParameter(String k, String v) { return new Uri(path + "?" + k + "=" + v); }
    public Uri build() { return this; }
}
