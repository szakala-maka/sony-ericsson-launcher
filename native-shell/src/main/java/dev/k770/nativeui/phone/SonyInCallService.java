package dev.k770.nativeui.phone;

import android.Manifest;
import android.app.ActivityOptions;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Person;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.telecom.Call;
import android.telecom.CallAudioState;
import android.telecom.InCallService;
import android.telecom.VideoProfile;
import android.provider.ContactsContract;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArraySet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Telecom, rather than the launcher Activity, owns call lifetime and state. */
public final class SonyInCallService extends InCallService {
    public interface Listener {void changed();}
    private static final CopyOnWriteArraySet<Listener> listeners=new CopyOnWriteArraySet<>();
    private static SonyInCallService current;
    private static String lastEnd="Call ended";
    private static final String CHANNEL="sony_native_calls";
    private static final int NOTICE=770;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final List<Call> calls=new ArrayList<>();
    private final Map<Call,Call.Callback> callbacks=new IdentityHashMap<>();
    private final Map<Call,Long> connected=new IdentityHashMap<>();
    private final CallActionTokens<Call> actionTokens=new CallActionTokens<>();
    private final Map<Call,String> contactNames=new IdentityHashMap<>(),lookupNumbers=new IdentityHashMap<>();
    private final ExecutorService contactLookup=Executors.newSingleThreadExecutor();
    private CallAudioState audio;
    private Call toneCall;
    private final Runnable stopTone=()->{if(toneCall!=null){try{toneCall.stopDtmfTone();}catch(RuntimeException ignored){}toneCall=null;}};

    public static void listen(Listener listener){listeners.add(listener);}
    public static void unlisten(Listener listener){listeners.remove(listener);}
    public static boolean hasCalls(){return primary()!=null;}
    static Call primary(){
        SonyInCallService service=current;if(service==null)return null;
        for(Call c:service.calls)if(c.getState()==Call.STATE_RINGING)return c;
        for(Call c:service.calls)if(c.getState()==Call.STATE_ACTIVE)return c;
        for(int i=service.calls.size()-1;i>=0;i--){Call c=service.calls.get(i);if(c.getState()!=Call.STATE_DISCONNECTED)return c;}
        return null;
    }
    static List<Call> all(){return current==null?new ArrayList<>():new ArrayList<>(current.calls);}
    static String endReason(){return lastEnd;}
    static void notificationAction(String token,String action){
        SonyInCallService service=current;if(service==null||token==null||action==null)return;
        Call target=service.actionTokens.take(token);
        if(target==null||!service.calls.contains(target))return;
        try{
            if("answer".equals(action)&&target.getState()==Call.STATE_RINGING)target.answer(VideoProfile.STATE_AUDIO_ONLY);
            else if("decline".equals(action)&&target.getState()==Call.STATE_RINGING)target.reject(false,null);
            else if("end".equals(action)&&target.getState()!=Call.STATE_DISCONNECTED)target.disconnect();
        }catch(RuntimeException ignored){service.publish();}
    }
    static boolean muted(){return current!=null&&current.audio!=null&&current.audio.isMuted();}
    static boolean headset(){
        if(current==null||current.audio==null)return false;
        int route=current.audio.getRoute();
        return route==CallAudioState.ROUTE_BLUETOOTH||route==CallAudioState.ROUTE_WIRED_HEADSET;
    }
    static boolean speaker(){return current!=null&&current.audio!=null&&current.audio.getRoute()==CallAudioState.ROUTE_SPEAKER;}
    static long seconds(Call call){
        if(current==null||call==null)return 0;
        Long start=current.connected.get(call);
        return start==null?0:Math.max(0,(SystemClock.elapsedRealtime()-start)/1000);
    }
    static String identity(Call call){
        if(call==null||call.getDetails()==null)return "Unknown";
        Call.Details details=call.getDetails();
        int presentation=details.getHandlePresentation();
        if(presentation!=android.telecom.TelecomManager.PRESENTATION_ALLOWED)
            return presentation==android.telecom.TelecomManager.PRESENTATION_RESTRICTED?"Withheld":"Unknown";
        String contact=current==null?"":current.allowedContact(call);
        if(contact!=null&&!contact.isEmpty())return contact;
        if(details.getCallerDisplayNamePresentation()==android.telecom.TelecomManager.PRESENTATION_ALLOWED){
            String name=details.getCallerDisplayName();if(name!=null&&!name.isEmpty())return name;
        }
        return number(call).isEmpty()?"Unknown":number(call);
    }
    private String allowedContact(Call call){
        String handle=number(call);
        if(handle.isEmpty()||!handle.equals(lookupNumbers.get(call))
                ||checkSelfPermission(Manifest.permission.READ_CONTACTS)!=PackageManager.PERMISSION_GRANTED)return "";
        String name=contactNames.get(call);
        return name==null?"":name;
    }
    static String number(Call call){
        if(call==null||call.getDetails()==null)return "";
        Call.Details details=call.getDetails();
        if(details.getHandlePresentation()!=android.telecom.TelecomManager.PRESENTATION_ALLOWED||details.getHandle()==null)return "";
        String value=details.getHandle().getSchemeSpecificPart();
        if(value==null)return "";
        int end=0;
        while(end<value.length()&&",;".indexOf(value.charAt(end))<0)end++;
        return value.substring(0,end);
    }
    static String state(Call call){
        if(call==null)return lastEnd;
        switch(call.getState()){
            case Call.STATE_RINGING:return "Incoming call";
            case Call.STATE_DIALING:case Call.STATE_CONNECTING:return "Calling";
            case Call.STATE_SELECT_PHONE_ACCOUNT:return "Select calling account";
            case Call.STATE_ACTIVE:return "Ongoing call";
            case Call.STATE_HOLDING:return "On hold";
            case Call.STATE_DISCONNECTING:return "Ending call";
            case Call.STATE_DISCONNECTED:return "Call ended";
            case Call.STATE_NEW:return "Connecting";
            default:return "Call";
        }
    }
    static String answer(){Call call=primary();if(call==null||call.getState()!=Call.STATE_RINGING)return "No incoming call";
        try{call.answer(VideoProfile.STATE_AUDIO_ONLY);return null;}catch(RuntimeException ex){return "Unable to answer this call";}}
    static String end(){Call call=primary();if(call==null)return null;
        try{if(call.getState()==Call.STATE_RINGING)call.reject(false,null);else call.disconnect();return null;}
        catch(RuntimeException ex){return "Unable to end this call";}}
    static String hold(){Call call=primary();if(call==null)return "No ongoing call";
        try{if(call.getState()==Call.STATE_HOLDING&&call.getDetails().can(Call.Details.CAPABILITY_HOLD))call.unhold();
            else if(call.getState()==Call.STATE_ACTIVE&&call.getDetails().can(Call.Details.CAPABILITY_HOLD))call.hold();
            else return "Hold is unavailable for this call";return null;
        }catch(RuntimeException ex){return "Unable to change hold state";}}
    static String resumeHeld(){
        for(Call call:all())if(call.getState()==Call.STATE_HOLDING&&call.getDetails().can(Call.Details.CAPABILITY_HOLD)){try{call.unhold();return null;}catch(RuntimeException ex){return "Unable to resume call";}}
        return "No held call";
    }
    static String mute(){
        if(current==null||primary()==null||current.audio==null)return "Call audio is unavailable";
        try{current.setMuted(!muted());return null;}catch(RuntimeException ex){return "Unable to mute call";}
    }
    static String speakerphone(){
        if(current==null||primary()==null||current.audio==null)return "Call audio is unavailable";
        int target=speaker()?CallAudioState.ROUTE_WIRED_OR_EARPIECE:CallAudioState.ROUTE_SPEAKER;
        if(!speaker()&&(current.audio.getSupportedRouteMask()&CallAudioState.ROUTE_SPEAKER)==0)return "Speaker is unavailable";
        try{current.setAudioRoute(target);return null;}catch(RuntimeException ex){return "Unable to change audio route";}
    }
    static String dtmf(char digit){
        Call call=primary();if(call==null||call.getState()!=Call.STATE_ACTIVE)return "DTMF needs an answered call";
        if("0123456789*#".indexOf(digit)<0)return null;
        try{SonyInCallService service=current;service.main.removeCallbacks(service.stopTone);service.stopTone.run();
            call.playDtmfTone(digit);service.toneCall=call;service.main.postDelayed(service.stopTone,180);return null;
        }catch(RuntimeException ex){return "Unable to send tone";}
    }
    private dev.k770.nativeui.answer.CallerAnnouncer announcer;
    private final Map<Call,Boolean> quiet=new IdentityHashMap<>();
    static void silenceAnnouncement(){
        SonyInCallService service=current;
        if(service==null)return;
        for(Call c:service.calls)if(c.getState()==Call.STATE_RINGING)service.quiet.put(c,true);
        if(service.announcer!=null)service.announcer.update(null,"");
    }
    @Override public void onSilenceRinger(){if(current==this)silenceAnnouncement();}
    @Override public void onCreate(){super.onCreate();current=this;
        announcer=new dev.k770.nativeui.answer.CallerAnnouncer(this);
        NotificationManager manager=getSystemService(NotificationManager.class);
        if(manager!=null){NotificationChannel channel=new NotificationChannel(CHANNEL,"Phone calls",NotificationManager.IMPORTANCE_HIGH);
            // Telecom retains ringing responsibility (IN_CALL_SERVICE_RINGING=false).
            channel.setSound(null,null);channel.enableVibration(false);channel.setLockscreenVisibility(Notification.VISIBILITY_PRIVATE);manager.createNotificationChannel(channel);}
    }
    @Override public void onCallAdded(Call call){super.onCallAdded(call);lastEnd="Call ended";calls.add(call);
        Call.Callback callback=new Call.Callback(){
            @Override public void onStateChanged(Call changed,int state){updateConnection(changed);publish();}
            @Override public void onDetailsChanged(Call changed,Call.Details details){updateConnection(changed);lookupContact(changed);publish();}
            @Override public void onCallDestroyed(Call changed){removed(changed);}
            @Override public void onPostDialWait(Call changed,String remaining){publish();}
        };
        callbacks.put(call,callback);call.registerCallback(callback,main);updateConnection(call);lookupContact(call);publish();
        // A system-bound InCallService may bring its call UI forward. Notifications
        // remain available if a vendor's background-activity policy refuses it.
        showUi();
    }
    private void updateConnection(Call call){
        if(call.getDetails()!=null&&call.getDetails().getConnectTimeMillis()>0&&!connected.containsKey(call)){
            long elapsed=Math.max(0,System.currentTimeMillis()-call.getDetails().getConnectTimeMillis());
            connected.put(call,SystemClock.elapsedRealtime()-elapsed);
        }
        if(call.getState()==Call.STATE_ACTIVE&&!connected.containsKey(call))
            connected.put(call,SystemClock.elapsedRealtime());
        if(call.getState()==Call.STATE_DISCONNECTED){
            CharSequence reason=call.getDetails()==null||call.getDetails().getDisconnectCause()==null?null:call.getDetails().getDisconnectCause().getLabel();
            lastEnd=reason==null||reason.length()==0?"Call ended":reason.toString();
        }
    }
    private void lookupContact(Call call){
        String number=number(call);
        if(number.equals(lookupNumbers.get(call)))return;
        lookupNumbers.put(call,number);contactNames.remove(call);
        if(number.isEmpty()||checkSelfPermission(Manifest.permission.READ_CONTACTS)!=PackageManager.PERMISSION_GRANTED)return;
        contactLookup.execute(()->{
            String name=null;
            try(Cursor c=getContentResolver().query(Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI,Uri.encode(number)),
                    new String[]{ContactsContract.PhoneLookup.DISPLAY_NAME},null,null,null)){
                if(c!=null&&c.moveToFirst())name=c.getString(0);
            }catch(RuntimeException ignored){/* Number remains usable without contacts access. */}
            final String result=name;
            main.post(()->{if(current!=this||!calls.contains(call)||!number.equals(lookupNumbers.get(call)))return;
                if(result!=null)contactNames.put(call,result);publish();});
        });
    }
    private void removed(Call call){
        updateConnection(call);Call.Callback callback=callbacks.remove(call);if(callback!=null)call.unregisterCallback(callback);
        calls.remove(call);quiet.remove(call);connected.remove(call);actionTokens.forget(call);contactNames.remove(call);lookupNumbers.remove(call);
        if(toneCall==call){main.removeCallbacks(stopTone);stopTone.run();}publish();
    }
    @Override public void onCallRemoved(Call call){removed(call);super.onCallRemoved(call);}
    @Override public void onCallAudioStateChanged(CallAudioState state){audio=state;publish();}
    @Override public void onBringToForeground(boolean showDialpad){showUi();}
    private void showUi(){try{startActivity(new Intent(this,NativeCallActivity.class).putExtra(NativeCallActivity.EXTRA_IN_CALL,true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_SINGLE_TOP));}catch(RuntimeException ignored){/* notification fallback */}}
    private void publish(){
        if(announcer!=null){
            Call ringing=current==this?primary():null;
            // Keep a waiting caller private while another call is in progress.
            if(ringing==null||ringing.getState()!=Call.STATE_RINGING||calls.size()!=1||quiet.containsKey(ringing))ringing=null;
            announcer.update(ringing,ringing==null?"":allowedContact(ringing));
        }
        for(Listener listener:listeners)listener.changed();notifyCall();
    }
    private void notifyCall(){
        NotificationManager manager=getSystemService(NotificationManager.class);if(manager==null)return;
        Call call=primary();if(call==null){manager.cancel(NOTICE);return;}
        boolean incoming=call.getState()==Call.STATE_RINGING;
        Intent intent=new Intent(this,NativeCallActivity.class).putExtra(NativeCallActivity.EXTRA_IN_CALL,true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_SINGLE_TOP);
        android.os.Bundle options=null;
        if(Build.VERSION.SDK_INT>=35){ActivityOptions opt=ActivityOptions.makeBasic();
            opt.setPendingIntentCreatorBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED);options=opt.toBundle();}
        PendingIntent open=PendingIntent.getActivity(this,NOTICE,intent,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE,options);
        Notification publicNotice=new Notification.Builder(this,CHANNEL).setSmallIcon(android.R.drawable.sym_call_incoming)
                .setContentTitle("Phone call").setContentText(state(call)).build();
        Notification.Builder builder=new Notification.Builder(this,CHANNEL).setSmallIcon(incoming?android.R.drawable.sym_call_incoming:android.R.drawable.sym_call_outgoing)
                .setContentTitle(identity(call)).setContentText(state(call)).setCategory(Notification.CATEGORY_CALL)
                .setVisibility(Notification.VISIBILITY_PRIVATE).setPublicVersion(publicNotice).setOngoing(true)
                .setOnlyAlertOnce(true).setContentIntent(open);
        if(Build.VERSION.SDK_INT>=31){
            String token=actionTokens.issue(call);
            Person person=new Person.Builder().setName(identity(call)).setImportant(true).build();
            if(incoming){
                Intent answerIntent=new Intent(this,NativeCallActivity.class).setData(Uri.parse("sony-call-action:"+token))
                        .putExtra(NativeCallActivity.EXTRA_IN_CALL,true).putExtra(PhoneCallActionReceiver.EXTRA_TOKEN,token)
                        .putExtra(PhoneCallActionReceiver.EXTRA_ACTION,"answer").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_SINGLE_TOP);
                PendingIntent answer=PendingIntent.getActivity(this,NOTICE+1,answerIntent,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE,options);
                builder.setStyle(Notification.CallStyle.forIncomingCall(person,actionIntent(token,"decline"),answer));
            }else builder.setStyle(Notification.CallStyle.forOngoingCall(person,actionIntent(token,"end")));
        }
        // Android 14+ respects the user's full-screen-intent access decision.
        if(incoming&&(Build.VERSION.SDK_INT<34||manager.canUseFullScreenIntent()))builder.setFullScreenIntent(open,true);
        try{manager.notify(NOTICE,builder.build());}catch(SecurityException ignored){/* notification access denied */}
    }
    private PendingIntent actionIntent(String token,String action){
        Intent intent=new Intent(this,PhoneCallActionReceiver.class).setData(Uri.parse("sony-call-action:"+token+"/"+action))
                .putExtra(PhoneCallActionReceiver.EXTRA_TOKEN,token).putExtra(PhoneCallActionReceiver.EXTRA_ACTION,action);
        return PendingIntent.getBroadcast(this,NOTICE,intent,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
    }
    @Override public void onDestroy(){
        if(announcer!=null){announcer.close();announcer=null;}
        main.removeCallbacks(stopTone);stopTone.run();
        for(Map.Entry<Call,Call.Callback> entry:callbacks.entrySet())entry.getKey().unregisterCallback(entry.getValue());
        callbacks.clear();quiet.clear();connected.clear();actionTokens.clear();contactNames.clear();lookupNumbers.clear();contactLookup.shutdown();calls.clear();if(current==this)current=null;
        NotificationManager manager=getSystemService(NotificationManager.class);if(manager!=null)manager.cancel(NOTICE);
        for(Listener listener:listeners)listener.changed();super.onDestroy();
    }
}
