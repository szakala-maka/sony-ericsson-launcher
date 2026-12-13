package android.telecom;

public class PhoneAccount {
    public static final int CAPABILITY_VIDEO_CALLING = 8, CAPABILITY_SUPPORTS_VIDEO_CALLING = 1024;
    public boolean enabled = true, tel = true;
    public int capabilities;
    public PhoneAccount(int capabilities) { this.capabilities = capabilities; }
    public boolean isEnabled() { return enabled; }
    public boolean supportsUriScheme(String scheme) { return tel && "tel".equals(scheme); }
    public boolean hasCapabilities(int mask) { return (capabilities & mask) == mask; }
}
