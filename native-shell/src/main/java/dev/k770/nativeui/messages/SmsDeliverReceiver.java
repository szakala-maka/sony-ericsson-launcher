package dev.k770.nativeui.messages;

import android.content.BroadcastReceiver;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.provider.Telephony;
import android.telephony.SmsMessage;
import java.util.LinkedHashMap;
import java.util.Map;

/** Manifest must require BROADCAST_SMS. Only SMS_DELIVER is persisted by the current role holder. */
public final class SmsDeliverReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context,Intent intent){
        if(intent==null||!Telephony.Sms.Intents.SMS_DELIVER_ACTION.equals(intent.getAction())||!SmsAccess.isDefault(context))return;
        final PendingResult pending=goAsync();Context app=context.getApplicationContext();
        MessageRepository.IO.execute(()->{try{persist(app,intent);}catch(Exception e){android.util.Log.e("SonyMessages","Incoming SMS could not be stored",e);}finally{pending.finish();}});
    }
    private static void persist(Context c,Intent intent){
        if(!SmsAccess.isDefault(c))return;
        SmsMessage[] parts=Telephony.Sms.Intents.getMessagesFromIntent(intent);if(parts==null||parts.length==0)return;
        Map<String,StringBuilder> bodies=new LinkedHashMap<>();Map<String,SmsMessage> first=new LinkedHashMap<>();
        for(SmsMessage p:parts){if(p==null)continue;String address=p.getDisplayOriginatingAddress();if(address==null)address="Unknown";StringBuilder body=bodies.get(address);if(body==null){body=new StringBuilder();bodies.put(address,body);first.put(address,p);}String text=p.getDisplayMessageBody();if(text!=null)body.append(text);}
        for(Map.Entry<String,StringBuilder> item:bodies.entrySet()){
            SmsMessage original=first.get(item.getKey());ContentValues values=new ContentValues();
            values.put("address",item.getKey());values.put("body",item.getValue().toString());values.put("date",System.currentTimeMillis());values.put("date_sent",original.getTimestampMillis());values.put("read",0);values.put("seen",0);values.put("type",Telephony.Sms.MESSAGE_TYPE_INBOX);values.put("status",Telephony.Sms.STATUS_NONE);values.put("protocol",original.getProtocolIdentifier());values.put("reply_path_present",original.isReplyPathPresent()?1:0);
            String service=original.getServiceCenterAddress();if(service!=null)values.put("service_center",service);
            long thread=Telephony.Threads.getOrCreateThreadId(c,item.getKey());values.put("thread_id",thread);
            int subscription=intent.getIntExtra("subscription",intent.getIntExtra("android.telephony.extra.SUBSCRIPTION_INDEX",-1));if(subscription>=0)values.put("sub_id",subscription);
            Uri row=c.getContentResolver().insert(Telephony.Sms.Inbox.CONTENT_URI,values);if(row==null)throw new IllegalStateException("SMS provider rejected incoming message");
            MessageNotifications.incoming(c,ContentUris.parseId(row),thread,item.getKey());
        }
    }
}
