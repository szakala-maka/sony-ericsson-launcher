package dev.k770.nativeui.activity;

import android.app.Notification;
import android.app.NotificationChannel;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.os.Build;
import android.os.Looper;
import android.os.UserHandle;
import android.provider.Settings;
import android.service.notification.NotificationListenerService.Ranking;
import android.service.notification.StatusBarNotification;
import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.FutureTask;

public final class AppAlertTest {
    private static final String A="sample.one", B="sample.two", OWN="dev.k770.launcher";
    private static final Prefs prefs=new Prefs();

    private static void check(boolean value){
        if(!value)throw new AssertionError();
    }

    private static final class Prefs implements SharedPreferences {
        Boolean enabled;
        Set<String> selected;
        OnSharedPreferenceChangeListener observer;
        public boolean getBoolean(String key,boolean fallback){
            check("app-alerts".equals(key) && !fallback);
            return enabled==null?fallback:enabled;
        }
        public Set<String> getStringSet(String key,Set<String> fallback){
            check("alert-packages".equals(key) && fallback.isEmpty());
            return selected==null?fallback:selected;
        }
        public void registerOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener listener){
            check(observer==null);
            observer=listener;
        }
        public void unregisterOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener listener){
            check(listener==observer);
            observer=null;
        }
        void enable(boolean value){
            enabled=value;
            observer.onSharedPreferenceChanged(this,"app-alerts");
        }
        void select(String... packages){
            selected=new HashSet<>(Arrays.asList(packages));
            observer.onSharedPreferenceChanged(this,"alert-packages");
        }
    }

    private static final class Probe implements AppAlertService.Listener {
        Map<String,Integer> counts;
        int signals,calls;
        public void changed(Map<String,Integer> snapshot,boolean arrival){
            check(Looper.myLooper()==Looper.getMainLooper());
            try{
                snapshot.put("test",100);
                throw new AssertionError("Mutable snapshot");
            }catch(UnsupportedOperationException expected){}
            counts=snapshot;
            calls++;
            if(arrival)signals++;
        }
        void expect(int one,int two,int arrivals){
            Map<String,Integer> expected=new HashMap<>();
            if(one>0)expected.put(A,one);
            if(two>0)expected.put(B,two);
            check(expected.equals(counts) && signals==arrivals);
        }
    }

    private static void emptyState(AppAlertService service) throws Exception {
        for(String name:new String[]{"active","counts"}){
            Field field=AppAlertService.class.getDeclaredField(name);
            field.setAccessible(true);
            check(((Map<?,?>)field.get(service)).isEmpty());
        }
    }

    public static void main(String[] args) throws Exception {
        AppAlertService service=new AppAlertService();
        Context.preferences=prefs;
        Build.VERSION.SDK_INT=26;
        String component=OWN+"/"+AppAlertService.class.getName();
        check(!AppAlertService.granted(service));
        Settings.Secure.enabled=component+"Other:"+OWN+"/other";
        check(!AppAlertService.granted(service));
        Settings.Secure.enabled="other/class:"+component;
        check(AppAlertService.granted(service));
        Build.VERSION.SDK_INT=27;
        check(!AppAlertService.granted(service));
        Context.manager.granted=true;
        check(AppAlertService.granted(service));
        FutureTask<Boolean> offMain=new FutureTask<>(()->{
            try{AppAlertService.refresh(service);return false;}
            catch(IllegalStateException expected){return true;}
        });
        new Thread(offMain).start();
        check(offMain.get());

        StatusBarNotification first=new StatusBarNotification(A,"1");
        StatusBarNotification second=new StatusBarNotification(B,"2");
        StatusBarNotification own=new StatusBarNotification(OWN,"3");
        StatusBarNotification profile=new StatusBarNotification(A,"4");
        StatusBarNotification unknown=new StatusBarNotification("other","5");
        profile.user=new UserHandle();
        own.forbidden=profile.forbidden=unknown.forbidden=true;
        StatusBarNotification summary=new StatusBarNotification(A,"6");
        StatusBarNotification secret=new StatusBarNotification(A,"7");
        StatusBarNotification ongoing=new StatusBarNotification(A,"8");
        StatusBarNotification pinned=new StatusBarNotification(A,"9");
        summary.notification.flags=Notification.FLAG_GROUP_SUMMARY;
        secret.notification.visibility=Notification.VISIBILITY_SECRET;
        ongoing.ongoing=true;
        pinned.clearable=false;
        service.rows=new StatusBarNotification[]{null,first,first,second,own,profile,unknown,
                summary,secret,ongoing,pinned};
        service.ranking.entries.put("1",new Ranking());

        Probe probe=new Probe();
        AppAlertService.subscribe(service,probe);
        probe.expect(0,0,0);
        service.onListenerConnected();
        check(AppAlertService.connected());
        prefs.enable(true);
        check(service.reads==0);
        Build.VERSION.SDK_INT=26;
        prefs.select(A,OWN);
        probe.expect(1,0,0);
        Build.VERSION.SDK_INT=35;
        prefs.select(A,B,OWN);
        probe.expect(1,1,0);
        Map<String,Integer> previous=probe.counts;
        service.onNotificationPosted(first,service.ranking);
        service.onNotificationPosted(unknown,service.ranking);
        service.onNotificationPosted(own,service.ranking);
        service.onNotificationPosted(profile,service.ranking);
        probe.expect(1,1,0);
        secret.notification.visibility=0;
        service.onNotificationPosted(secret,service.ranking);
        probe.expect(2,1,0);
        check(previous.get(A)==1);
        secret.notification.visibility=Notification.VISIBILITY_SECRET;
        service.onNotificationPosted(secret,service.ranking);
        probe.expect(1,1,0);

        StatusBarNotification live=new StatusBarNotification(A,"10");
        service.onNotificationPosted(live,service.ranking);
        probe.expect(2,1,1);
        service.onNotificationPosted(new StatusBarNotification(A,"10"),service.ranking);
        probe.expect(2,1,1);
        service.onNotificationRemoved(live,service.ranking);
        probe.expect(1,1,1);
        service.onNotificationPosted(live,service.ranking);
        probe.expect(2,1,2);
        service.onNotificationRemoved(live,service.ranking);

        Ranking info=new Ranking();
        info.suspended=true;
        service.ranking.entries.put("10",info);
        service.onNotificationPosted(live,service.ranking);
        probe.expect(1,1,2);
        info.suspended=false;
        info.importance=0;
        service.onNotificationRankingUpdate(service.ranking);
        probe.expect(1,1,2);
        info.importance=3;
        info.channel=new NotificationChannel();
        info.channel.importance=0;
        service.onNotificationRankingUpdate(service.ranking);
        probe.expect(1,1,2);
        info.channel.importance=3;
        info.channel.visibility=Notification.VISIBILITY_SECRET;
        service.onNotificationRankingUpdate(service.ranking);
        probe.expect(1,1,2);
        info.channel.visibility=0;
        info.visibility=Notification.VISIBILITY_SECRET;
        service.onNotificationRankingUpdate(service.ranking);
        probe.expect(1,1,2);
        info.visibility=0;
        service.onNotificationRankingUpdate(service.ranking);
        probe.expect(2,1,2);
        service.onNotificationPosted(live,service.ranking);
        probe.expect(2,1,2);

        service.rows=new StatusBarNotification[]{second};
        service.onConfigurationChanged(new Configuration());
        probe.expect(0,1,2);
        service.rows=new StatusBarNotification[]{first,second};
        AppAlertService.refresh(service);
        probe.expect(1,1,2);
        prefs.enable(false);
        probe.expect(0,0,2);
        emptyState(service);
        int reads=service.reads;
        service.onNotificationPosted(live,service.ranking);
        check(service.reads==reads);
        prefs.enable(true);
        probe.expect(1,1,2);
        Context.manager.granted=false;
        service.onNotificationPosted(live,service.ranking);
        probe.expect(0,0,2);
        emptyState(service);
        Context.manager.granted=true;
        service.onListenerConnected();
        probe.expect(1,1,2);
        Context.manager.fail=true;
        AppAlertService.refresh(service);
        probe.expect(0,0,2);
        Context.manager.fail=false;
        service.fail=true;
        AppAlertService.refresh(service);
        emptyState(service);
        service.fail=false;
        service.rows=null;
        AppAlertService.refresh(service);
        emptyState(service);
        service.rows=new StatusBarNotification[]{first,second};
        service.onNotificationPosted(first,service.ranking);
        probe.expect(1,1,2);

        service.onListenerDisconnected();
        probe.expect(0,0,2);
        check(!AppAlertService.connected());
        emptyState(service);
        service.onListenerConnected();
        probe.expect(1,1,2);
        AppAlertService replacement=new AppAlertService();
        replacement.rows=new StatusBarNotification[]{first};
        replacement.onListenerConnected();
        service.onDestroy();
        service.onNotificationPosted(live,service.ranking);
        probe.expect(1,0,2);
        Probe other=new Probe();
        AppAlertService.subscribe(replacement,other);
        other.expect(1,0,0);
        AppAlertService.unsubscribe(probe);
        int calls=probe.calls;
        replacement.onNotificationPosted(live,replacement.ranking);
        other.expect(2,0,1);
        check(calls==probe.calls);
        AppAlertService.unsubscribe(other);
        check(prefs.observer==null);
        emptyState(replacement);
        reads=replacement.reads;
        replacement.rows=new StatusBarNotification[]{live};
        replacement.onNotificationPosted(live,replacement.ranking);
        AppAlertService.refresh(replacement);
        check(replacement.reads==reads);
        emptyState(replacement);
        AppAlertService.subscribe(replacement,probe);
        replacement.onNotificationPosted(live,replacement.ranking);
        probe.expect(1,0,2);
        replacement.onDestroy();
        check(!AppAlertService.connected());
        probe.expect(0,0,2);
        AppAlertService.unsubscribe(probe);
        System.out.println("PASS AppAlertService host safeguards and lifecycle");
    }
}
