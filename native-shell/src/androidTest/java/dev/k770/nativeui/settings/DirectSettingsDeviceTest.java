package dev.k770.nativeui.settings;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.ServiceConnection;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Binder;
import android.os.Bundle;
import android.os.SystemClock;
import android.provider.Settings;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import rikka.shizuku.Shizuku;
import dev.k770.nativeui.NativeLauncherActivity;

/** Real direct Binder read/write/readback with a disposable brightness value restored in finally. */
public final class DirectSettingsDeviceTest extends Instrumentation {
    private int checks;private final StringBuilder log=new StringBuilder();
    private interface Ready{boolean get()throws Exception;}
    private void check(boolean ok,String message){if(!ok)throw new AssertionError(message);checks++;log.append("PASS ").append(message).append('\n');}
    private void await(String label,Ready ready)throws Exception{long end=SystemClock.uptimeMillis()+16000;while(SystemClock.uptimeMillis()<end){if(ready.get()){check(true,label);return;}SystemClock.sleep(20);}throw new AssertionError(label);}
    @Override public void onCreate(Bundle args){super.onCreate(args);start();}
    @Override public void onStart(){
        boolean success=false,restore=false;int before=-1;ShizukuSettings[] client={null};DirectSettingsService direct=null;Bundle result=new Bundle();NativeLauncherActivity stage=null;
        try{
            // Shizuku delivers the Binder when Android brings the client app foreground.
            stage=(NativeLauncherActivity)startActivitySync(new Intent(getTargetContext(),NativeLauncherActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            CountDownLatch received=new CountDownLatch(1);Shizuku.OnBinderReceivedListener ready=received::countDown;
            Shizuku.addBinderReceivedListenerSticky(ready);
            try{received.await(5,TimeUnit.SECONDS);}finally{Shizuku.removeBinderReceivedListener(ready);}
            check(Shizuku.pingBinder()&&Shizuku.checkSelfPermission()==PackageManager.PERMISSION_GRANTED,"existing running/authorized Shizuku required; no grant requested");
            before=Settings.System.getInt(getTargetContext().getContentResolver(),"screen_brightness");
            check(before>=1&&before<=255,"disposable brightness baseline can be restored through the same validated API");
            direct=new DirectSettingsService();direct.probe();
            check(Integer.toString(before).equals(direct.read("screen_brightness")),"direct Android settings Binder reads the real current value");
            check(!direct.writeSetting("adb_enabled","1").getBoolean("ok"),"unapproved setting is rejected without a Binder write");
            check(!direct.writeSetting("screen_brightness","256").getBoolean("ok"),"out-of-range brightness is rejected");
            check(Settings.System.getInt(getTargetContext().getContentResolver(),"screen_brightness")==before,"rejected writes preserve original brightness");
            check(!direct.setRadio("wifi",false).getBoolean("ok"),"compatibility mode reports radio limitation without changing Wi-Fi");
            check(!direct.setClock(946684800000L).getBoolean("ok"),"compatibility mode reports manual-clock limitation without changing time");
            int temporary=before==255?254:before+1;restore=true;
            Bundle saved=direct.writeSetting("screen_brightness",Integer.toString(temporary));
            check(saved.getBoolean("ok"),"real Shizuku Binder write succeeds without starting a user service or executable");
            check(Integer.toString(temporary).equals(saved.getString("observed")),"direct write includes matching actual readback");
            check(Settings.System.getInt(getTargetContext().getContentResolver(),"screen_brightness")==temporary,"normal Android API independently confirms direct privileged write");
            final AtomicInteger binds=new AtomicInteger(),fallbacks=new AtomicInteger();final AtomicReference<ServiceConnection> stalled=new AtomicReference<>();
            ShizukuSettings.Driver brokenStartup=new ShizukuSettings.Driver(){
                public boolean running(){return Shizuku.pingBinder();}public boolean permitted(){return Shizuku.checkSelfPermission()==PackageManager.PERMISSION_GRANTED;}public boolean supported(){return true;}
                public void request(){throw new AssertionError("Must not request a new permission");}
                public void bind(Shizuku.UserServiceArgs args,ServiceConnection c){stalled.set(c);binds.incrementAndGet();}
                public void unbind(Shizuku.UserServiceArgs args,ServiceConnection c){}
                public ISettingsService compatibility()throws Exception{fallbacks.incrementAndGet();DirectSettingsService service=new DirectSettingsService();service.probe();return service;}
            };
            runOnMainSync(()->{client[0]=new ShizukuSettings(getTargetContext(),()->{},brokenStartup,100);client[0].requestExplicitly();});
            await("stalled separate-service startup recovers through the real direct Binder",client[0]::connected);
            check(binds.get()==1&&fallbacks.get()==1,"failed startup causes one read-only compatibility probe, no repeated service launches");
            check(client[0].status().contains("compatibility mode"),"native status identifies settings-only compatibility mode");
            ISettingsService connected=client[0].requireService();
            runOnMainSync(()->{stalled.get().onServiceConnected(null,new Binder());stalled.get().onServiceDisconnected(null);});
            check(client[0].connected()&&client[0].requireService()==connected,"late service callbacks cannot overwrite or disconnect the compatibility path");
            check(Integer.toString(temporary).equals(((DirectSettingsService)connected).read("screen_brightness")),"recovered connection performs a real settings read");
            success=true;
        }catch(Throwable failure){log.append("FAIL ").append(android.util.Log.getStackTraceString(failure));}
        finally{
            try{
                if(restore&&direct!=null){Bundle restored=direct.writeSetting("screen_brightness",Integer.toString(before));check(restored.getBoolean("ok")&&Settings.System.getInt(getTargetContext().getContentResolver(),"screen_brightness")==before,"original brightness restored and independently verified");}
                if(client[0]!=null)runOnMainSync(client[0]::destroy);if(direct!=null)direct.close();
                final NativeLauncherActivity host=stage;if(host!=null)runOnMainSync(()->{host.home();host.finish();});
            }catch(Throwable failure){success=false;log.append("FAIL cleanup ").append(android.util.Log.getStackTraceString(failure));}
        }
        result.putInt("checks",checks);result.putString("stream",log.toString());finish(success?Activity.RESULT_OK:Activity.RESULT_CANCELED,result);
    }
}
