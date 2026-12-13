package dev.k770.nativeui;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.View;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

/** Cold-process measurement on the launcher fixture. Times are observations, never assertions. */
public final class StartupDeviceTest extends Instrumentation {
    private final CountDownLatch first=new CountDownLatch(1),menu=new CountDownLatch(1);
    private volatile long request,creation,window,attached,frame,key,menuFrame;
    private volatile boolean sampling;
    private boolean early,profile,queued;
    private final Map<String,Integer> samples=new LinkedHashMap<>();
    private NativeLauncherActivity stage;
    private static long now(){return SystemClock.elapsedRealtime();}
    private static void require(boolean value,String what){
        if(!value)throw new AssertionError(what);
    }
    private void ui(Runnable action)throws Exception{
        FutureTask<Void> task=new FutureTask<>(action,null);
        runOnMainSync(task);task.get();
    }
    private void press(NativeLauncherActivity host,int code){
        host.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,code));
        host.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP,code));
    }
    @Override public void callActivityOnCreate(Activity activity,Bundle state){
        creation=now();
        super.callActivityOnCreate(activity,state);
        if(!(activity instanceof NativeLauncherActivity))return;
        NativeLauncherActivity host=(NativeLauncherActivity)activity;
        View decor=host.getWindow().getDecorView();
        decor.getViewTreeObserver().addOnDrawListener(()->{
            if(window==0)window=now();
            if(host.originalView==null)return;
            if(attached==0){
                attached=now();
                decor.post(()->{frame=now();first.countDown();});
            }
            if(key!=0&&host.navigation().screen()==NativeNavigation.Screen.MAIN&&menuFrame==0){
                decor.post(()->{menuFrame=now();menu.countDown();});
            }
        });
        if(early){
            queued=host.originalView==null;
            key=now();press(host,KeyEvent.KEYCODE_DPAD_CENTER);
        }
    }
    // Diagnostic runs only. Never sample during the timed comparison runs.
    private void sample(){
        while(sampling){
            for(StackTraceElement[] frames:Thread.getAllStackTraces().values()){
                for(StackTraceElement frame:frames){
                    String name=frame.getClassName();
                    if(name.startsWith("dev.k770.nativeui.")&&!name.contains("StartupDeviceTest")){
                        String site=name.substring(18)+"."+frame.getMethodName()+":"+frame.getLineNumber();
                        samples.put(site,samples.getOrDefault(site,0)+1);break;
                    }
                }
            }
            SystemClock.sleep(175);
        }
    }
    private String run()throws Exception{
        require(Build.HARDWARE.startsWith("ranchu"),"disposable AVD only");
        Thread sampler=new Thread(this::sample,"Startup observer");
        if(profile){sampling=true;sampler.start();}
        try{
            request=now();
            stage=(NativeLauncherActivity)startActivitySync(new Intent(getTargetContext(),NativeLauncherActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));
            require(first.await(90,TimeUnit.SECONDS),"Sony first draw timeout");
            ui(()->{
                require(stage.originalView.renderError()==null,"first draw");
                require(stage.nativeApplications().size()>=34,"registered launcher modules");
                require(stage.activeApp()==null,"requires default standby");
                if(!early){
                    require(stage.navigation().screen()==NativeNavigation.Screen.HOME,"standby");
                    key=now();press(stage,KeyEvent.KEYCODE_DPAD_CENTER);
                }
            });
            require(menu.await(40,TimeUnit.SECONDS),"D-pad centre menu draw timeout");
            ui(()->{
                require(stage.navigation().screen()==NativeNavigation.Screen.MAIN,"first Centre opens main menu");
                require(stage.originalView.renderError()==null,"menu draw");
                int selected=stage.navigation().selectedIndex();
                press(stage,KeyEvent.KEYCODE_DPAD_RIGHT);
                require(stage.navigation().selectedIndex()!=selected,"Right moves selection");
                press(stage,KeyEvent.KEYCODE_BACK);
                require(stage.navigation().screen()==NativeNavigation.Screen.HOME,"Back to standby");
            });
            if(early)require(queued,"Centre did not precede resource load");
        }finally{
            sampling=false;
            if(stage!=null)ui(()->stage.finish());
            if(profile)sampler.join(3000);
        }
        String report="STARTUP requestToCreate="+(creation-request)+" window="+(window-creation)
                +" sonyDraw="+(attached-creation)+" sonyFrame="+(frame-creation)
                +" centreToMenu="+(menuFrame-key)+" menuFrame="+(menuFrame-creation)
                +" early="+early+" sampled="+profile+"\n";
        if(profile)report+="SAMPLES "+samples+"\n";
        return report+"PASS cold startup checks\n";
    }
    @Override public void onCreate(Bundle args){
        early="yes".equals(args.getString("early"));profile="yes".equals(args.getString("profile"));
        start();
    }
    @Override public void onStart(){
        Bundle result=new Bundle();int code=0;
        try{result.putString("stream",run());}
        catch(Throwable failure){code=1;result.putString("stream","FAIL "+android.util.Log.getStackTraceString(failure));}
        finish(code,result);
    }
}
