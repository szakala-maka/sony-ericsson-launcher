package dev.k770.nativeui.messages;

import android.app.Activity;
import android.app.Instrumentation;
import android.app.PendingIntent;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.SystemClock;
import android.provider.Telephony;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Real Android result delivery and provider updates; never dispatches a modem SMS. */
public final class SmsStatusDeviceTest extends Instrumentation {
    private int checks;
    private long cleanupId=-1;
    private final StringBuilder log=new StringBuilder();
    private void check(boolean ok,String label){if(!ok)throw new AssertionError(label);checks++;log.append("PASS ").append(label).append('\n');}
    @Override public void onCreate(Bundle args){super.onCreate(args);if(args!=null)try{cleanupId=Long.parseLong(args.getString("cleanup_fixture_id","-1"));}catch(NumberFormatException ignored){}start();}
    @Override public void onStart(){
        Context context=getTargetContext();Uri row=null;String token="test-"+UUID.randomUUID();
        List<PendingIntent> callbacks=new ArrayList<>();Bundle result=new Bundle();int finish=Activity.RESULT_OK;
        try{
            check(SmsAccess.isDefault(context)&&SmsAccess.canRead(context),"existing SMS role/read access required; enrollment unchanged");
            if(cleanupId>0){
                check(context.getContentResolver().delete(ContentUris.withAppendedId(Telephony.Sms.CONTENT_URI,cleanupId),"address=? AND body=?",new String[]{"5550109","Synthetic callback-only fixture"})==1,"explicit previous synthetic fixture removed");
                android.content.SharedPreferences tracking=context.getSharedPreferences("sony_sms_status",0);
                android.content.SharedPreferences.Editor edit=tracking.edit();
                for(java.util.Map.Entry<String,?> entry:tracking.getAll().entrySet())if(entry.getKey().startsWith("test-")&&entry.getKey().endsWith(".id")&&Long.valueOf(cleanupId).equals(entry.getValue())){
                    String old=entry.getKey().substring(0,entry.getKey().length()-3);edit.remove(old+".id").remove(old+".sent").remove(old+".delivered").remove(old+".failed");
                }
                check(edit.commit(),"previous synthetic tracking removed");
            }
            ContentValues values=new ContentValues();values.put("address","5550109");values.put("body","Synthetic callback-only fixture");
            values.put("date",System.currentTimeMillis());values.put("read",1);values.put("type",Telephony.Sms.MESSAGE_TYPE_OUTBOX);values.put("status",Telephony.Sms.STATUS_PENDING);
            row=context.getContentResolver().insert(Telephony.Sms.Outbox.CONTENT_URI,values);check(row!=null,"isolated provider fixture created");
            long id=ContentUris.parseId(row);row=ContentUris.withAppendedId(Telephony.Sms.CONTENT_URI,id);check(SmsStatusReceiver.initialize(context,token,id,2),"multipart tracking persisted");
            PendingIntent first=SmsStatusReceiver.pending(context,token,id,0,false),second=SmsStatusReceiver.pending(context,token,id,1,false);
            callbacks.add(first);callbacks.add(second);
            first.send(context,Activity.RESULT_OK,null);
            awaitPart(context,token,"1,0");check(type(context,row)==Telephony.Sms.MESSAGE_TYPE_OUTBOX,"first part success retains outbox");
            second.send(context,Activity.RESULT_OK,null);
            long deadline=SystemClock.uptimeMillis()+10000;
            while(type(context,row)!=Telephony.Sms.MESSAGE_TYPE_SENT&&SystemClock.uptimeMillis()<deadline)SystemClock.sleep(25);
            check(type(context,row)==Telephony.Sms.MESSAGE_TYPE_SENT,"RESULT_OK survives goAsync and both parts become Sent");
            check(!context.getSharedPreferences("sony_sms_status",0).getBoolean(token+".failed",false),"successful callback never marks message failed");
            try(Cursor c=context.getContentResolver().query(row,new String[]{"status"},null,null,null)){
                check(c!=null&&c.moveToFirst()&&c.getInt(0)==Telephony.Sms.STATUS_PENDING,"sending success leaves delivery explicitly unconfirmed");
            }
        }catch(Throwable failure){finish=Activity.RESULT_CANCELED;log.append("FAIL ").append(android.util.Log.getStackTraceString(failure));}
        finally{
            try{for(PendingIntent p:callbacks)p.cancel();MessageRepository.IO.submit(()->{}).get(10,java.util.concurrent.TimeUnit.SECONDS);
                if(row!=null)check(context.getContentResolver().delete(row,null,null)==1,"only synthetic provider fixture deleted");
                check(context.getSharedPreferences("sony_sms_status",0).edit().remove(token+".id").remove(token+".sent").remove(token+".delivered").remove(token+".failed").remove(token+".reports").commit(),"synthetic tracking removed");
            }catch(Throwable failure){finish=Activity.RESULT_CANCELED;log.append("FAIL cleanup ").append(failure);}
        }
        result.putInt("checks",checks);result.putString("stream",log.toString());finish(finish,result);
    }
    private static int type(Context c,Uri row){try(Cursor cursor=c.getContentResolver().query(row,new String[]{"type"},null,null,null)){if(cursor==null||!cursor.moveToFirst())throw new AssertionError("Fixture missing");return cursor.getInt(0);}}
    private static void awaitPart(Context c,String token,String expected){long deadline=SystemClock.uptimeMillis()+10000;while(!expected.equals(c.getSharedPreferences("sony_sms_status",0).getString(token+".sent",""))&&SystemClock.uptimeMillis()<deadline)SystemClock.sleep(25);if(!expected.equals(c.getSharedPreferences("sony_sms_status",0).getString(token+".sent","")))throw new AssertionError("Broadcast RESULT_OK not retained: "+c.getSharedPreferences("sony_sms_status",0).getString(token+".sent",""));}
}
