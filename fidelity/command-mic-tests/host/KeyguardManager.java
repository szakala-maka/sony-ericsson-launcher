package android.app;

public class KeyguardManager {
    public boolean keyguard, device;
    public boolean isKeyguardLocked() { return keyguard; }
    public boolean isDeviceLocked() { return device; }
}
