package dev.k770.nativeui.settings;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Binder;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.KeyEvent;
import dev.k770.nativeui.HeldBackKey;
import dev.k770.nativeui.NativeLauncherActivity;
import dev.k770.nativeui.SonyApp;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import rikka.shizuku.Shizuku;

/** Timer/race/retry regressions with no settings writes, permission or role changes. */
public final class ShellRecoveryDeviceTest extends Instrumentation {
    private int checks;private final StringBuilder log=new StringBuilder();
    private NativeLauncherActivity stage;
    private final List<ShizukuSettings> clients=new ArrayList<>();
    private interface Work{void run()throws Exception;}
    private interface Ready{boolean get()throws Exception;}
    private void check(boolean ok,String label){if(!ok)throw new AssertionError(label);checks++;log.append("PASS ").append(label).append('\n');}
    private void ui(Work work){final Throwable[] error={null};runOnMainSync(()->{try{work.run();}catch(Throwable e){error[0]=e;}});if(error[0]!=null)throw new AssertionError("UI",error[0]);}
    private void await(String label,Ready ready)throws Exception{long end=SystemClock.uptimeMillis()+16000;while(SystemClock.uptimeMillis()<end){final boolean[] ok={false};ui(()->ok[0]=ready.get());if(ok[0]){check(true,label);return;}SystemClock.sleep(20);}throw new AssertionError(label);}
    private static Object field(Object owner,String key)throws Exception{Field f=owner.getClass().getDeclaredField(key);f.setAccessible(true);return f.get(owner);}
    private static void set(Object owner,String key,Object value)throws Exception{Field f=owner.getClass().getDeclaredField(key);f.setAccessible(true);f.set(owner,value);}
    @Override public void onCreate(Bundle args){super.onCreate(args);start();}
    @Override public void onStart(){Bundle result=new Bundle();boolean success=false;try{keys();connections();displayRace();realConnection();success=true;}catch(Throwable failure){log.append("FAIL ").append(android.util.Log.getStackTraceString(failure));}finally{try{ui(()->{for(ShizukuSettings client:clients)client.destroy();if(stage!=null){stage.home();stage.finish();}});}catch(Throwable failure){success=false;log.append("FAIL cleanup ").append(failure);}}result.putInt("checks",checks);result.putString("stream",log.toString());finish(success?Activity.RESULT_OK:Activity.RESULT_CANCELED,result);}
    private void keys()throws Exception{
        int[] counts={0,0};HeldBackKey[] key={null};long[] down={0};
        ui(()->{key[0]=new HeldBackKey(()->counts[0]++,()->counts[1]++);down[0]=SystemClock.uptimeMillis();key[0].dispatch(new KeyEvent(down[0],down[0],0,4,0));key[0].dispatch(new KeyEvent(down[0],down[0]+100,1,4,0));check(counts[0]==1&&counts[1]==0,"short Back invokes RSK once on release");});
        ui(()->{down[0]=SystemClock.uptimeMillis();key[0].dispatch(new KeyEvent(down[0],down[0],0,4,0));});
        SystemClock.sleep(800);
        ui(()->{check(counts[1]==1&&counts[0]==1,"held Back navigates before release without firing RSK");key[0].dispatch(new KeyEvent(down[0],down[0]+900,0,4,2));key[0].dispatch(new KeyEvent(down[0],down[0]+1000,1,4,0));check(counts[1]==1&&counts[0]==1,"held repeats and release never navigate twice");});
        ui(()->{down[0]=SystemClock.uptimeMillis();key[0].dispatch(new KeyEvent(down[0],down[0],0,4,0));key[0].cancel();});SystemClock.sleep(800);
        ui(()->check(counts[0]==1&&counts[1]==1,"focus/pause cancellation suppresses pending navigation"));
        stage=(NativeLauncherActivity)startActivitySync(new Intent(getTargetContext(),NativeLauncherActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        await("native host ready",()->stage.originalView!=null);
        ui(()->{stage.home();Bundle args=new Bundle();args.putString("number","123");stage.openSonyApp("Dial",args);check("phone".equals(stage.activeApp().appId()),"native number editor opened without calling");down[0]=SystemClock.uptimeMillis();stage.dispatchKeyEvent(new KeyEvent(down[0],down[0],0,4,0));stage.dispatchKeyEvent(new KeyEvent(down[0],down[0]+100,1,4,0));check("12".equals(stage.activeApp().save().getBundle("dial").getString("text")),"short Back retains native Clear behavior");down[0]=SystemClock.uptimeMillis();stage.dispatchKeyEvent(new KeyEvent(down[0],down[0],0,4,0));});
        await("holding Back exits the native menu before release",()->stage.activeApp()==null);
        ui(()->{stage.dispatchKeyEvent(new KeyEvent(down[0],SystemClock.uptimeMillis(),1,4,0));check(stage.activeApp()==null,"release after long Back does not reopen a menu");});
    }
    private static final class Fake implements ShizukuSettings.Driver{
        volatile boolean running=true,permitted=true;volatile int binds,requests,unbinds;volatile ServiceConnection connection;
        public boolean running(){return running;}public boolean permitted(){return permitted;}public boolean supported(){return true;}
        public void request(){requests++;}public void bind(Shizuku.UserServiceArgs args,ServiceConnection c){connection=c;binds++;}
        public void unbind(Shizuku.UserServiceArgs args,ServiceConnection c){unbinds++;}
    }
    private ShizukuSettings fake(Fake driver,long timeout){ShizukuSettings client=new ShizukuSettings(getTargetContext(),()->{},driver,timeout);clients.add(client);return client;}
    private static Binder liveBinder(){Binder binder=new Binder();binder.attachInterface(null,"dev.k770.nativeui.settings.ISettingsService");return binder;}
    private void connections()throws Exception{
        Fake driver=new Fake();ShizukuSettings client=fake(driver,350);
        ui(client::requestExplicitly);await("explicit Connect starts service binding",()->driver.binds==1);ServiceConnection old=driver.connection;
        await("missing callback times out with a retryable status",()->client.status().contains("timed out"));
        ui(()->{old.onServiceConnected(null,new Binder());check(!client.connected(),"late callback cannot revive an expired attempt");client.requestExplicitly();});
        await("retry starts a fresh attempt",()->driver.binds==2);ServiceConnection current=driver.connection;
        ui(()->current.onServiceConnected(null,liveBinder()));await("fresh retry connects",client::connected);SystemClock.sleep(450);
        ui(()->{check(client.connected(),"successful connection cancels its timeout");old.onServiceDisconnected(null);check(client.connected(),"stale disconnect cannot tear down the new connection");current.onServiceDisconnected(null);check(!client.connected()&&client.status().contains("disconnected"),"current disconnect resets state and permits retry");client.requestExplicitly();});
        await("disconnected client can reconnect",()->driver.binds==3);
        ui(()->{Method callback=driver.connection.getClass().getDeclaredMethod("onNullBinding",ComponentName.class);callback.setAccessible(true);callback.invoke(driver.connection,new Object[]{null});check(!client.connected()&&client.status().contains("could not start"),"null binding reports a recoverable failure");client.destroy();});
        Fake denied=new Fake();denied.permitted=false;ShizukuSettings permission=fake(denied,350);ui(permission::requestExplicitly);
        await("denied access requests consent without starting service",()->denied.requests==1);check(denied.binds==0,"permission completion never performs a settings write");
    }
    private void displayRace()throws Exception{
        SonySettingsApp[] app={null};Fake driver=new Fake();
        ui(()->{stage.home();stage.openSonyApp("ShellSetup",new Bundle());app[0]=(SonySettingsApp)stage.activeApp();});
        await("native access page loads",()->!(Boolean)field(field(app[0],"page"),"busy"));
        ui(()->{ShizukuSettings original=(ShizukuSettings)field(app[0],"shizuku");Runnable changed=(Runnable)field(original,"changed");original.destroy();ShizukuSettings replacement=new ShizukuSettings(getTargetContext(),changed,driver,1000);clients.add(replacement);set(app[0],"shizuku",replacement);Object page=field(app[0],"page");set(page,"busy",true);changed.run();check((Boolean)field(app[0],"reloadAfterBusy"),"Shizuku state change while page is busy is retained");Method reload=SonySettingsApp.class.getDeclaredMethod("reload");reload.setAccessible(true);reload.invoke(app[0]);});
        await("busy page completes the queued Shizuku refresh",()->!(Boolean)field(field(app[0],"page"),"busy")&&!(Boolean)field(app[0],"reloadAfterBusy"));
    }
    private void realConnection()throws Exception{
        if(!Shizuku.pingBinder()||Shizuku.checkSelfPermission()!=android.content.pm.PackageManager.PERMISSION_GRANTED){log.append("SKIP real Shizuku: existing running server and approval required; neither changed\n");return;}
        ShizukuSettings first=new ShizukuSettings(getTargetContext(),()->{}),second=new ShizukuSettings(getTargetContext(),()->{});clients.add(first);clients.add(second);
        ui(first::requestExplicitly);await("real approved Shizuku binds settings service",first::connected);
        check(first.requireService().asBinder().pingBinder(),"real settings Binder answers without any setting mutation");
        ui(second::requestExplicitly);await("replacement Activity client connects",second::connected);ui(first::destroy);SystemClock.sleep(500);
        ui(()->check(second.connected()&&second.requireService().asBinder().pingBinder(),"old client destruction preserves the replacement service"));
    }
}
