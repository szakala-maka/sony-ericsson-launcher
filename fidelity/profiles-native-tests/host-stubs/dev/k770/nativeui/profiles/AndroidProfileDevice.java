package dev.k770.nativeui.profiles;
final class AndroidProfileDevice implements ProfileApply.Device {
    AndroidProfileDevice(Object context) {}
    public ProfileApply.Snapshot read() { throw new AssertionError("Production constructor is never used in host controller tests"); }
    public void volume(int value) { throw new AssertionError(); }
    public void mode(int value) { throw new AssertionError(); }
    public void vibration(int value) { throw new AssertionError(); }
}
