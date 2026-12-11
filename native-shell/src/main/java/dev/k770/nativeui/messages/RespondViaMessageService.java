package dev.k770.nativeui.messages;

import android.app.Service;
import android.content.Intent;
import android.os.Bundle;
import android.os.IBinder;

/** Protected by SEND_RESPOND_VIA_MESSAGE in the manifest; even trusted requests require review. */
public final class RespondViaMessageService extends Service {
    @Override public IBinder onBind(Intent intent){return null;}
    @Override public int onStartCommand(Intent intent,int flags,int startId){
        if(intent!=null&&"android.intent.action.RESPOND_VIA_MESSAGE".equals(intent.getAction())&&intent.getData()!=null&&SmsAccess.isDefault(this)){
            String scheme=intent.getData().getScheme();String body=intent.getStringExtra(Intent.EXTRA_TEXT);
            if(("sms".equals(scheme)||"smsto".equals(scheme)||"mms".equals(scheme)||"mmsto".equals(scheme))&&body!=null&&!body.trim().isEmpty()){
                Bundle args=MessagesContract.composeArguments(intent);
                // Background launch restrictions may suppress an Activity; a notification remains usable.
                MessageNotifications.composer(this,args);
                try{startActivity(MessagesContract.launch(this,"Msg_WriteNew",args));}catch(RuntimeException ignored){}
            }
        }
        stopSelf(startId);return START_NOT_STICKY;
    }
}
