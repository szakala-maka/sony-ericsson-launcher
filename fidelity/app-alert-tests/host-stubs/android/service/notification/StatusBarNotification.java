package android.service.notification;

import android.app.Notification;
import android.os.Process;
import android.os.UserHandle;

public class StatusBarNotification {
    public final String pkg,key;
    public UserHandle user=Process.myUserHandle();
    public boolean clearable=true,ongoing,forbidden;
    public final Notification notification=new Notification();
    public StatusBarNotification(String pkg,String key){this.pkg=pkg;this.key=key;}
    public String getPackageName(){return pkg;}
    public UserHandle getUser(){return user;}
    public String getKey(){if(forbidden)throw new AssertionError();return key;}
    public boolean isClearable(){return clearable;}
    public boolean isOngoing(){return ongoing;}
    public Notification getNotification(){if(forbidden)throw new AssertionError();return notification;}
}
