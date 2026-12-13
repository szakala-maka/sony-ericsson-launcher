package android.net;

public class Uri {
    public String scheme, part, fragment;
    public static Uri fromParts(String scheme, String part, String fragment) {
        Uri uri = new Uri();
        uri.scheme = scheme;
        uri.part = part;
        uri.fragment = fragment;
        return uri;
    }
}
