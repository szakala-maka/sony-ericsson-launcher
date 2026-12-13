package dev.k770.nativeui.activity;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.os.Build;
import android.os.Looper;
import android.os.Process;
import android.provider.Settings;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Main-thread, process-local counts. Only a live post can signal an arrival. */
public final class AppAlertService extends NotificationListenerService {
    interface Listener { void changed(Map<String,Integer> counts,boolean arrival); }

    private static final Set<Listener> listeners=new HashSet<>();
    private static AppAlertService current;
    private static SharedPreferences prefs;
    private static final SharedPreferences.OnSharedPreferenceChangeListener settings=(source,key)->{
        if(source==prefs && (key==null || "app-alerts".equals(key) || "alert-packages".equals(key))){
            if(current!=null)refresh(current);
            else publish(Collections.emptyMap(),false);
        }
    };

    // Null values remember filtered posts from selected apps so edits never become arrivals.
    private final Map<String,String> active=new HashMap<>();
    private Set<String> selected=Collections.emptySet();
    private static Map<String,Integer> counts=Collections.emptyMap();

    private static void mainThread(){
        if(Looper.myLooper()!=Looper.getMainLooper())throw new IllegalStateException("Main thread required");
    }

    static void subscribe(Context context,Listener listener){
        mainThread();
        if(listeners.isEmpty()){
            prefs=SonyEventsApp.prefs(context);
            prefs.registerOnSharedPreferenceChangeListener(settings);
        }
        listeners.add(listener);
        refresh(context);
    }

    static void unsubscribe(Listener listener){
        mainThread();
        if(listeners.remove(listener) && listeners.isEmpty()){
            prefs.unregisterOnSharedPreferenceChangeListener(settings);
            prefs=null;
            clear();
        }
    }

    static boolean connected(){
        mainThread();
        return current!=null;
    }

    static boolean granted(Context context){
        mainThread();
        ComponentName component=new ComponentName(context,AppAlertService.class);
        try{
            if(Build.VERSION.SDK_INT>=27){
                NotificationManager manager=context.getSystemService(NotificationManager.class);
                return manager!=null && manager.isNotificationListenerAccessGranted(component);
            }
            String enabled=Settings.Secure.getString(context.getContentResolver(),"enabled_notification_listeners");
            if(enabled!=null)for(String name:enabled.split(":")){
                if(component.equals(ComponentName.unflattenFromString(name)))return true;
            }
        }catch(RuntimeException unavailable){ /* Access can change while the shell is open. */ }
        return false;
    }

    private static void publish(Map<String,Integer> snapshot,boolean arrival){
        counts=snapshot;
        for(Listener listener:new ArrayList<>(listeners)){
            if(listeners.contains(listener))listener.changed(snapshot,arrival);
        }
    }

    private void reset(){
        active.clear();
        selected=Collections.emptySet();
    }

    private static void clear(){
        if(current!=null)current.reset();
        publish(Collections.emptyMap(),false);
    }

    private static Set<String> selection(){
        if(prefs==null || !prefs.getBoolean("app-alerts",false))return Collections.emptySet();
        return prefs.getStringSet("alert-packages",Collections.emptySet());
    }

    /** Called on attachment and resume, including return from Android's access settings. */
    static void refresh(Context context){
        mainThread();
        if(listeners.isEmpty())return;
        Set<String> allowed=selection();
        if(current==null || allowed.isEmpty() || !granted(context)){
            clear();
            return;
        }
        StatusBarNotification[] rows;
        RankingMap ranking;
        try{
            rows=current.getActiveNotifications();
            ranking=current.getCurrentRanking();
        }catch(RuntimeException unavailable){
            clear();
            return;
        }
        if(rows==null){clear();return;}
        current.selected=new HashSet<>(allowed);
        current.active.clear();
        for(StatusBarNotification row:rows)if(current.accepts(row))current.record(row);
        current.report(ranking,null,true);
    }

    @Override public void onListenerConnected(){
        if(current!=null && current!=this)current.reset();
        current=this;
        refresh(this);
    }

    @Override public void onListenerDisconnected(){
        if(current!=this)return;
        current=null;
        reset();
        publish(Collections.emptyMap(),false);
    }

    @Override public void onDestroy(){
        onListenerDisconnected();
        super.onDestroy();
    }

    @Override public void onConfigurationChanged(Configuration config){
        super.onConfigurationChanged(config);
        if(current==this)refresh(this);
    }

    private boolean ready(){
        if(current!=this || listeners.isEmpty())return false;
        if(!selected.equals(selection())){
            refresh(this);
            return false;
        }
        if(selected.isEmpty())return false;
        if(!granted(this)){clear();return false;}
        return true;
    }

    private boolean accepts(StatusBarNotification row){
        return row!=null && selected.contains(row.getPackageName())
                && !getPackageName().equals(row.getPackageName())
                && Process.myUserHandle().equals(row.getUser()) && row.getKey()!=null;
    }

    private void record(StatusBarNotification row){
        Notification n=row.getNotification();
        boolean eligible=row.isClearable() && !row.isOngoing() && n!=null
                && (n.flags & Notification.FLAG_GROUP_SUMMARY)==0
                && n.visibility!=Notification.VISIBILITY_SECRET;
        active.put(row.getKey(),eligible?row.getPackageName():null);
    }

    @Override public void onNotificationPosted(StatusBarNotification row,RankingMap ranking){
        if(!ready() || !accepts(row))return;
        boolean distinct=!active.containsKey(row.getKey());
        record(row);
        report(ranking,distinct?row.getKey():null,false);
    }

    @Override public void onNotificationRemoved(StatusBarNotification row,RankingMap ranking){
        if(!ready() || !accepts(row))return;
        active.remove(row.getKey());
        report(ranking,null,false);
    }

    @Override public void onNotificationRankingUpdate(RankingMap ranking){
        if(ready())report(ranking,null,false);
    }

    private void report(RankingMap ranking,String posted,boolean force){
        Map<String,Integer> next=new HashMap<>();
        Ranking info=new Ranking();
        boolean arrival=false;
        for(Map.Entry<String,String> entry:active.entrySet()){
            String pkg=entry.getValue();
            if(pkg==null)continue;
            if(ranking!=null && ranking.getRanking(entry.getKey(),info)){
                if(info.getImportance()==NotificationManager.IMPORTANCE_NONE
                        || (Build.VERSION.SDK_INT>=28 && info.isSuspended())
                        || (Build.VERSION.SDK_INT>=31
                            && info.getLockscreenVisibilityOverride()==Notification.VISIBILITY_SECRET))continue;
                NotificationChannel channel=info.getChannel();
                if(channel!=null && (channel.getImportance()==NotificationManager.IMPORTANCE_NONE
                        || channel.getLockscreenVisibility()==Notification.VISIBILITY_SECRET))continue;
            }
            next.put(pkg,next.getOrDefault(pkg,0)+1);
            if(entry.getKey().equals(posted))arrival=true;
        }
        if(force || arrival || !next.equals(counts))publish(Collections.unmodifiableMap(next),arrival);
    }
}
