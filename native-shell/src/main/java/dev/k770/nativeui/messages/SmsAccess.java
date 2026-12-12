package dev.k770.nativeui.messages;

import android.Manifest;
import android.app.Activity;
import android.app.role.RoleManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.provider.Telephony;
import java.util.ArrayList;

final class SmsAccess {
    static final int ROLE_REQUEST=7710, PERMISSION_REQUEST=7711;
    static final int CONTACTS_REQUEST=7790;
    static boolean canReadContacts(Context c){return c.checkSelfPermission(Manifest.permission.READ_CONTACTS)==PackageManager.PERMISSION_GRANTED;}
    static void requestContacts(Activity a){a.requestPermissions(new String[]{Manifest.permission.READ_CONTACTS},CONTACTS_REQUEST);}
    static boolean isDefault(Context c){return c.getPackageName().equals(Telephony.Sms.getDefaultSmsPackage(c));}
    static boolean canRead(Context c){return c.checkSelfPermission(Manifest.permission.READ_SMS)==PackageManager.PERMISSION_GRANTED;}
    static boolean canSend(Context c){return isDefault(c)&&c.checkSelfPermission(Manifest.permission.SEND_SMS)==PackageManager.PERMISSION_GRANTED;}
    static void requestRole(Activity a){
        if(Build.VERSION.SDK_INT>=29){RoleManager r=a.getSystemService(RoleManager.class);if(r==null||!r.isRoleAvailable(RoleManager.ROLE_SMS))throw new IllegalStateException("SMS role unavailable on this device");a.startActivityForResult(r.createRequestRoleIntent(RoleManager.ROLE_SMS),ROLE_REQUEST);}
        else a.startActivityForResult(new Intent(Telephony.Sms.Intents.ACTION_CHANGE_DEFAULT).putExtra(Telephony.Sms.Intents.EXTRA_PACKAGE_NAME,a.getPackageName()),ROLE_REQUEST);
    }
    static void requestPermissions(Activity a){
        ArrayList<String> needed=new ArrayList<>();
        String[] permissions={Manifest.permission.READ_SMS,Manifest.permission.RECEIVE_SMS,Manifest.permission.SEND_SMS,Manifest.permission.RECEIVE_MMS,Manifest.permission.RECEIVE_WAP_PUSH};
        for(String p:permissions)if(a.checkSelfPermission(p)!=PackageManager.PERMISSION_GRANTED)needed.add(p);
        if(Build.VERSION.SDK_INT>=33&&a.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)needed.add(Manifest.permission.POST_NOTIFICATIONS);
        if(!needed.isEmpty())a.requestPermissions(needed.toArray(new String[0]),PERMISSION_REQUEST);
    }
}
