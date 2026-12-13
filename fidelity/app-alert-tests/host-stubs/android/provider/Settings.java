package android.provider;

import android.content.ContentResolver;

public class Settings {
    public static class Secure {
        public static String enabled;
        public static String getString(ContentResolver resolver,String key){
            if(!"enabled_notification_listeners".equals(key))throw new AssertionError();
            return enabled;
        }
    }
}
