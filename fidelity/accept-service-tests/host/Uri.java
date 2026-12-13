package android.net;

public final class Uri {
    private final String raw;
    public Uri(String raw) { this.raw = raw; }
    public String getScheme() { return raw.substring(0, raw.indexOf(':')); }
    public String getSchemeSpecificPart() { return raw.substring(raw.indexOf(':') + 1).split("#", 2)[0]; }
    public boolean isOpaque() { return !getSchemeSpecificPart().startsWith("/"); }
    public String getFragment() { return raw.contains("#") ? raw.substring(raw.indexOf('#') + 1) : null; }
}
