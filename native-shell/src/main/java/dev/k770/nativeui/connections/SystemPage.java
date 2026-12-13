package dev.k770.nativeui.connections;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;

/** User-selected system pages. No number, subscription, credential or command extras. */
public enum SystemPage {
    CALLS("Call settings", "android.telecom.action.SHOW_CALL_SETTINGS"),
    POLICY("Do not disturb", "android.settings.ZEN_MODE_SETTINGS", "android.settings.SOUND_SETTINGS"),
    SIM("SIM settings", "android.settings.MOBILE_NETWORK_LIST", "android.settings.DATA_ROAMING_SETTINGS"),
    NETWORK("Network operators", "android.settings.NETWORK_OPERATOR_SETTINGS", "android.settings.DATA_ROAMING_SETTINGS"),
    MOBILE("Mobile network", "android.settings.DATA_ROAMING_SETTINGS", "android.settings.NETWORK_OPERATOR_SETTINGS"),
    DATA_USAGE("Data usage", "android.settings.DATA_USAGE_SETTINGS"),
    APN("Access points", "android.settings.APN_SETTINGS"),
    TETHER("Tethering", "android.settings.TETHER_SETTINGS", "android.settings.WIRELESS_SETTINGS"),
    USB("USB preferences", "android.settings.USB_SETTINGS", "android.settings.CONNECTED_DEVICE_SETTINGS"),
    STORAGE("Storage", "android.settings.INTERNAL_STORAGE_SETTINGS"),
    SYNC("Accounts and sync", "android.settings.SYNC_SETTINGS"),
    ADMIN("Device admin apps", "android.settings.DEVICE_ADMIN_SETTINGS", "android.settings.SECURITY_SETTINGS"),
    SECURITY("Security", "android.settings.SECURITY_SETTINGS"),
    UPDATE("System updates", "android.settings.SYSTEM_UPDATE_SETTINGS", "android.settings.DEVICE_INFO_SETTINGS"),
    VOICE("Voice command", "android.intent.action.VOICE_COMMAND"),
    WIFI("Wi-Fi", "android.settings.WIFI_SETTINGS"),
    BLUETOOTH("Bluetooth", "android.settings.BLUETOOTH_SETTINGS"),
    TOOLKIT("SIM toolkit"),
    STATUS("Network status"), CONNECTION("Data connection"), CABLE("USB status"), WIRELESS("Wi-Fi status");

    final String label;
    private final String[] actions;
    SystemPage(String label, String... actions) {this.label=label; this.actions=actions;}

    boolean report(){return this!=TOOLKIT && actions.length==0;}

    public boolean open(Context activity){
        if(this==TOOLKIT){
            for(String pkg:new String[]{"com.android.stk","com.android.stk2"}){
                Intent launcher=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(pkg);
                if(start(activity,launcher,0))return true;
            }
        }
        for(String action:actions)if(start(activity,new Intent(action),PackageManager.MATCH_DEFAULT_ONLY))return true;
        return false;
    }

    private static boolean start(Context activity,Intent intent,int flags){
        try{
            for(ResolveInfo info:activity.getPackageManager().queryIntentActivities(intent,flags|PackageManager.MATCH_SYSTEM_ONLY)){
                ActivityInfo target=info.activityInfo;
                if(target==null||!target.exported||!target.enabled)continue;
                try{
                    activity.startActivity(new Intent(intent).setClassName(target.packageName,target.name));
                    return true;
                }catch(RuntimeException denied){/* Another exported system handler may be available. */}
            }
        }catch(RuntimeException unavailable){/* Visibility and OEM policy vary. */}
        return false;
    }
}
