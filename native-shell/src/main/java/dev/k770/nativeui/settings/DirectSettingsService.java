package dev.k770.nativeui.settings;

import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Parcel;
import android.os.ParcelFileDescriptor;
import android.os.ResultReceiver;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Future;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import rikka.shizuku.ShizukuBinderWrapper;
import rikka.shizuku.SystemServiceHelper;

/** Compatibility path: fixed settings operations via Shizuku Binder, no process/ADB startup. */
final class DirectSettingsService extends ISettingsService.Stub implements AutoCloseable {
    private static final int SHELL_COMMAND_TRANSACTION=0x5f434d44;
    private static final ThreadPoolExecutor CALLS=new ThreadPoolExecutor(0,2,20,TimeUnit.SECONDS,
        new SynchronousQueue<Runnable>(),r->{Thread t=new Thread(r,"sony-settings-binder");t.setDaemon(true);return t;});
    private final IBinder binder;
    private volatile boolean closed;
    DirectSettingsService(){
        IBinder original=SystemServiceHelper.getSystemService("settings");
        if(original==null)throw new IllegalStateException("Android settings service is unavailable on this ROM.");
        binder=new ShizukuBinderWrapper(original);
    }
    // Same validation applies to direct Binder and separate-service settings writes.
    String read(String name)throws Exception{return execute("--user","current","get",SettingsPolicy.namespace(name),name);}
    void probe()throws Exception{
        String value=read("screen_brightness");
        if(!value.matches("[0-9]{1,5}"))throw new IOException("Settings service did not return a readable brightness value.");
    }
    private String execute(String...args)throws Exception{
        if(closed)throw new IllegalStateException("Compatibility connection is closed.");
        Call call=new Call(binder,args);Future<String> future;
        try{future=CALLS.submit(call::run);}catch(java.util.concurrent.RejectedExecutionException busy){throw new IOException("Android settings service has not answered earlier requests. Retry after restarting Shizuku.");}
        try{return future.get(5,TimeUnit.SECONDS);}
        catch(java.util.concurrent.TimeoutException timeout){future.cancel(true);throw new IOException("Android settings service timed out. Check the current value before retrying a change.");}
        catch(java.util.concurrent.ExecutionException failure){Throwable cause=failure.getCause();if(cause instanceof Exception)throw (Exception)cause;throw new IOException("Android settings service failed.",cause);}
        finally{call.close();}
    }
    private static final class Call implements AutoCloseable{
        final IBinder binder;final String[] args;final ByteArrayOutputStream output=new ByteArrayOutputStream();
        final AtomicBoolean overflow=new AtomicBoolean();final CountDownLatch result=new CountDownLatch(1);
        volatile int code=Integer.MIN_VALUE;volatile boolean cancelled;ParcelFileDescriptor input,read,write;
        Call(IBinder binder,String[] args){this.binder=binder;this.args=args;}
        String run()throws Exception{
            try{
                synchronized(this){
                    if(cancelled)throw new IOException("Settings request cancelled.");
                    input=ParcelFileDescriptor.open(new File("/dev/null"),ParcelFileDescriptor.MODE_READ_ONLY);
                    ParcelFileDescriptor[] pipe=ParcelFileDescriptor.createPipe();read=pipe[0];write=pipe[1];
                }
                final ParcelFileDescriptor readEnd=read;
                Thread drain=new Thread(()->{
                    try(InputStream stream=new ParcelFileDescriptor.AutoCloseInputStream(readEnd)){
                        byte[] bytes=new byte[512];int n;
                        while((n=stream.read(bytes))!=-1)synchronized(output){int remaining=8192-output.size();if(remaining>0)output.write(bytes,0,Math.min(n,remaining));if(n>remaining)overflow.set(true);}
                    }catch(IOException ignored){/* Result/timeout below determines success. */}
                },"sony-settings-binder-output");drain.setDaemon(true);drain.start();
                ResultReceiver receiver=new ResultReceiver((Handler)null){@Override protected void onReceiveResult(int value,Bundle data){code=value;result.countDown();}};
                Parcel data=Parcel.obtain(),reply=Parcel.obtain();
                try{
                    synchronized(this){if(cancelled)throw new IOException("Settings request cancelled.");
                        data.writeFileDescriptor(input.getFileDescriptor());data.writeFileDescriptor(write.getFileDescriptor());data.writeFileDescriptor(write.getFileDescriptor());}
                    data.writeStringArray(args);data.writeStrongBinder(null);receiver.writeToParcel(data,0);
                    if(!binder.transact(SHELL_COMMAND_TRANSACTION,data,reply,0))throw new IOException("This ROM does not support direct settings commands.");
                    reply.readException();
                }finally{data.recycle();reply.recycle();synchronized(this){if(write!=null){write.close();write=null;}}}
                if(!result.await(1,TimeUnit.SECONDS))throw new IOException("Settings service returned no result code.");
                drain.join(500);if(drain.isAlive())throw new IOException("Settings response did not close.");
                if(overflow.get())throw new IOException("Settings response exceeds the safe limit.");
                String text;synchronized(output){text=new String(output.toByteArray(),"UTF-8").trim();}
                if(code!=0||text.contains("SecurityException")||text.contains("Permission denial")||text.contains("Unknown command")||text.contains("Error while"))
                    throw new IOException(text.isEmpty()?"Settings operation was rejected ("+code+").":text);
                return text;
            }finally{close();}
        }
        @Override public synchronized void close(){cancelled=true;for(ParcelFileDescriptor fd:new ParcelFileDescriptor[]{input,write,read})if(fd!=null)try{fd.close();}catch(IOException ignored){}input=write=read=null;}
    }
    private static Bundle error(Exception error){Bundle result=new Bundle();result.putBoolean("ok",false);result.putString("error",error.getMessage()==null?error.getClass().getSimpleName():error.getMessage());return result;}
    private static Bundle unsupported(){return error(new IllegalStateException("This operation needs the separate settings service, which this ROM did not start. Compatibility mode supports stored system settings only."));}
    @Override public Bundle readValues(){Bundle result=new Bundle();for(String key:SettingsPolicy.KEYS)try{result.putString(key,read(key));}catch(Exception failure){result.putString(key,"Unavailable");}return result;}
    @Override public Bundle writeSetting(String name,String value){
        try{String ns=SettingsPolicy.namespace(name),checked=Integer.toString(SettingsPolicy.value(name,value));
            execute("--user","current","put",ns,name,checked);String observed=read(name);
            if(!checked.equals(observed))throw new IOException("Android did not retain the requested value (read back "+observed+").");
            Bundle result=new Bundle();result.putBoolean("ok",true);result.putString("observed",observed);return result;
        }catch(Exception failure){return error(failure);}
    }
    @Override public Bundle setRadio(String radio,boolean enabled){SettingsPolicy.radio(radio);return unsupported();}
    @Override public Bundle setClock(long value){SettingsPolicy.clock(value);return unsupported();}
    @Override public Bundle setTimeZone(String zone){SettingsPolicy.zone(zone);return unsupported();}
    @Override public Bundle apnCount(){return unsupported();}
    @Override public void destroy(){close();}
    @Override public void close(){closed=true;}
}
