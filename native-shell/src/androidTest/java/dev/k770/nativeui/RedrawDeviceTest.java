package dev.k770.nativeui;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewTreeObserver;
import dev.k770.nativeui.NativeNavigation.Screen;
import java.lang.reflect.Field;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

/** Passive draw observations on a disposable factory AVD. Keep the launcher clock and motion live. */
public final class RedrawDeviceTest extends Instrumentation {
    private static final long SETTLE_MS=1500, SAMPLE_MS=5000;
    private final StringBuilder report=new StringBuilder();
    private NativeLauncherActivity stage;
    private View decor;
    private volatile boolean outgoing;
    private final ActivityMonitor blocker=new ActivityMonitor(){
        @Override public ActivityResult onStartActivity(Intent intent){
            outgoing=true;
            return new ActivityResult(Activity.RESULT_CANCELED,null);
        }
    };

    private static long now(){return SystemClock.elapsedRealtime();}
    private static void require(boolean value,String what){
        if(!value)throw new AssertionError(what);
    }
    private void ui(Runnable action)throws Exception{
        FutureTask<Void> task=new FutureTask<>(action,null);
        runOnMainSync(task);task.get();
    }

    // Only the main thread arms a draw or opens/closes a sample. The listener never invalidates.
    private static final class Frame {
        final CountDownLatch done=new CountDownLatch(1);
        long start,draw,after;
        void complete(){after=now();done.countDown();}
    }
    private static final class Sample {
        long start,first,last,min=Long.MAX_VALUE,max;
        int draws;
        void record(long time){
            if(draws++==0)first=time;
            else{
                min=Math.min(min,time-last);
                max=Math.max(max,time-last);
            }
            last=time;
        }
    }
    private final Frame initial=new Frame();
    private Frame pending=initial;
    private Sample sample;
    private final ViewTreeObserver.OnDrawListener listener=()->{
        if(stage.originalView==null)return;
        long time=now();
        if(sample!=null)sample.record(time);
        if(pending!=null){
            Frame frame=pending;
            pending=null;
            frame.draw=time;
            // OnDrawListener runs before the view draws. Check renderError after traversal.
            decor.post(frame::complete);
        }
    };
    @Override public void callActivityOnCreate(Activity activity,Bundle state){
        super.callActivityOnCreate(activity,state);
        if(activity instanceof NativeLauncherActivity){
            stage=(NativeLauncherActivity)activity;
            decor=stage.getWindow().getDecorView();
            decor.getViewTreeObserver().addOnDrawListener(listener);
        }
    }

    private static Object field(Object owner,String name){
        try{
            Field f=owner.getClass().getDeclaredField(name);
            f.setAccessible(true);return f.get(owner);
        }catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
    private void checkScreen(Screen screen){
        require(!outgoing,"unexpected activity launch blocked");
        require(stage.eventsAllowed()&&stage.hasWindowFocus()&&stage.originalView.isShown(),
                "launcher must be visible, focused and unlocked");
        require(stage.originalView.renderError()==null,"launcher render failed");
        require(stage.originalView.artwork.skin()==null,"factory appearance required");
        require(stage.options()==null&&stage.helpText().isEmpty()&&stage.number().isEmpty()
                &&!stage.activityMenu().visible()&&!stage.keySetup.visible()&&!stage.standbyDial.visible(),
                "unexpected launcher overlay");
        require(stage.navigation().screen()==screen,"expected "+screen);
        if(screen==Screen.HOME)
            require(!Boolean.TRUE.equals(field(stage.idle(),"overlayVisible")),"unexpected idle overlay");
        if(screen==Screen.LIST)
            require("Entertainment".equals(stage.navigation().currentOwner().id()),"original Entertainment list");
    }
    private void launcher(Screen screen){
        checkScreen(screen);
        require(stage.activeApp()==null,"unexpected active module");
    }
    private void trackId(){
        checkScreen(Screen.HOME);
        require(stage.activeApp()!=null&&"media".equals(stage.activeApp().appId()),"media module");
        require("TRACK_ID".equals(stage.activeApp().save().getString("page")),"TrackID route");
        // As in TrackIdDeviceTest, inspect the passive panel without pressing Start.
        Object panel=field(stage.activeApp(),"trackId");
        require("HOME".equals(String.valueOf(field(panel,"page")))&&Boolean.TRUE.equals(field(panel,"presented")),
                "TrackID HOME must have drawn");
    }

    private void transition(String name,Runnable action,Runnable expected)throws Exception{
        Frame frame=new Frame();
        ui(()->{
            pending=frame;
            frame.start=now();
            action.run();
        });
        require(frame.done.await(40,TimeUnit.SECONDS),name+" draw timeout");
        ui(expected);
        report.append("RESPONSE ").append(name).append(" toDrawMs=").append(frame.draw-frame.start)
                .append(" afterDrawMs=").append(frame.after-frame.start).append('\n');
    }
    private void key(String name,int code,Screen from,Screen to,int index)throws Exception{
        transition(name,()->{
            launcher(from);
            // Centre can only open the desktop or this verified inline submenu.
            if(code==KeyEvent.KEYCODE_DPAD_CENTER&&from!=Screen.HOME)
                require(from==Screen.MAIN&&"Entertainment".equals(stage.navigation().selectedEntry().id())
                        &&stage.navigation().availableMenus().size()==1,"unsafe Centre target");
            require(stage.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,code)),name+" down");
            require(stage.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP,code)),name+" up");
            require(stage.navigation().screen()==to,name+" synchronous navigation");
            if(index>=0)require(stage.navigation().selectedIndex()==index,name+" synchronous focus");
        },()->{
            launcher(to);
            if(index>=0)require(stage.navigation().selectedIndex()==index,name+" drawn focus");
        });
    }
    private void measure(String name,Runnable expected)throws Exception{
        // Exclude entry transitions, but keep recurring focus pulses in the desktop sample.
        SystemClock.sleep(SETTLE_MS);
        Sample window=new Sample();
        ui(()->{
            expected.run();
            window.start=now();sample=window;
        });
        SystemClock.sleep(SAMPLE_MS);
        ui(()->{
            sample=null;
            long duration=now()-window.start;
            expected.run();
            report.append(String.format(Locale.ROOT,"REDRAW %s durationMs=%d draws=%d drawsPerSec=%.2f",
                    name,duration,window.draws,1000.0*window.draws/duration));
            if(window.draws>1)report.append(String.format(Locale.ROOT," gapMsMin=%d gapMsMean=%.1f gapMsMax=%d",
                    window.min,(double)(window.last-window.first)/(window.draws-1),window.max));
            report.append('\n');
        });
    }
    private void run()throws Exception{
        require(Build.HARDWARE.startsWith("ranchu"),"disposable AVD only");
        startActivitySync(new Intent(getTargetContext(),NativeLauncherActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));
        addMonitor(blocker);
        try{
            require(initial.done.await(90,TimeUnit.SECONDS),"Sony first draw timeout");
            measure("standby",()->launcher(Screen.HOME));
            key("centre",KeyEvent.KEYCODE_DPAD_CENTER,Screen.HOME,Screen.MAIN,4);
            measure("main",()->launcher(Screen.MAIN));
            key("left",KeyEvent.KEYCODE_DPAD_LEFT,Screen.MAIN,Screen.MAIN,3);
            key("leftAgain",KeyEvent.KEYCODE_DPAD_LEFT,Screen.MAIN,Screen.MAIN,2);
            key("openList",KeyEvent.KEYCODE_DPAD_CENTER,Screen.MAIN,Screen.LIST,0);
            measure("list",()->launcher(Screen.LIST));
            key("back",KeyEvent.KEYCODE_BACK,Screen.LIST,Screen.MAIN,2);
            key("backHome",KeyEvent.KEYCODE_BACK,Screen.MAIN,Screen.HOME,-1);
            transition("openTrackId",()->{
                stage.home();
                stage.openSonyApp("MusicRecognition",null);
            },this::trackId);
            measure("trackIdHome",this::trackId);
        }finally{
            try{
                if(stage!=null)ui(()->{
                    ViewTreeObserver tree=decor.getViewTreeObserver();
                    if(tree.isAlive())tree.removeOnDrawListener(listener);
                    stage.finish();
                });
            }finally{removeMonitor(blocker);}
        }
        require(!outgoing,"unexpected activity launch blocked");
    }
    @Override public void onCreate(Bundle args){start();}
    @Override public void onStart(){
        Bundle result=new Bundle();int code=0;
        try{run();report.append("PASS live redraw checks\n");}
        catch(Throwable failure){code=1;report.append("FAIL ").append(android.util.Log.getStackTraceString(failure));}
        result.putString("stream",report.toString());
        finish(code,result);
    }
}
