package dev.k770.nativeui;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import dev.k770.nativeui.activity.RecentApps;
import java.io.File;
import java.io.FileOutputStream;

import static android.view.KeyEvent.*;

/** Disposable ranchu only. The only permitted handoff is one press to the test fixture. */
public final class RadioDeviceTest extends Instrumentation {
    private static final String TEST="dev.k770.launcher.test", QUERY="946642";
    private static final ComponentName FIXTURE=new ComponentName(TEST,"dev.k770.nativeui.LaunchFixture");
    private static final String ID=FIXTURE.flattenToString();
    private static final int OK=KEYCODE_DPAD_CENTER, LEFT=KEYCODE_DPAD_LEFT,
            DOWN=KEYCODE_DPAD_DOWN, MORE=KEYCODE_SOFT_RIGHT, BACK=KEYCODE_BACK;
    private volatile NativeLauncherActivity stage;
    private volatile boolean armed,blocked,launched;
    private final StringBuilder log=new StringBuilder();
    private final ActivityMonitor guard=new ActivityMonitor(){
        @Override public ActivityResult onStartActivity(Intent intent){
            if(armed&&!launched&&!blocked&&FIXTURE.equals(intent.getComponent())
                    &&Intent.ACTION_MAIN.equals(intent.getAction())
                    &&intent.hasCategory(Intent.CATEGORY_LAUNCHER)&&intent.getSelector()==null){
                armed=false;
                launched=true;
                return null;
            }
            blocked=true;
            return new ActivityResult(Activity.RESULT_CANCELED,null);
        }
    };

    @Override public void callActivityOnResume(Activity activity){
        super.callActivityOnResume(activity);
        if(activity instanceof NativeLauncherActivity)stage=(NativeLauncherActivity)activity;
    }
    private static void check(boolean value,String what){
        if(!value)throw new AssertionError(what);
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
            check(!blocked,"unexpected activity launch blocked after key "+code);
        }
    }
    private void digits(String text){
        for(int i=0;i<text.length();i++)keys(KEYCODE_0+text.charAt(i)-'0');
    }
    private Bundle state(String expected){
        SonyApp app=stage.activeApp();
        check(app!=null&&"media".equals(app.appId()),"media owner for "+expected);
        Bundle state=app.save();
        check("RADIO".equals(state.getString("page")),"FMRadio active");
        String actual=state.getString("radioPage");
        check(expected.equals(actual),"expected "+expected+", got "+actual);
        return state;
    }
    private void home(String id){
        check(id.equals(state("HOME").getString("radioApp")),"Radio home choice");
    }
    private void frame(String name){
        Bitmap bitmap=stage.originalView.copyNativeFrame();
        try{
            check(stage.originalView.renderError()==null,"render "+name);
            if(name==null)return;
            File dir=new File(stage.getFilesDir(),"display-checks");
            check(dir.isDirectory()||dir.mkdirs(),"export folder");
            try(FileOutputStream out=new FileOutputStream(new File(dir,"radio47-"+name+".png"))){
                check(bitmap.compress(Bitmap.CompressFormat.PNG,100,out),"encode "+name);
            }
        }catch(java.io.IOException e){throw new AssertionError(e);}
        finally{bitmap.recycle();}
    }
    private void accept(String page,String image){
        state(page);
        frame(image);
        keys(OK);
    }
    private void entertainment(){
        NativeNavigation nav=stage.navigation();
        check(stage.activeApp()==null&&nav.screen()==NativeNavigation.Screen.LIST
                &&"Entertainment".equals(nav.currentOwner().id())
                &&"FMRadio".equals(nav.selectedEntry().id()),"Entertainment focused on Radio");
    }
    private void enter(){
        stage.home();
        keys(OK,LEFT,LEFT);
        check("Entertainment".equals(stage.navigation().selectedEntry().id()),"Entertainment icon");
        frame(null);keys(OK);
        NativeNavigation nav=stage.navigation();
        check(nav.screen()==NativeNavigation.Screen.LIST&&"Entertainment".equals(nav.currentOwner().id()),
                "Entertainment list");
        // Named conditional services precede Radio in the Android menu profile.
        for(int i=0;i<nav.entries().size()&&!"FMRadio".equals(nav.selectedEntry().id());i++)keys(DOWN);
        entertainment();
        frame("entertainment");keys(OK);
        state("HOME");
    }
    private void awaitRadio(){
        long end=SystemClock.uptimeMillis()+30000;
        boolean[] ready={false};
        do{
            ui(()->ready[0]=state("HOME").getBoolean("radioReady"));
            if(ready[0])return;
            SystemClock.sleep(80);
        }while(SystemClock.uptimeMillis()<end);
        throw new AssertionError("Radio app catalog did not load");
    }
    private void choose(){
        home("");
        accept("HOME","home");
        state("PICK");
        digits(QUERY);
        // Zinnia Notes is an alias in the same package. Never accept by package or label.
        if(!ID.equals(state("PICK").getString("radioPick")))keys(DOWN);
        Bundle pick=state("PICK");
        check(QUERY.equals(pick.getString("radioQuery"))&&ID.equals(pick.getString("radioPick")),
                "filtered Zinnia K770 component");
        frame("filtered");
        keys(OK,OK);
        check(ID.equals(state("REVIEW").getString("radioPick")),"review requires a visible frame");
        frame("review");
        keys(MORE); // Right soft key is Cancel here.
        Bundle cancelled=state("PICK");
        check("".equals(cancelled.getString("radioApp"))&&ID.equals(cancelled.getString("radioPick")),
                "cancel review keeps focus without saving");
        accept("PICK",null);
        check(ID.equals(state("REVIEW").getString("radioPick")),"review exact component again");
        frame(null);
        keys(OK,OK);
        home(ID);
        check(!launched&&!blocked,"saving and repeated OK must not open the app");
        frame("saved");
        log.append("PASS review and save without launch on repeated OK\n");

        // Lose the chooser during recreation. Only the confirmed component should survive.
        keys(MORE,DOWN);
        accept("MORE",null);
        state("PICK");
        digits(QUERY);
        check(QUERY.equals(state("PICK").getString("radioQuery")),"pending chooser search");
        frame(null);
    }
    private void openFixture(){
        home(ID);
        check("".equals(state("HOME").getString("radioQuery")),"discard pending chooser search");
        frame("restored");
        check(stage.hasWindowFocus()&&!blocked&&!launched,"fresh press on restored home");
        armed=true;
        try{keys(OK);}finally{armed=false;}
        check(launched,"explicit Zinnia K770 launch");
    }
    private void preset(String page,int count){
        Bundle s=state(page);
        check(s.getInt("radioSlot",-1)==0&&s.getInt("radioCount",-1)==count,
                "first slot and preset count "+count+" on "+page);
        if(count==1)check(s.getInt("radioFrequency")==10170,"101.7 MHz on "+page);
    }
    private void gesture(float x0,float y0,float x1,float y1){
        NativeLauncherView view=stage.originalView;
        float scale=Math.min(view.getWidth()/240f,view.getHeight()/320f);
        float left=(view.getWidth()-240*scale)/2,top=(view.getHeight()-320*scale)/2;
        long start=SystemClock.uptimeMillis();
        for(int action:new int[]{MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE, MotionEvent.ACTION_UP}){
            MotionEvent event=MotionEvent.obtain(start,SystemClock.uptimeMillis(),action,
                    left+(action==MotionEvent.ACTION_DOWN?x0:x1)*scale,
                    top+(action==MotionEvent.ACTION_DOWN?y0:y1)*scale,0);
            try{view.onTouchEvent(event);}finally{event.recycle();}
        }
    }

    private void editStation(){
        keys(DOWN);
        accept("CHANNELS",null);
        keys(DOWN);
        accept("CHANNEL",null);
        keys(KEYCODE_DEL,KEYCODE_8);
        accept("FREQ",null);
        keys(KEYCODE_7,KEYCODE_POUND,KEYCODE_POUND,KEYCODE_3);
        String draft=state("NAME").getString("radioName");
        check(draft!=null&&draft.length()==4&&draft.contains("  "),"no newline from double #");
        accept("NAME",null);
        state("REPLACE");
        // Pausing a confirmation must require a fresh review after resume.
        SonyApp radio=stage.activeApp();
        radio.pause();
        Bundle saved=radio.save();
        radio.restore(saved);
        radio.resume();
        Bundle resumed=state("NAME");
        check(draft.equals(resumed.getString("radioName"))&&"1018".equals(resumed.getString("radioDigits")),
                "station edit restored");
        accept("NAME","edit");
        frame("replace");
        gesture(33,168,34,168);
        state("REPLACE");
        keys(OK);
        check(state("CHANNELS").getInt("radioFrequency")==10180,"edited frequency");
        keys(DOWN);
        accept("CHANNELS",null);
        digits("1018");
        accept("FREQ",null);
        check(state("NOTICE").getInt("radioCount")==1,"duplicate blocked");
        frame("duplicate");
        keys(BACK,BACK,KEYCODE_DPAD_UP);
        accept("CHANNELS",null);
        keys(DOWN,DOWN);
        accept("CHANNEL",null);
        frame(null);gesture(31,302,31,302);
        preset("CHANNELS",0);
        keys(BACK);
        log.append("PASS station edit, draft restore, duplicate refusal and intentional softkey tap\n");
    }
    private void channels(){
        home(ID);
        frame("returned");
        keys(DOWN);
        preset("CHANNELS",0);
        accept("CHANNELS","channels");
        state("FREQ");
        digits("1017");
        accept("FREQ","frequency");
        accept("NAME","name");
        preset("CHANNELS",1);
        accept("CHANNELS","preset");
        accept("CHANNEL","actions");
        home(ID);
        preset("HOME",1);
        frame("selected");
        keys(DOWN);
        accept("CHANNELS",null);
        keys(DOWN,DOWN);
        accept("CHANNEL",null);
        state("DELETE");
        frame("delete");
        gesture(10,300,95,300);
        gesture(20,120,23,200);
        gesture(40,190,40,300);
        preset("DELETE",1);
        keys(BACK);
        preset("CHANNELS",1);
        accept("CHANNELS",null);
        keys(DOWN,DOWN);
        accept("CHANNEL",null);
        keys(BACK,BACK);
        editStation();
        state("HOME");
        log.append("PASS blank-name 101.7 MHz preset saved, selected and deleted after replacement\n");
    }
    private void removeChoice(){
        keys(MORE,DOWN,DOWN);
        accept("MORE","more");
        state("CLEAR");
        frame("clear");
        keys(BACK);
        home(ID);
        keys(MORE,DOWN,DOWN);
        accept("MORE",null);
        accept("CLEAR",null);
        home("");
        frame("removed");
        keys(BACK);
        entertainment();
        log.append("PASS cancel removal, clear choice and return to Entertainment\n");
    }
    private void waitWindow(String pkg){
        long end=SystemClock.uptimeMillis()+25000;
        while(SystemClock.uptimeMillis()<end){
            AccessibilityNodeInfo root=getUiAutomation().getRootInActiveWindow();
            if(root!=null&&pkg.equals(String.valueOf(root.getPackageName()))
                    &&(!TEST.equals(pkg)||!root.findAccessibilityNodeInfosByText("K770 app launch fixture").isEmpty()))return;
            SystemClock.sleep(80);
        }
        throw new AssertionError("Foreground did not reach "+pkg);
    }
    private void awaitLauncher(NativeLauncherActivity old){
        long end=SystemClock.uptimeMillis()+60000;
        boolean[] ready={false};
        do{
            ui(()->ready[0]=stage!=old&&stage.originalView!=null&&stage.hasWindowFocus());
            if(ready[0])break;
            SystemClock.sleep(80);
        }while(SystemClock.uptimeMillis()<end);
        check(ready[0],"focused launcher with original resources");
        waitWindow(getTargetContext().getPackageName());
        waitForIdleSync();
    }
    private void exercise(){
        awaitLauncher(null);
        ui(this::enter);
        awaitRadio();
        ui(this::choose);
        NativeLauncherActivity old=stage;
        ui(old::recreate);
        awaitLauncher(old);
        awaitRadio();
        ui(this::openFixture);
        waitWindow(TEST);
        long down=SystemClock.uptimeMillis();
        check(getUiAutomation().injectInputEvent(new KeyEvent(down,down,KeyEvent.ACTION_DOWN,BACK,0),true),"Back down");
        check(getUiAutomation().injectInputEvent(new KeyEvent(down,SystemClock.uptimeMillis(),KeyEvent.ACTION_UP,BACK,0),true),"Back up");
        awaitLauncher(null);
        awaitRadio();
        ui(()->home(ID));
        log.append("PASS chooser discarded on recreation, explicit fixture foreground and Back to Radio\n");
        ui(this::channels);
        // editStation resumes Radio. Its catalog refresh posts back to the main thread.
        awaitRadio();
        ui(()->home(ID));
        ui(this::removeChoice);
    }
    private void run(){
        check(Build.VERSION.SDK_INT>=26&&Build.HARDWARE.startsWith("ranchu"),"disposable ranchu AVD required");
        Context base=getTargetContext();
        SharedPreferences radio=base.getSharedPreferences("sony-radio-v1",0);
        check(radio.getAll().isEmpty(),"requires empty radio preferences");
        SharedPreferences activity=base.getSharedPreferences("sony-activity-v1",0);
        String recent="recent-enabled";
        boolean had=activity.contains(recent),enabled=activity.getBoolean(recent,false);
        try{
            check(activity.edit().putBoolean(recent,false).commit(),"disable recent apps");
            ui(RecentApps::clear);
            stage=(NativeLauncherActivity)startActivitySync(new Intent(base,NativeLauncherActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            addMonitor(guard);
            exercise();
        }finally{
            try{
                ui(()->{RecentApps.clear();if(stage!=null){stage.home();stage.finish();}});
                waitForIdleSync();
            }finally{
                removeMonitor(guard);
                boolean cleared=radio.edit().clear().commit();
                SharedPreferences.Editor restore=activity.edit();
                if(had)restore.putBoolean(recent,enabled);else restore.remove(recent);
                check(restore.commit()&&cleared,"restore recent apps and radio preferences");
            }
        }
        check(!blocked&&launched,"only one approved launch");
    }
    @Override public void onCreate(Bundle args){super.onCreate(args);start();}
    @Override public void onStart(){
        Bundle result=new Bundle();int code=0;
        try{run();log.append("PASS FMRadio physical key flow\n");}
        catch(Throwable e){code=1;log.append("FAIL ").append(android.util.Log.getStackTraceString(e));}
        result.putString("stream",log.toString());finish(code,result);
    }
}
