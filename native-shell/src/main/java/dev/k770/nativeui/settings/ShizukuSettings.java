package dev.k770.nativeui.settings;

import android.content.ComponentName;
import android.content.Context;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.os.IBinder;
import android.os.Handler;
import android.os.Looper;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import rikka.shizuku.Shizuku;

/** Explicit enrollment, bounded connection attempts and stale-callback protection. */
final class ShizukuSettings {
    static final int REQUEST=7722;
    static final long CONNECT_TIMEOUT_MS=12000;
    interface Driver {
        boolean running(); boolean permitted(); boolean supported();
        void request(); void bind(Shizuku.UserServiceArgs args,ServiceConnection connection);
        void unbind(Shizuku.UserServiceArgs args,ServiceConnection connection);
        default ISettingsService compatibility()throws Exception{return null;}
    }
    private static final Driver SDK=new Driver(){
        public boolean running(){return Shizuku.pingBinder();}
        public boolean permitted(){return Shizuku.checkSelfPermission()==PackageManager.PERMISSION_GRANTED;}
        public boolean supported(){return !Shizuku.isPreV11()&&Shizuku.getVersion()>=12;}
        public void request(){Shizuku.requestPermission(REQUEST);}
        public void bind(Shizuku.UserServiceArgs args,ServiceConnection connection){Shizuku.bindUserService(args,connection);}
        // Removing the process here can kill a replacement Activity's new connection.
        public void unbind(Shizuku.UserServiceArgs args,ServiceConnection connection){Shizuku.unbindUserService(args,connection,false);}
        public ISettingsService compatibility()throws Exception{
            DirectSettingsService direct=new DirectSettingsService();
            try{direct.probe();return direct;}catch(Exception failure){direct.close();throw failure;}
        }
    };
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"sony-shizuku");t.setDaemon(true);return t;});
    private final ExecutorService fallbackWorker=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"sony-shizuku-compat");t.setDaemon(true);return t;});
    private final Runnable changed;
    private final Shizuku.UserServiceArgs args;
    private final Driver driver;
    private final long timeoutMs;
    private volatile ISettingsService service;
    private volatile Attempt attempt;
    private volatile boolean wanted,destroyed,permissionGranted;
    private volatile boolean compatibility;
    private volatile String issue="";
    private final Shizuku.OnBinderReceivedListener received=()->{if(wanted)scheduleConnect();else changed();};
    private final Shizuku.OnBinderDeadListener dead=()->onMain(()->clear("Shizuku stopped. Start it, then select Connect."));
    private final Shizuku.OnRequestPermissionResultListener permission=(request,result)->{
        if(request!=REQUEST||destroyed)return;
        if(result==PackageManager.PERMISSION_GRANTED)scheduleConnect();
        else onMain(()->clear("Permission denied. Enable access in Shizuku before retrying."));
    };
    ShizukuSettings(Context context,Runnable changed){this(context,changed,SDK,CONNECT_TIMEOUT_MS);}
    // Test missing/late callbacks without changing Shizuku or system settings.
    ShizukuSettings(Context context,Runnable changed,Driver driver,long timeoutMs){
        this.changed=changed;this.driver=driver;this.timeoutMs=timeoutMs;
        args=new Shizuku.UserServiceArgs(new ComponentName(context,SettingsUserService.class))
            .daemon(false).processNameSuffix("sony_settings").version(2);
        if(driver==SDK){Shizuku.addBinderReceivedListenerSticky(received);Shizuku.addBinderDeadListener(dead);Shizuku.addRequestPermissionResultListener(permission);}
    }
    private void onMain(Runnable action){if(Looper.myLooper()==Looper.getMainLooper())action.run();else main.post(action);}
    private void changed(){if(!destroyed)main.post(changed);}
    String status(){
        try{
            if(!driver.running()){permissionGranted=false;return "Shizuku is not running. Start the official Shizuku app, then return and select Allow/Connect. Normal Android controls remain available.";}
            if(!driver.supported())return "Shizuku 12 or later is required for the settings user service.";
            permissionGranted=driver.permitted();
            if(!permissionGranted)return "Shizuku is running. Select Allow to request access."+(issue.isEmpty()?"":"\n"+issue);
            if(connected())return compatibility?"Shizuku connected (settings compatibility mode). Stored system settings are available without starting the separate service. Manual clock, radio and APN operations still require service support.":"Shizuku connected. Shell/root permissions depend on Android and the manufacturer.";
            return (attempt!=null?(attempt.testing?"Checking settings compatibility connection...":"Connecting to Shizuku (up to 12 seconds)..."):"Shizuku permission granted. Select Connect.")+(issue.isEmpty()?"":"\n"+issue);
        }catch(RuntimeException failure){return "Shizuku unavailable: "+failure.getMessage();}
    }
    String actionLabel(){return connected()?"Refresh":attempt!=null?"Retry":permissionGranted?"Connect":"Allow";}
    void requestExplicitly(){
        wanted=true;
        onMain(()->{if(destroyed)return;if(attempt!=null&&!connected())clear("");scheduleConnect();});
    }
    private void scheduleConnect(){
        if(destroyed)return;
        try{worker.execute(()->{
            if(destroyed)return;
            try{
                if(!driver.running()){onMain(()->clear("Start Shizuku first."));return;}
                if(!driver.supported()){onMain(()->clear("Update Shizuku to version 12 or later."));return;}
                if(driver.permitted())onMain(this::begin);else driver.request();
            }catch(RuntimeException failure){onMain(()->clear("Shizuku: "+failure.getMessage()));}
        });}catch(RejectedExecutionException ignored){/* Destroyed while scheduling. */}
    }
    private void begin(){
        if(destroyed||connected()||attempt!=null)return;
        service=null;compatibility=false;issue="";Attempt next=new Attempt();attempt=next;
        main.postDelayed(next.timeout,timeoutMs);changed();
        worker.execute(()->{if(destroyed||attempt!=next)return;try{driver.bind(args,next);}catch(RuntimeException failure){onMain(()->{if(attempt==next)tryCompatibility(next,"Service connection failed: "+failure.getMessage());});}});
    }
    private void detach(Attempt old){
        if(old==null)return;main.removeCallbacks(old.timeout);main.removeCallbacks(old.compatTimeout);
        try{worker.execute(()->{try{driver.unbind(args,old);}catch(RuntimeException ignored){}});}catch(RejectedExecutionException ignored){}
    }
    private static void closeDirect(ISettingsService current){if(current instanceof DirectSettingsService)((DirectSettingsService)current).close();}
    private void clear(String message){Attempt old=attempt;attempt=null;closeDirect(service);service=null;compatibility=false;issue=message;detach(old);changed();}
    private void tryCompatibility(Attempt current,String reason){
        if(destroyed||attempt!=current||current.testing)return;
        current.testing=true;main.removeCallbacks(current.timeout);issue=reason;changed();
        main.postDelayed(current.compatTimeout,6500);
        fallbackWorker.execute(()->{
            ISettingsService result=null;String error="";
            try{result=driver.compatibility();if(result==null)error="This connection method is unavailable.";}
            catch(Exception failure){error=failure.getMessage()==null?failure.getClass().getSimpleName():failure.getMessage();}
            final ISettingsService ready=result;final String problem=error;
            main.post(()->{
                if(destroyed||attempt!=current){closeDirect(ready);return;}
                main.removeCallbacks(current.compatTimeout);
                if(ready!=null){service=ready;compatibility=true;issue="";detach(current);changed();}
                else clear(reason+"\nDirect settings connection failed: "+problem.substring(0,Math.min(400,problem.length())));
            });
        });
    }
    private final class Attempt implements ServiceConnection {
        volatile boolean testing;
        final Runnable timeout=()->{if(attempt==this&&!connected())tryCompatibility(this,"Service connection timed out.");};
        final Runnable compatTimeout=()->{if(attempt==this&&!connected())clear("Settings compatibility connection also timed out. Shizuku authorization is granted, but this ROM is not answering the settings request.");};
        @Override public void onServiceConnected(ComponentName name,IBinder binder){onMain(()->{
            if(destroyed||attempt!=this||testing)return;
            if(binder==null||!binder.isBinderAlive()){tryCompatibility(this,"Settings service returned no live connection.");return;}
            try{service=ISettingsService.Stub.asInterface(binder);issue="";main.removeCallbacks(timeout);changed();}
            catch(RuntimeException invalid){tryCompatibility(this,"Settings service returned an invalid connection.");}
        });}
        @Override public void onServiceDisconnected(ComponentName name){onMain(()->{if(attempt==this&&!testing)clear("Settings service disconnected. Select Connect to retry.");});}
        @Override public void onNullBinding(ComponentName name){onMain(()->{if(attempt==this&&!testing)tryCompatibility(this,"Settings service could not start.");});}
        @Override public void onBindingDied(ComponentName name){onServiceDisconnected(name);}
    }
    ISettingsService requireService(){ISettingsService current=service;if(current==null||!current.asBinder().isBinderAlive())throw new IllegalStateException("Connect Shizuku in System access > Shizuku. This Android operation needs privileged access.");return current;}
    boolean connected(){ISettingsService current=service;return current!=null&&current.asBinder().isBinderAlive()&&(!compatibility||driver.running());}
    void destroy(){
        if(destroyed)return;destroyed=true;
        if(driver==SDK){Shizuku.removeBinderReceivedListener(received);Shizuku.removeBinderDeadListener(dead);Shizuku.removeRequestPermissionResultListener(permission);}
        onMain(()->{clear("");worker.shutdown();fallbackWorker.shutdownNow();});
    }
}
