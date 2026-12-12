package dev.k770.nativeui.activity;

import android.Manifest;
import android.content.*;
import android.content.pm.PackageManager;
import android.database.*;
import android.net.Uri;
import android.os.*;
import android.provider.CallLog;
import android.provider.Telephony;
import java.util.concurrent.*;

/** Passive counts only. No notification access service, identifiers, text, or provider writes. */
final class EventFeed {
    interface Listener {void changed(Snapshot current,boolean arrival);}
    static final class Snapshot {
        final int texts,missed;
        final long lastText,lastCall;
        Snapshot(int texts,long lastText,int missed,long lastCall){
            this.texts=texts;this.missed=missed;this.lastText=lastText;this.lastCall=lastCall;
        }
        boolean newer(Snapshot before,boolean alerts){
            if(before==null)return false;
            return (alerts&&texts>0&&before.texts>=0&&lastText>before.lastText)
                    ||(missed>0&&before.missed>=0&&lastCall>before.lastCall);
        }
    }
    private final Context context;
    private final Listener listener;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final ContentObserver observer=new ContentObserver(main){
        @Override public void onChange(boolean self){
            main.removeCallbacks(refresh);main.postDelayed(refresh,350);
        }
    };
    private final Runnable refresh=this::read;
    private int generation;
    private boolean active;
    private Snapshot last;
    EventFeed(Context context,Listener listener){this.context=context.getApplicationContext();this.listener=listener;}
    private boolean allowed(String permission){return context.checkSelfPermission(permission)==PackageManager.PERMISSION_GRANTED;}
    private void watch(Uri uri,String permission){
        if(allowed(permission))try{context.getContentResolver().registerContentObserver(uri,true,observer);}
        catch(RuntimeException ignored){/* A manual refresh still queries when permitted. */}
    }
    void start(){
        stop();active=true;
        watch(Telephony.Sms.CONTENT_URI,Manifest.permission.READ_SMS);
        watch(CallLog.Calls.CONTENT_URI,Manifest.permission.READ_CALL_LOG);
        read();
    }
    void stop(){
        if(active)try{context.getContentResolver().unregisterContentObserver(observer);}catch(RuntimeException ignored){}
        active=false;generation++;last=null;main.removeCallbacks(refresh);
    }
    void destroy(){stop();worker.shutdownNow();}
    private long[] count(String permission,Uri uri,String selection){
        if(allowed(permission))try(Cursor rows=context.getContentResolver().query(uri,
                new String[]{"_id"},selection,null,"_id DESC")){
            if(rows!=null)return new long[]{rows.getCount(),rows.moveToFirst()?rows.getLong(0):0};
        }catch(RuntimeException unavailable){/* permission removed or provider unavailable */}
        return new long[]{-1,0};
    }
    void read(){
        if(!active)return;
        int request=++generation;
        worker.execute(()->{
            long[] sms=count(Manifest.permission.READ_SMS,Telephony.Sms.Inbox.CONTENT_URI,"read=0");
            long[] calls=count(Manifest.permission.READ_CALL_LOG,CallLog.Calls.CONTENT_URI,
                    "type="+CallLog.Calls.MISSED_TYPE+" AND new=1");
            Snapshot value=new Snapshot((int)sms[0],sms[1],(int)calls[0],calls[1]);
            main.post(()->{
                if(!active||request!=generation)return;
                boolean alerts=context.getSharedPreferences("sony_messages",0).getBoolean("settings.incoming_alerts",true);
                boolean arrival=value.newer(last,alerts);last=value;listener.changed(value,arrival);
            });
        });
    }
}
