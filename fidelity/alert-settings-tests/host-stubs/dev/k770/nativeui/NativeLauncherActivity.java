package dev.k770.nativeui;

import android.content.*;
import java.util.*;

public final class NativeLauncherActivity extends Context {
    public final List<NativeAndroidBridge.App> apps=new ArrayList<>();
    public List<NativeAndroidBridge.App> shortcutApps(){return apps;}
    public String action;
    public boolean unavailable;
    public int starts;
    public void startActivity(Intent intent){
        starts++;action=intent.action;
        if(unavailable)throw new SecurityException();
    }
}
