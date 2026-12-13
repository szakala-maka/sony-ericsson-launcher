package dev.k770.nativeui;

import android.content.Context;
import java.util.ArrayList;
import java.util.List;

public final class NativeLauncherActivity extends Context {
    final List<NativeAndroidBridge.App> catalog = new ArrayList<>();
    int scans;
    public List<NativeAndroidBridge.App> shortcutApps() {
        scans++;
        return catalog;
    }
}
