package dev.k770.nativeui.settings;

import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.provider.Settings;
import rikka.shizuku.Shizuku;

/** Shared typed stored-settings access. Invoke reads/writes on a module worker. */
public final class NativeSettingAccess {
    private NativeSettingAccess(){}
    public static boolean canWriteStoredValues(Context context){
        if(Settings.System.canWrite(context))return true;
        try{return Shizuku.pingBinder()&&Shizuku.checkSelfPermission()==PackageManager.PERMISSION_GRANTED;}catch(RuntimeException unavailable){return false;}
    }
    public static String readStoredValue(Context context,String name){
        String namespace=SettingsPolicy.namespace(name);
        if("system".equals(namespace))return Settings.System.getString(context.getContentResolver(),name);
        if("secure".equals(namespace))return Settings.Secure.getString(context.getContentResolver(),name);
        return Settings.Global.getString(context.getContentResolver(),name);
    }
    public static String writeStoredValue(Context context,String name,String value)throws Exception{
        String namespace=SettingsPolicy.namespace(name),checked=Integer.toString(SettingsPolicy.value(name,value));
        if("system".equals(namespace)&&Settings.System.canWrite(context)){
            if(!Settings.System.putInt(context.getContentResolver(),name,Integer.parseInt(checked)))throw new IllegalStateException("Android rejected this setting.");
            String observed=readStoredValue(context,name);if(!checked.equals(observed))throw new IllegalStateException("Android did not retain the requested value.");return observed;
        }
        if(!Shizuku.pingBinder()||Shizuku.checkSelfPermission()!=PackageManager.PERMISSION_GRANTED)throw new IllegalStateException("Allow system settings access or connect Shizuku in System access first.");
        try(DirectSettingsService direct=new DirectSettingsService()){
            Bundle result=direct.writeSetting(name,checked);if(!result.getBoolean("ok"))throw new IllegalStateException(result.getString("error","Android rejected this setting."));return result.getString("observed");
        }
    }
}
