package dev.k770.nativeui.messages;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.provider.Telephony;
import android.telephony.SmsMessage;

/** Private explicit PendingIntent target; state is persisted before any modem dispatch. */
public final class SmsStatusReceiver extends BroadcastReceiver {
    private static SharedPreferences state(Context c){return c.getSharedPreferences("sony_sms_status",Context.MODE_PRIVATE);}
    static boolean initialize(Context c,String token,long id,int count){return initialize(c,token,id,count,true);}
    static boolean initialize(Context c,String token,long id,int count,boolean reports){String zeros="0";for(int i=1;i<count;i++)zeros+=",0";return state(c).edit().putLong(token+".id",id).putString(token+".sent",zeros).putString(token+".delivered",reports?zeros:"").putBoolean(token+".reports",reports).commit();}
    static PendingIntent pending(Context c,String token,long id,int part,boolean delivery){
        Intent intent=new Intent(c,SmsStatusReceiver.class).setAction(delivery?"dev.k770.SMS_DELIVERED":"dev.k770.SMS_SENT")
                .setData(Uri.parse("sony-sms://"+token+"/"+(delivery?"delivered":"sent")+"/"+part))
                .putExtra("token",token).putExtra("message_id",id).putExtra("part",part).putExtra("delivery",delivery);
        // Telephony fills in errorCode / delivery-report PDU. Immutable callbacks discard
        // those system extras. Restrict mutable callbacks to this explicit private receiver.
        return PendingIntent.getBroadcast(c,0,intent,(delivery?0:PendingIntent.FLAG_ONE_SHOT)|(Build.VERSION.SDK_INT>=31?PendingIntent.FLAG_MUTABLE:0));
    }
    @Override public void onReceive(Context c,Intent intent){
        // goAsync() detaches the receiver's PendingResult; capture its result first.
        final int result=getResultCode();final PendingResult pending=goAsync();Context app=c.getApplicationContext();
        MessageRepository.IO.execute(()->{try{record(app,intent,result);}catch(Exception e){android.util.Log.e("SonyMessages","Unable to record modem status",e);}finally{pending.finish();}});
    }
    static int[] decode(String s){if(s==null||s.isEmpty())return new int[0];String[] bits=s.split(",");int[] out=new int[bits.length];for(int i=0;i<bits.length;i++)out[i]=Integer.parseInt(bits[i]);return out;}
    private static String encode(int[] a){StringBuilder s=new StringBuilder();for(int i=0;i<a.length;i++){if(i>0)s.append(',');s.append(a[i]);}return s.toString();}
    static void failDispatch(Context c,String token,long id,String error){state(c).edit().putBoolean(token+".failed",true).apply();failed(c,id,error,0);}
    private static void failed(Context c,long id,String error,int code){
        new MessageRepository(c).preferences.edit().putString("error."+id,error).apply();
        if(SmsAccess.isDefault(c)){ContentValues v=new ContentValues();v.put("type",Telephony.Sms.MESSAGE_TYPE_FAILED);v.put("status",Telephony.Sms.STATUS_FAILED);v.put("error_code",code);c.getContentResolver().update(ContentUris.withAppendedId(Telephony.Sms.CONTENT_URI,id),v,null,null);}
        MessageNotifications.failure(c,id,error);
    }
    private static void record(Context c,Intent intent,int result){
        if(intent==null)return;String token=intent.getStringExtra("token");long id=intent.getLongExtra("message_id",-1);int part=intent.getIntExtra("part",-1);boolean delivery=intent.getBooleanExtra("delivery",false);
        SharedPreferences p=state(c);if(token==null||p.getLong(token+".id",-2)!=id)return;
        // Persisted per dispatch, independent of subsequent preference changes. Old records requested reports.
        boolean reports=p.getBoolean(token+".reports",true);if(delivery&&!reports)return;
        String key=token+(delivery?".delivered":".sent");int[] parts=decode(p.getString(key,null));if(part<0||part>=parts.length||parts[part]!=0)return;
        if(delivery){
            byte[] pdu=intent.getByteArrayExtra("pdu");String format=intent.getStringExtra("format");
            // Never infer delivery from an empty callback or a merely pending report.
            if(pdu==null)return;
            SmsMessage report=format==null?SmsMessage.createFromPdu(pdu):SmsMessage.createFromPdu(pdu,format);
            if(report==null)return;int status=report.getStatus();if(status<0||status>=32&&status<64)return;parts[part]=status>=64?-1:1;
        }else parts[part]=result==Activity.RESULT_OK?1:-1;
        p.edit().putString(key,encode(parts)).commit();int aggregate=MessageRules.aggregate(parts);
        if(!delivery&&aggregate<0){p.edit().putBoolean(token+".failed",true).apply();failed(c,id,MessageRules.sentError(result,intent.getIntExtra("errorCode",0)),result);return;}
        if(!SmsAccess.isDefault(c))return;
        if(!delivery&&aggregate==1&&!p.getBoolean(token+".failed",false)){
            int deliveryState=MessageRules.aggregate(decode(p.getString(token+".delivered",null)));
            ContentValues v=new ContentValues();v.put("type",Telephony.Sms.MESSAGE_TYPE_SENT);v.put("status",MessageDispatchPolicy.sentStatus(reports,deliveryState));c.getContentResolver().update(ContentUris.withAppendedId(Telephony.Sms.CONTENT_URI,id),v,null,null);
        }
        if(delivery&&aggregate!=0&&!p.getBoolean(token+".failed",false)){
            ContentValues v=new ContentValues();v.put("status",aggregate>0?Telephony.Sms.STATUS_COMPLETE:Telephony.Sms.STATUS_FAILED);c.getContentResolver().update(ContentUris.withAppendedId(Telephony.Sms.CONTENT_URI,id),v,null,null);
        }
    }
}
