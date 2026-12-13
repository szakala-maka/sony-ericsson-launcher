package dev.k770.nativeui.messages;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Intent;
import android.provider.Settings;
import dev.k770.nativeui.SonyUi;
import dev.k770.nativeui.sounds.SoundPlayback;
import java.util.function.Consumer;

/** Preview is the only audio the picker itself plays. Incoming sounds belong to Android. */
final class MessageToneDevice {
    private final SonyUi ui;
    private final Consumer<String> result;
    private SoundPlayback playback;

    MessageToneDevice(SonyUi ui,Consumer<String> result){this.ui=ui;this.result=result;}
    boolean playing(){return playback!=null&&playback.playing();}
    void stop(){if(playback!=null)playback.stop();}
    void preview(int row){
        if(!ui.activity.hasWindowFocus())return;
        if(playback==null)playback=new SoundPlayback(ui.activity,result,()->{});
        playback.previewMessage(MessageChannels.sound(ui.activity,row));
    }
    private NotificationManager manager(){
        NotificationManager manager=ui.activity.getSystemService(NotificationManager.class);
        if(manager==null)throw new IllegalStateException("Notifications unavailable");
        return manager;
    }
    String status(int tone){
        try{
            NotificationManager manager=manager();
            if(!manager.areNotificationsEnabled())return "Allow K770 notifications in Android to receive alerts.";
            NotificationChannel base=manager.getNotificationChannel(MessageChannels.BASE);
            NotificationChannel chosen=manager.getNotificationChannel(MessageChannels.id(tone));
            if(MessageChannels.blocked(base))return "Android has blocked the Messages channel.";
            if(MessageChannels.blocked(chosen))return "Android has blocked this tone's channel.";
            if(MessageChannels.quiet(base))return "The Android Messages channel is quiet.";
            if(chosen==null)return "Android creates the channel on first use.";
            if(MessageChannels.quiet(chosen))return "The selected channel is quiet.";
            if(tone!=MessageTones.DEFAULT&&(tone==MessageTones.SILENT||
                    !MessageChannels.sound(ui.activity,tone).equals(chosen.getSound())))
                return "Android has a different sound set for this channel.";
            return "Android controls sound, volume and Do Not Disturb.";
        }catch(RuntimeException unavailable){return "Cannot check Android notification settings.";}
    }
    void settings(int tone,boolean app){
        try{
            Intent intent=new Intent(app?Settings.ACTION_APP_NOTIFICATION_SETTINGS:Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE,ui.activity.getPackageName());
            if(!app){
                NotificationChannel selected=MessageChannels.ensure(ui.activity,manager(),tone);
                intent.putExtra(Settings.EXTRA_CHANNEL_ID,selected.getId());
            }
            ui.activity.startActivity(intent);
        }catch(RuntimeException unavailable){result.accept("Android notification settings unavailable.");}
    }
}
