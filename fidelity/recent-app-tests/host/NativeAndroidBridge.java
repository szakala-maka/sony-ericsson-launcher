package dev.k770.nativeui;

import dev.k770.nativeui.activity.RecentApps;

public final class NativeAndroidBridge {
    final NativeLauncherActivity host = new NativeLauncherActivity();
    int attempts;
    App last;

    public final class App {
        public final String componentId, label;
        boolean available = true;
        App(String id, String label) {
            this.componentId = id;
            this.label = label;
        }
        public boolean launch() {
            attempts++;
            last = this;
            if (available) RecentApps.record(host, componentId);
            return available;
        }
    }
}
