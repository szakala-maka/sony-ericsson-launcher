package dev.k770.nativeui.organizer;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.SystemClock;
import android.provider.Settings;
import java.io.IOException;
import java.util.*;

/** Local AlarmManager integration, with explicit exact/full-screen consent and honest fallback. */
public final class OrganizerAlarms {
    public static final String FIRE="dev.k770.nativeui.organizer.FIRE";
    public static final String SNOOZE="dev.k770.nativeui.organizer.SNOOZE";
    public static final String DISMISS="dev.k770.nativeui.organizer.DISMISS";
    public static final String CHANNEL=AlarmTone.BASE_CHANNEL;
    private static final String NOTIFICATION_TAG="sony-organizer";
    public static final int NOTIFICATION_PERMISSION=7740;
    private final Context context;
    private final OrganizerStore store;
    public OrganizerAlarms(Context context) {this.context=context.getApplicationContext();store=new OrganizerStore(this.context);}
    public boolean exactAvailable() {AlarmManager am=context.getSystemService(AlarmManager.class);return Build.VERSION.SDK_INT<31||am.canScheduleExactAlarms();}
    private AlarmTone deliveryTone(OrganizerData.Alarm alarm,AlarmTone signal) {
        if(alarm==null)return signal;
        AudioManager audio=context.getSystemService(AudioManager.class);
        return signal.inMode(alarm.soundInSilent,audio==null?AudioManager.RINGER_MODE_SILENT:audio.getRingerMode());
    }
    private static boolean allowed(NotificationManager nm,AlarmTone tone) {
        NotificationChannel channel=nm.getNotificationChannel(tone.channelId());
        return channel==null||channel.getImportance()!=NotificationManager.IMPORTANCE_NONE;
    }
    public boolean notificationsAvailable() {return notificationsAvailable(null);}
    public boolean notificationsAvailable(OrganizerData.Alarm alarm) {
        AlarmTone signal=AlarmTone.forSignal(alarm==null?null:alarm.signal);
        return notificationsAvailable(signal,deliveryTone(alarm,signal));
    }
    private boolean notificationsAvailable(AlarmTone signal,AlarmTone delivery) {
        NotificationManager nm=context.getSystemService(NotificationManager.class);
        if(Build.VERSION.SDK_INT>=33&&context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)return false;
        if(!nm.areNotificationsEnabled())return false;
        // A new sound or a temporary quiet mode must never work around a blocked channel.
        return allowed(nm,AlarmTone.DEFAULT)&&(signal==AlarmTone.DEFAULT||allowed(nm,signal))
            &&(delivery==signal||allowed(nm,delivery));
    }
    boolean timerNotificationsAvailable(){return notificationsAvailable(AlarmTone.TIMER,AlarmTone.TIMER);}
    String timerStatus(){
        if(!timerNotificationsAvailable())return "Timer notifications are blocked. Check notification access and the Timer channel.";
        if(!exactAvailable())return "Android may delay the timer. Press Up in Timer and choose Exact alarms.";
        return status();
    }
    public boolean fullScreenAvailable() {return Build.VERSION.SDK_INT<34||context.getSystemService(NotificationManager.class).canUseFullScreenIntent();}
    public String status() {return status(null);}
    public String status(OrganizerData.Alarm alarm) {
        if(!notificationsAvailable(alarm))return "Alarm notifications are blocked. Allow notifications before relying on alerts.";
        if(!exactAvailable())return "Approximate timing: Android may delay this alarm. Use More > Exact alarms to allow precise timing.";
        if(!fullScreenAvailable())return "Precise timing enabled. Android allows a notification; lock-screen display requires full-screen alarm access.";
        return "Precise timing enabled. Sound and lock-screen alerts follow Android notification settings.";
    }
    public void requestNotificationPermission(Activity activity) {
        if(Build.VERSION.SDK_INT>=33&&activity.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)
            activity.requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},NOTIFICATION_PERMISSION);
    }
    public void openExactConsent(Activity activity) {
        if(Build.VERSION.SDK_INT>=31&&!exactAvailable())activity.startActivity(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,Uri.parse("package:"+context.getPackageName())));
    }
    public void openFullScreenConsent(Activity activity) {
        if(Build.VERSION.SDK_INT>=34&&!fullScreenAvailable())activity.startActivity(new Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,Uri.parse("package:"+context.getPackageName())));
    }
    public void openNotificationSettings(Activity activity) {activity.startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,context.getPackageName()));}
    private PendingIntent pending(String action,int id,long at) {
        // FIRE stays addressable by record ID for cancellation. Notification actions belong
        // to one occurrence so a stale button can never pick up a newer timestamp.
        String uri="sony-organizer://alarm/"+id+"/"+action.substring(action.lastIndexOf('.')+1);
        if(!FIRE.equals(action))uri+="/"+at;
        Intent i=new Intent(context,OrganizerAlarmReceiver.class).setAction(action).setData(Uri.parse(uri)).putExtra("id",id).putExtra("at",at);
        return PendingIntent.getBroadcast(context,id,i,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
    }
    /** Save time and cancellation token before registering the system alarm. */
    public void reschedule(boolean recalculate)throws IOException {
        long now=System.currentTimeMillis();
        OrganizerData.State state=store.change(s->{for(OrganizerData.Alarm a:s.alarms){
            if(!a.enabled)a.next=0;
            else if(recalculate||a.next==0)a.next=OrganizerData.nextAlarm(a,now,TimeZone.getDefault());
        }
            if(s.timerDeadline>0&&recalculate&&s.timerBoot==boot())s.timerDeadline=now+OrganizerLogic.timerRemaining(s,now,SystemClock.elapsedRealtime(),boot());
        });
        for(OrganizerData.Alarm a:state.alarms){if(a.enabled&&a.next>0)schedule(a.id,a.next);else cancel(a.id);}
        if(state.timerDeadline>0)schedule(OrganizerData.TIMER_ID,state.timerDeadline);else cancel(OrganizerData.TIMER_ID);
        OrganizerLogic.scheduleReminders(state,this::schedule);
    }
    public void cancel(int id) {context.getSystemService(AlarmManager.class).cancel(pending(FIRE,id,0));}
    private void schedule(int id,long at) {
        AlarmManager am=context.getSystemService(AlarmManager.class);PendingIntent p=pending(FIRE,id,at);
        try {if(exactAvailable()){am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,Math.max(System.currentTimeMillis()+100,at),p);return;}}
        catch(SecurityException permissionChanged) { /* Exact permission may be revoked between query and registration. */ }
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,Math.max(System.currentTimeMillis()+100,at),p);
    }
    public void receive(int id,long at)throws IOException {
        long now=System.currentTimeMillis();if(at<=0||at>now)return;
        final OrganizerData.Ring[] delivered={null};
        store.change(s->delivered[0]=OrganizerLogic.fire(s,id,at,now,TimeZone.getDefault()));
        if(delivered[0]!=null){
            // A failure registering a later occurrence must not suppress the current alert.
            try{reschedule(false);}catch(IOException|RuntimeException failure){
                android.util.Log.w("SonyOrganizer","Could not restore future alarms",failure);
            }
            OrganizerData.State state=store.read();
            for(OrganizerData.Ring ring:state.rings)if(ring.id==id&&ring.at==at){
                notifyRing(ring,state.alarm(id));break;
            }
        }
    }
    public boolean active(int id,long at)throws IOException {for(OrganizerData.Ring r:store.read().rings)if(r.id==id&&r.at==at)return true;return false;}
    public boolean finish(int id,long at,boolean snooze)throws IOException {
        final boolean[] matched={false};long now=System.currentTimeMillis();
        store.change(s->matched[0]=OrganizerLogic.finish(s,id,at,snooze,now,SystemClock.elapsedRealtime(),boot()));
        if(matched[0]){context.getSystemService(NotificationManager.class).cancel(NOTIFICATION_TAG,notificationId(id));reschedule(false);}
        return matched[0];
    }
    public void clearRinging(int id)throws IOException {
        store.change(s->{for(Iterator<OrganizerData.Ring> it=s.rings.iterator();it.hasNext();)if(it.next().id==id)it.remove();});
        context.getSystemService(NotificationManager.class).cancel(NOTIFICATION_TAG,notificationId(id));
    }
    public static int notificationId(int id) {return id==OrganizerData.TIMER_ID?Integer.MAX_VALUE:id;}
    private int boot(){return Settings.Global.getInt(context.getContentResolver(),Settings.Global.BOOT_COUNT,-1);}
    private NotificationChannel ensureChannel(AlarmTone tone) {
        NotificationManager nm=context.getSystemService(NotificationManager.class);
        NotificationChannel existing=nm.getNotificationChannel(tone.channelId());
        if(existing!=null)return existing;
        NotificationChannel channel=new NotificationChannel(tone.channelId(),tone.channelName,NotificationManager.IMPORTANCE_HIGH);
        channel.setDescription(tone==AlarmTone.DEFAULT?"Local Sony organizer alarms, timer and reminders":"Local Sony organizer alarms");
        channel.enableVibration(tone!=AlarmTone.SILENT);
        Uri sound=null;
        if(tone==AlarmTone.DEFAULT)sound=RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
        else if(!tone.muted())sound=Uri.parse(tone.resourceUri(context.getPackageName()));
        channel.setSound(sound,new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
        channel.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);nm.createNotificationChannel(channel);
        return nm.getNotificationChannel(tone.channelId());
    }
    private void notifyRing(OrganizerData.Ring ring,OrganizerData.Alarm alarm) {
        AlarmTone signal=ring.id==OrganizerData.TIMER_ID?AlarmTone.TIMER:AlarmTone.forSignal(alarm==null?null:alarm.signal);
        AlarmTone delivery=deliveryTone(alarm,signal);
        NotificationChannel channel=ensureChannel(delivery);
        if(channel==null||!notificationsAvailable(signal,delivery))return;
        Intent show=new Intent(context,AlarmActivity.class).setData(Uri.parse("sony-organizer://ring/"+ring.id+"/"+ring.at)).putExtra("id",ring.id).putExtra("at",ring.at).putExtra("label",ring.label).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
        android.os.Bundle launchOptions=null;
        if(Build.VERSION.SDK_INT>=35)launchOptions=ActivityOptions.makeBasic().setPendingIntentCreatorBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED).toBundle();
        PendingIntent screen=PendingIntent.getActivity(context,ring.id,show,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE,launchOptions);
        Notification.Builder builder=new Notification.Builder(context,channel.getId()).setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(ring.label).setContentText("Snooze or turn off").setCategory(Notification.CATEGORY_ALARM).setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOngoing(true).setContentIntent(screen).setDeleteIntent(pending(DISMISS,ring.id,ring.at))
            .addAction(new Notification.Action.Builder(null,"Snooze",pending(SNOOZE,ring.id,ring.at)).build())
            .addAction(new Notification.Action.Builder(null,"Turn off",pending(DISMISS,ring.id,ring.at)).build());
        // Android lets users add sound to a quiet channel. Suppress that alert on the
        // notification itself without changing their channel or losing the actions.
        if(delivery.muted()&&(channel.getSound()!=null||(delivery==AlarmTone.SILENT&&channel.shouldVibrate())))
            builder.setGroup("sony-organizer-quiet-"+ring.id).setGroupAlertBehavior(Notification.GROUP_ALERT_SUMMARY);
        if(fullScreenAvailable())builder.setFullScreenIntent(screen,true);
        Notification notification=builder.build();notification.flags|=Notification.FLAG_INSISTENT;
        try{context.getSystemService(NotificationManager.class).notify(NOTIFICATION_TAG,notificationId(ring.id),notification);}catch(SecurityException revoked){ /* UI reports blocked permission on next resume. */ }
    }
    public void restoreNotifications()throws IOException {
        OrganizerData.State state=store.read();
        for(OrganizerData.Ring r:state.rings)notifyRing(r,state.alarm(r.id));
    }
}
