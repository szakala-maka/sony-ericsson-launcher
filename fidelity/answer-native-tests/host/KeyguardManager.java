package android.app;

public final class KeyguardManager {
    public boolean keyguard, device;
    public boolean isKeyguardLocked() { return keyguard; }
    public boolean isDeviceLocked() { return device; }
}
