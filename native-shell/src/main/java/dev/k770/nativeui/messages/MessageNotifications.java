package dev.k770.nativeui.messages;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;

final class MessageNotifications {
    private static final String CHANNEL="sony_messages";
    private MessageNotifications(){}
    static void incoming(Context c,long id,long thread,String sender){if(!new MessageSettings(c).alerts())return;Bundle args=new Bundle();args.putLong(MessagesContract.MESSAGE_ID,id);args.putLong(MessagesContract.THREAD_ID,thread);show(c,id,"New message",sender==null?"Inbox":sender,"Msg_Inbox",args);}
    static void failure(Context c,long id,String reason){Bundle args=new Bundle();args.putLong(MessagesContract.MESSAGE_ID,id);show(c,id,"Message not sent",reason,"Msg_Outbox",args);}
    static void mms(Context c){if(new MessageSettings(c).alerts())show(c,-770,"Multimedia message received","Open Multimedia messages in Inbox to review","Msg_Inbox",new Bundle());}
    static void composer(Context c,Bundle args){show(c,-771,"Message reply","Open to review and send","Msg_WriteNew",args);}
    private static void show(Context c,long id,String title,String body,String entry,Bundle args){
        try{NotificationManager manager=c.getSystemService(NotificationManager.class);if(manager==null)return;
            NotificationChannel channel=new NotificationChannel(CHANNEL,"Messages",NotificationManager.IMPORTANCE_DEFAULT);channel.setDescription("Native Sony message inbox and send status");manager.createNotificationChannel(channel);
            Intent open=MessagesContract.launch(c,entry,args).setData(Uri.parse("sony-message://notification/"+id));
            PendingIntent content=PendingIntent.getActivity(c,0,open,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
            Notification notification=new Notification.Builder(c,CHANNEL).setSmallIcon(android.R.drawable.stat_notify_chat).setContentTitle(title).setContentText(body)
                    .setContentIntent(content).setAutoCancel(true).setCategory(Notification.CATEGORY_MESSAGE).setVisibility(Notification.VISIBILITY_PRIVATE)
                    .setPublicVersion(new Notification.Builder(c,CHANNEL).setSmallIcon(android.R.drawable.stat_notify_chat).setContentTitle("Messages").build()).build();
            manager.notify("sony-message",notificationId(id),notification);
        }catch(SecurityException ignored){/* Notification denial must never discard the incoming SMS. */}
    }
    private static int notificationId(long id){return (int)(id^(id>>>32));}
    static void cancel(Context c,long id){NotificationManager n=c.getSystemService(NotificationManager.class);if(n!=null)n.cancel("sony-message",notificationId(id));}
}
