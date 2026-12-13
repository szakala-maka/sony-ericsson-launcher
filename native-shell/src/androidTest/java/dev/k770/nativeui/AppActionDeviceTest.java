package dev.k770.nativeui;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.pm.LauncherApps;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import java.io.File;
import java.io.FileOutputStream;

import static android.view.KeyEvent.*;

/** Isolated emulator only. Launches a single explicitly checked test component. */
public final class AppActionDeviceTest extends Instrumentation {
    private static final String TEST="dev.k770.launcher.test";
    private static final String ID=TEST+"/dev.k770.nativeui.LaunchFixture";

    private static final int UP=KEYCODE_DPAD_UP,DOWN=KEYCODE_DPAD_DOWN,OK=KEYCODE_DPAD_CENTER,
            MORE=KEYCODE_SOFT_RIGHT,BACK=KEYCODE_BACK;
    private volatile NativeLauncherActivity stage;
    @Override public void callActivityOnResume(android.app.Activity activity){
        super.callActivityOnResume(activity);
        if(activity instanceof NativeLauncherActivity)stage=(NativeLauncherActivity)activity;
    }
    private void recreate(){
        NativeLauncherActivity old=stage;
        ui(old::recreate);
        long end=SystemClock.uptimeMillis()+60000;
        while((stage==old||stage.originalView==null)&&SystemClock.uptimeMillis()<end)SystemClock.sleep(80);
        check(stage!=old&&stage.originalView!=null,"recreated launcher");
        waitForIdleSync();
    }
    private final StringBuilder log=new StringBuilder();
    private int checks;

    private void check(boolean value,String what){
        if(!value)throw new AssertionError(what);
        checks++;
    }
    private void ui(Runnable work){
        Throwable[] error={null};
        runOnMainSync(()->{try{work.run();}catch(Throwable e){error[0]=e;}});
        if(error[0]!=null)throw new AssertionError(error[0]);
    }
    private void keys(int... codes){
        for(int code:codes){
            stage.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,code));
            stage.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP,code));
        }
    }
    private void digits(String s){for(int i=0;i<s.length();i++)keys(KEYCODE_0+s.charAt(i)-'0');}
    private String selected(){return stage.apps().get(stage.appSelection()).componentId;}
    private String description(){return stage.originalView.getContentDescription().toString();}
    private void frame(String name){
        File dir=new File(stage.getFilesDir(),"display-checks");
        check(dir.isDirectory()||dir.mkdirs(),"export folder");
        Bitmap b=stage.originalView.copyNativeFrame();
        try(FileOutputStream out=new FileOutputStream(new File(dir,"actions38-"+name+".png"))){
            check(stage.originalView.renderError()==null,"render "+name);
            check(b.compress(Bitmap.CompressFormat.PNG,100,out),"encode "+name);
        }catch(Exception e){throw new AssertionError(e);}
        finally{b.recycle();}
    }
    private void waitWindow(String pkg,String label){
        long until=SystemClock.uptimeMillis()+25000;
        while(SystemClock.uptimeMillis()<until){
            AccessibilityNodeInfo root=getUiAutomation().getRootInActiveWindow();
            if(root!=null&&pkg.contentEquals(root.getPackageName()==null?"":root.getPackageName())
                    &&(!TEST.equals(pkg)||!root.findAccessibilityNodeInfosByText(label).isEmpty()))return;
            SystemClock.sleep(80);
        }
        throw new AssertionError("Foreground did not reach "+pkg);
    }

    private void waitPanel(String expected,String image){
        long end=SystemClock.uptimeMillis()+20000;
        boolean[] ready={false};
        String[] last={""};
        do{
            ui(()->{
                last[0]=description();
                ready[0]=stage.hasWindowFocus()&&stage.activeApp() instanceof AppActionPanel
                        &&last[0].contains(expected);
            });
            if(!ready[0])SystemClock.sleep(80);
        }while(!ready[0]&&SystemClock.uptimeMillis()<end);
        check(ready[0],expected+" / "+last[0]);
        SystemClock.sleep(300);
        ui(()->frame(image));
    }
    private void centre(long duration,boolean cancelled,boolean repeat){
        long t=SystemClock.uptimeMillis()-duration;
        stage.dispatchKeyEvent(new KeyEvent(t,t,KeyEvent.ACTION_DOWN,OK,0));
        if(repeat)stage.dispatchKeyEvent(new KeyEvent(t,t+665,KeyEvent.ACTION_DOWN,OK,2));
        stage.dispatchKeyEvent(new KeyEvent(t,t+duration,KeyEvent.ACTION_UP,OK,0,0,-1,0,
                cancelled?KeyEvent.FLAG_CANCELED:0));
    }
    private void catalog(){
        check(stage.hasWindowFocus()&&stage.activeApp()==null&&stage.options()==null,"drawer");
        check(stage.apps().size()==2&&ID.equals(selected())&&"946642".equals(stage.appFilter()),"same search, same component");
    }
    private void run()throws Exception{
        Context base=getTargetContext();
        check(android.os.Build.HARDWARE.startsWith("ranchu"),"disposable emulator only");
        boolean access=base.getSystemService(LauncherApps.class).hasShortcutHostPermission();
        stage=(NativeLauncherActivity)startActivitySync(new Intent(base,NativeLauncherActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        long end=SystemClock.uptimeMillis()+60000;
        while((stage.originalView==null||!stage.hasWindowFocus())&&SystemClock.uptimeMillis()<end)SystemClock.sleep(80);
        waitWindow(base.getPackageName(),"");
        ui(()->{
            stage.home();stage.openApps();digits("946642");
            catalog();frame("search");
            centre(800,true,false);catalog();
            long t=SystemClock.uptimeMillis();
            stage.dispatchKeyEvent(new KeyEvent(t,t,KeyEvent.ACTION_DOWN,OK,0));
            keys(DOWN);
            stage.dispatchKeyEvent(new KeyEvent(t,t+100,KeyEvent.ACTION_UP,OK,0));
            check(selected().endsWith(".ZinniaAlias")&&stage.activeApp()==null,"chord cancels");
            keys(UP,MORE,DOWN,DOWN,DOWN,DOWN,DOWN,DOWN);
            check(description().equals("App shortcuts"),"More selection");
            frame("more");keys(OK,BACK);catalog();
            centre(730,false,true);
        });
        String first=access?"New note, 1 of 2":"Home app";
        waitPanel(first,access?"list":"home");
        recreate();
        waitPanel(first,"restore");
        ui(()->{keys(BACK);catalog();});
        if(!access){
            log.append("PASS Home explanation, cancellation and recreation without host access\n");
            return;
        }
        ui(()->{keys(DOWN);centre(700,false,false);});
        waitPanel("No shortcuts","alias");
        ui(()->{keys(BACK,UP,MORE,DOWN,DOWN,DOWN,DOWN,DOWN,DOWN,OK);});
        waitPanel(first,"actions");
        ui(()->keys(OK));
        waitPanel("Create a new note","review");
        ui(()->{keys(BACK,DOWN);frame("selected");keys(KEYCODE_SOFT_LEFT);});
        waitPanel("View my notes","notes");
        ui(()->{
            check(ID.equals(selected()),"exact target");
            stage.dispatchKeyEvent(new KeyEvent(1,2,KeyEvent.ACTION_DOWN,OK,1));
            check(stage.activeApp() instanceof AppActionPanel,"repeat ignored");
            keys(OK);
        });
        waitWindow(TEST,"K770 my notes fixture");
        log.append("PASS exact My notes shortcut in foreground\n");
        long t=SystemClock.uptimeMillis();
        check(getUiAutomation().injectInputEvent(new KeyEvent(t,t,KeyEvent.ACTION_DOWN,BACK,0),true),"Back down");
        check(getUiAutomation().injectInputEvent(new KeyEvent(t,SystemClock.uptimeMillis(),KeyEvent.ACTION_UP,BACK,0),true),"Back up");
        waitWindow(base.getPackageName(),"");
        waitForIdleSync();
        ui(()->{catalog();frame("returned");});
        log.append("PASS Back restored the original app search\n");
    }
    @Override public void onCreate(Bundle args){super.onCreate(args);start();}
    @Override public void onStart(){
        Bundle result=new Bundle();int code=0;
        try{run();log.append("PASS ").append(checks).append(" app shortcut checks\n");}
        catch(Throwable e){code=1;log.append("FAIL ").append(android.util.Log.getStackTraceString(e));}
        finally{if(stage!=null)ui(()->stage.finish());}
        result.putString("stream",log.toString());finish(code,result);
    }
}
