package dev.k770.nativeui.messages;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.media.AudioAttributes;
import android.net.Uri;

/** Stable, finite channels. Never delete or recreate a channel to reset user choices. */
final class MessageChannels {
    static final String BASE="sony_messages";
    private MessageChannels(){}

    static String id(int tone){
        return tone==MessageTones.DEFAULT?BASE:BASE+"_"+MessageTones.name(tone);
    }
    static Uri sound(Context context,int tone){
        if(tone<0||tone>=MessageTones.SILENT)throw new IllegalArgumentException("Not a sound");
        return Uri.parse("android.resource://"+context.getPackageName()+"/raw/"+MessageTones.name(tone));
    }
    static NotificationChannel definition(Context context,int tone){
        boolean base=tone==MessageTones.DEFAULT, quiet=tone==MessageTones.SILENT;
        NotificationChannel channel=new NotificationChannel(id(tone),
                base?"Messages":"Messages - "+MessageTones.label(tone),
                quiet?NotificationManager.IMPORTANCE_LOW:NotificationManager.IMPORTANCE_DEFAULT);
        channel.setDescription(base?"Native Sony message inbox and send status":"Incoming K770 text and picture messages");
        if(!base){
            AudioAttributes attrs=new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build();
            channel.setSound(quiet?null:sound(context,tone),attrs);
        }
        return channel;
    }
    static NotificationChannel ensure(Context context,NotificationManager manager,int tone){
        NotificationChannel current=manager.getNotificationChannel(id(tone));
        if(current!=null)return current;
        manager.createNotificationChannel(definition(context,tone));
        NotificationChannel saved=manager.getNotificationChannel(id(tone));
        if(saved==null)throw new IllegalStateException("Android did not create the message channel");
        return saved;
    }
    static boolean blocked(NotificationChannel channel){
        return channel!=null&&channel.getImportance()==NotificationManager.IMPORTANCE_NONE;
    }
    static boolean quiet(NotificationChannel channel){
        return channel!=null&&(channel.getImportance()<NotificationManager.IMPORTANCE_DEFAULT||channel.getSound()==null);
    }

    /** Respect a blocked or quiet original Messages channel even after a later Android change. */
    static String route(NotificationChannel base,NotificationChannel chosen){
        if(blocked(base)||blocked(chosen))return null;
        if(quiet(base)&&!quiet(chosen))return BASE;
        return chosen.getId();
    }
    static String forPost(Context context,NotificationManager manager,boolean incoming,MessageSettings settings){
        if(incoming&&!settings.alerts())return null;
        int tone=incoming?settings.tone():MessageTones.DEFAULT;
        NotificationChannel base=ensure(context,manager,MessageTones.DEFAULT);
        if(tone==MessageTones.DEFAULT)return base.getId();
        if(blocked(base))return null;
        return route(base,ensure(context,manager,tone));
    }
}
