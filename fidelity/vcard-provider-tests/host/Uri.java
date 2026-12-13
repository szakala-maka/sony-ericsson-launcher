package android.net;

// Uri equality uses the entire encoded string.
public final class Uri {
    private final String raw;
    private Uri(String raw) { this.raw = raw; }
    public static Uri parse(String raw) { return new Uri(raw); }
    public String toString() { return raw; }
    public int hashCode() { return raw.hashCode(); }
    public boolean equals(Object other) { return other instanceof Uri && raw.equals(other.toString()); }

    public static final class Builder {
        private String raw;
        public Builder scheme(String scheme) { raw = scheme + "://"; return this; }
        public Builder authority(String authority) { raw += authority; return this; }
        public Builder appendPath(String part) { raw += "/" + part; return this; }
        public Uri build() { return parse(raw); }
    }
}
