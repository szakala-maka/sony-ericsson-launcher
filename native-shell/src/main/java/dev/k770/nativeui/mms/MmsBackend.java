package dev.k770.nativeui.mms;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.provider.Telephony;
import android.telephony.*;
import java.io.*;
import java.util.concurrent.*;

/** Public Android telephony transport. Carrier provisioning remains with Android's selected SIM. */
public final class MmsBackend implements MmsOperations.Transport {
    public static final ExecutorService IO=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"sony-mms");t.setDaemon(true);return t;});
    private final Context context;
    public MmsBackend(Context context){this.context=context.getApplicationContext();}
    public static MmsStore store(Context context)throws IOException{return new MmsStore(new File(context.getFilesDir(),"mms-native"));}
    public static boolean enrolled(Context c){return c.getPackageName().equals(Telephony.Sms.getDefaultSmsPackage(c))&&c.checkSelfPermission(Manifest.permission.SEND_SMS)==PackageManager.PERMISSION_GRANTED;}
    private SmsManager manager(MmsMessage m)throws IOException{
        if(!enrolled(context))throw new IOException("Set this launcher as the default SMS app and grant messaging permissions first");
        int subscription=m.subscription;
        // API 26–28 lack the public isValidSubscriptionId helper. A default
        // placeholder also needs resolving before binding a specific SIM.
        if(subscription<0||subscription==Integer.MAX_VALUE)subscription=SubscriptionManager.getDefaultSmsSubscriptionId();
        if(subscription<0||subscription==Integer.MAX_VALUE)throw new IOException("Choose a default SMS SIM in Android settings first");
        return SmsManager.getSmsManagerForSubscriptionId(subscription);
    }
    private PendingIntent callback(MmsMessage m){Intent i=new Intent(context,MmsStatusReceiver.class).setAction("dev.k770.nativeui.MMS_STATUS").setData(Uri.parse("sony-mms://status/"+m.token)).putExtra("id",m.id).putExtra("token",m.token);return PendingIntent.getBroadcast(context,0,i,PendingIntent.FLAG_ONE_SHOT|PendingIntent.FLAG_MUTABLE);}
    @Override public void send(MmsMessage m,byte[] pdu)throws Exception{
        SmsManager sms=manager(m);File file=MmsTransferProvider.file(context,m.token,"request");MmsStore.atomic(file,pdu);Uri uri=MmsTransferProvider.uri(context,m.token,"request");sms.sendMultimediaMessage(context,uri,null,null,callback(m));
    }
    @Override public void download(MmsMessage m,String location)throws Exception{SmsManager sms=manager(m);MmsTransferProvider.file(context,m.token,"response");sms.downloadMultimediaMessage(context,MmsLocation.check(location),MmsTransferProvider.uri(context,m.token,"response"),null,callback(m));}
    /** Called only by the protected WAP receiver. No network operation. */
    public static String receive(Context c,byte[] raw,int subscription)throws IOException{
        if(raw==null||raw.length<1||raw.length>MmsMessage.MAX_BYTES)throw new IOException("WAP payload size refused");
        synchronized(MmsBackendLock.LOCK){MmsStore store=store(c);MmsMessage m=new MmsMessage();m.incoming=true;m.subscription=subscription;m.raw=raw;m.status="Notification payload error";
            try{MmsPdu.Decoded d=MmsPdu.decode(raw);m.sender=d.from;m.subject=d.subject;m.transaction=d.transaction;m.location=d.location;m.declaredSize=d.size;
                if(d.type==MmsPdu.NOTIFICATION){MmsLocation.check(d.location);if(d.size<1||d.size>MmsMessage.MAX_BYTES)throw new IOException("Declared MMS size exceeds 600 KB safety limit");
                    for(MmsMessage old:store.list())if(old.incoming&&old.transaction.equals(d.transaction)&&old.location.equals(d.location))return old.id;
                    m.status="Download available";
                }else if(d.type==MmsPdu.RETRIEVE){MmsPdu.presentation(d,m);m.status="Received";}else m.error="Unexpected incoming MMS message type "+d.type;
            }catch(IOException invalid){m.error=invalid.getMessage();}store.save(m);return m.id;
        }
    }
}
