package dev.k770.nativeui.organizer;

import android.content.*;
import android.os.PowerManager;
import android.util.Log;
import java.io.IOException;

/** Register exported=false. Protected boot/time broadcasts still arrive from Android. */
public final class OrganizerAlarmReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context,Intent intent) {
        if(intent==null)return;String action=intent.getAction();
        if(!OrganizerAlarms.FIRE.equals(action)&&!OrganizerAlarms.SNOOZE.equals(action)&&!OrganizerAlarms.DISMISS.equals(action)
            &&!Intent.ACTION_BOOT_COMPLETED.equals(action)&&!Intent.ACTION_TIME_CHANGED.equals(action)&&!Intent.ACTION_TIMEZONE_CHANGED.equals(action)
            &&!Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)&&!"android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED".equals(action))return;
        PowerManager.WakeLock wake=context.getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"sony-organizer:delivery");
        try{
            wake.acquire(10000);OrganizerAlarms alarms=new OrganizerAlarms(context);
            int id=intent.getIntExtra("id",0);long at=intent.getLongExtra("at",0);
            if(OrganizerAlarms.FIRE.equals(action))alarms.receive(id,at);
            else if(OrganizerAlarms.SNOOZE.equals(action)||OrganizerAlarms.DISMISS.equals(action))alarms.finish(id,at,OrganizerAlarms.SNOOZE.equals(action));
            else {alarms.reschedule(Intent.ACTION_TIME_CHANGED.equals(action)||Intent.ACTION_TIMEZONE_CHANGED.equals(action));alarms.restoreNotifications();}
        }catch(IOException|RuntimeException ex){Log.e("SonyOrganizer","Alarm delivery failed; organizer data retained",ex);}
        finally{if(wake.isHeld())wake.release();}
    }
}
