package dev.k770.nativeui.mms;

import android.app.Activity;
import android.content.*;
import android.telephony.SmsManager;
import java.io.*;

/** Explicit, non-exported, one-shot callback. Consumes only a matching durable pending token. */
public final class MmsStatusReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context,Intent intent){
        if(intent==null||!"dev.k770.nativeui.MMS_STATUS".equals(intent.getAction()))return;
        String id=intent.getStringExtra("id"),token=intent.getStringExtra("token");if(!MmsMessage.validId(id)||!MmsMessage.validId(token)||intent.getData()==null||!intent.getData().toString().equals("sony-mms://status/"+token))return;
        int result=getResultCode();byte[] confirmation=intent.getByteArrayExtra(SmsManager.EXTRA_MMS_DATA);if(confirmation!=null&&confirmation.length>MmsMessage.MAX_BYTES)confirmation=null;final byte[] confirm=confirmation;PendingResult pending=goAsync();Context c=context.getApplicationContext();
        MmsBackend.IO.execute(()->{try{MmsStore store=MmsBackend.store(c);MmsMessage m=store.load(id);if(!m.pending||!token.equals(m.token))return;byte[] payload=confirm==null?new byte[0]:confirm;
            boolean success=result==Activity.RESULT_OK;
            if(m.incoming&&success){long until=android.os.SystemClock.elapsedRealtime()+3000;while(!MmsTransferProvider.file(c,token,"ready").exists()&&!MmsTransferProvider.file(c,token,"error").exists()&&android.os.SystemClock.elapsedRealtime()<until){try{Thread.sleep(20);}catch(InterruptedException stopped){Thread.currentThread().interrupt();break;}}
                if(!MmsTransferProvider.file(c,token,"ready").exists())success=false;else try(InputStream in=new FileInputStream(MmsTransferProvider.file(c,token,"response"))){payload=MmsStore.bounded(in,MmsMessage.MAX_BYTES);}}
            if(new MmsOperations(store,new MmsBackend(c)).complete(id,token,success,payload,result)
                    &&m.incoming&&success)MmsPolicy.remember(MmsPolicy.prefs(c),store.load(id));
        }catch(IOException|RuntimeException failed){/* Durable pending state remains unknown, never retried. */}finally{try{MmsTransferProvider.revoke(c,token);}finally{pending.finish();}}});
    }
}
