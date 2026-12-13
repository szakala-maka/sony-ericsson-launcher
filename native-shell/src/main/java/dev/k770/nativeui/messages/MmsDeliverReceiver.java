package dev.k770.nativeui.messages;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.provider.Telephony;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.json.JSONObject;

/** Protected WAP endpoint: preserves raw payload and indexes a local native MMS notification. */
public final class MmsDeliverReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context,Intent intent){
        if(intent==null||!Telephony.Sms.Intents.WAP_PUSH_DELIVER_ACTION.equals(intent.getAction())||!"application/vnd.wap.mms-message".equals(intent.getType())||!SmsAccess.isDefault(context))return;
        byte[] raw=intent.getByteArrayExtra("data");if(raw==null||raw.length==0||raw.length>dev.k770.nativeui.mms.MmsMessage.MAX_BYTES)return;
        byte[] header=intent.getByteArrayExtra("header");if(header!=null&&header.length>65536)return;final PendingResult pending=goAsync();Context app=context.getApplicationContext();
        MessageRepository.IO.execute(()->{try{
            if(!SmsAccess.isDefault(app))return;
            File dir=new File(app.getFilesDir(),"mms-wap");if(!dir.exists()&&!dir.mkdirs())throw new IllegalStateException("MMS archive unavailable");
            // Index first; archival capacity cannot trigger a network fallback.
            boolean alert=dev.k770.nativeui.mms.MmsBackend.receive(app,raw,intent.getIntExtra("subscription",-1));
            File[] archived=dir.listFiles();if(archived==null)throw new IllegalStateException("MMS archive unavailable");long archivedBytes=0;for(File file:archived)archivedBytes+=file.length();if(archived.length>=600||archivedBytes+raw.length+(header==null?0:header.length)>32L*1024*1024)throw new IllegalStateException("MMS raw archive full");
            String id=System.currentTimeMillis()+"-"+UUID.randomUUID();
            try(FileOutputStream file=new FileOutputStream(new File(dir,id+".pdu"))){file.write(raw);file.getFD().sync();}
            if(header!=null)try(FileOutputStream file=new FileOutputStream(new File(dir,id+".header"))){file.write(header);file.getFD().sync();}
            JSONObject metadata=new JSONObject();metadata.put("received_at",System.currentTimeMillis());metadata.put("mime","application/vnd.wap.mms-message");metadata.put("subscription",intent.getIntExtra("subscription",-1));metadata.put("transaction_id",intent.getIntExtra("transactionId",-1));metadata.put("pdu_type",intent.getIntExtra("pduType",-1));metadata.put("data_bytes",raw.length);metadata.put("header_bytes",header==null?0:header.length);
            try(FileOutputStream file=new FileOutputStream(new File(dir,id+".json"))){file.write(metadata.toString().getBytes(StandardCharsets.UTF_8));file.getFD().sync();}
            if(!alert)return;
            MessageRepository repo=new MessageRepository(app);int count=repo.preferences.getInt("mms.pending",0);repo.preferences.edit().putInt("mms.pending",count+1).putLong("mms.latest",System.currentTimeMillis()).putString("mms.lastFile",id).putInt("mms.lastSubscription",intent.getIntExtra("subscription",-1)).putInt("mms.lastTransaction",intent.getIntExtra("transactionId",-1)).putInt("mms.lastPduType",intent.getIntExtra("pduType",-1)).apply();
            MessageNotifications.mms(app);
        }catch(Exception e){/* Preserve private bytes already written; never log addresses, URLs or content. */}finally{pending.finish();}});
    }
}
