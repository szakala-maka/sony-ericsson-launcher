package android.content;

import android.app.NotificationManager;

public class Context {
    public static SharedPreferences preferences;
    public static final NotificationManager manager=new NotificationManager();
    public SharedPreferences getSharedPreferences(String name,int mode){
        if(!"sony-activity-v1".equals(name) || mode!=0)throw new AssertionError();
        return preferences;
    }
    public String getPackageName(){return "dev.k770.launcher";}
    public ContentResolver getContentResolver(){return new ContentResolver();}
    public <T> T getSystemService(Class<T> type){return type.cast(manager);}
}
