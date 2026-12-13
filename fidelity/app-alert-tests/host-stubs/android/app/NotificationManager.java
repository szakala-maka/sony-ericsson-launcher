package android.app;

import android.content.ComponentName;
import android.os.Build;

public class NotificationManager {
    public boolean granted,fail;
    public boolean isNotificationListenerAccessGranted(ComponentName name){
        if(Build.VERSION.SDK_INT<27)throw new AssertionError();
        if(fail)throw new SecurityException();
        return granted;
    }
}
