package android.service.notification;

import android.app.NotificationChannel;
import android.content.Context;
import android.content.res.Configuration;
import android.os.Build;
import java.util.HashMap;
import java.util.Map;

public class NotificationListenerService extends Context {
    public int reads;
    public boolean fail;
    public StatusBarNotification[] rows={};
    public final RankingMap ranking=new RankingMap();
    public StatusBarNotification[] getActiveNotifications(){
        reads++;
        if(fail)throw new SecurityException();
        return rows;
    }
    public RankingMap getCurrentRanking(){return ranking;}
    public void onDestroy(){}
    public void onConfigurationChanged(Configuration config){}
    public static class Ranking {
        public int importance=3,visibility;
        public boolean suspended;
        public NotificationChannel channel;
        public int getImportance(){return importance;}
        public NotificationChannel getChannel(){return channel;}
        public int getLockscreenVisibilityOverride(){
            if(Build.VERSION.SDK_INT<31)throw new AssertionError();
            return visibility;
        }
        public boolean isSuspended(){
            if(Build.VERSION.SDK_INT<28)throw new AssertionError();
            return suspended;
        }
    }
    public static class RankingMap {
        public final Map<String,Ranking> entries=new HashMap<>();
        public boolean getRanking(String key,Ranking out){
            Ranking value=entries.get(key);
            if(value==null)return false;
            out.importance=value.importance;
            out.visibility=value.visibility;
            out.suspended=value.suspended;
            out.channel=value.channel;
            return true;
        }
    }
}
