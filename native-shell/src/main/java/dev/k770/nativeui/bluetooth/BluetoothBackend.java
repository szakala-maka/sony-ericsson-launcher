package dev.k770.nativeui.bluetooth;

import java.util.List;

/** Main-thread snapshots. A start may complete synchronously. stop must be idempotent. */
public interface BluetoothBackend {
    enum State { LOADING, ON, LIMITED, OFF, DENIED, UNAVAILABLE }
    enum Visibility { UNKNOWN, VISIBLE, HIDDEN }

    final class Device {
        public final String name;
        public final boolean paired, handsfreeCapable, headsetConnected, a2dpConnected;

        public Device(String name, boolean paired, boolean handsfreeCapable,
                      boolean headsetConnected, boolean a2dpConnected) {
            this.name = name == null ? "" : name.replaceAll("\\p{Cntrl}", " ").trim();
            this.paired = paired;
            this.handsfreeCapable = handsfreeCapable || headsetConnected;
            this.headsetConnected = headsetConnected;
            this.a2dpConnected = a2dpConnected;
        }

        public boolean connected() { return headsetConnected || a2dpConnected; }
    }

    interface Listener {
        void onState(State state, List<Device> devices);
    }

    void start(Listener listener);
    default void startVisibility(Listener listener) { start(listener); }
    default Visibility visibility() { return Visibility.UNKNOWN; }
    void stop();
    boolean openSettings();
}
