package dev.k770.nativeui.push;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.provider.Telephony;
import java.io.IOException;

/** Passive Service Indication delivery only. The manifest requires BROADCAST_WAP_PUSH. */
public final class PushReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context,Intent intent){
        if(intent==null||!Telephony.Sms.Intents.WAP_PUSH_RECEIVED_ACTION.equals(intent.getAction())
                ||!"application/vnd.wap.sic".equals(intent.getType()))return;
        try{
            if(!context.getPackageName().equals(Telephony.Sms.getDefaultSmsPackage(context)))return;
            new PushStore(context).receive(intent.getStringExtra("service_center"),
                intent.getStringExtra("address"),intent.getByteArrayExtra("data"));
        }catch(IOException|RuntimeException ignored){
            // Unsupported payloads and missing privileges never launch an app or trigger a fetch.
        }
    }
}
