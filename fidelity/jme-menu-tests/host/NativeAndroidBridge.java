package dev.k770.nativeui;

import android.graphics.drawable.Drawable;
import java.util.ArrayList;
import java.util.List;

public final class NativeAndroidBridge {
    public final List<App> catalog = new ArrayList<>();
    public final List<String> launches = new ArrayList<>();
    public List<App> apps() { return catalog; }

    public final class App {
        public final String componentId, packageName, label;
        public App(String id, String label) {
            this.componentId = id;
            this.packageName = id.substring(0, id.indexOf('/'));
            this.label = label;
        }
        public Drawable icon() { return new Drawable(componentId); }
        public boolean launch() { launches.add(componentId); return true; }
    }
}
