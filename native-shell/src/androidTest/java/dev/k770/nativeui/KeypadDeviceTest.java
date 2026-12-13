package dev.k770.nativeui;

import android.app.Instrumentation;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.KeyEvent;
import dev.k770.nativeui.keypad.HardwareKeys;
import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import java.util.Map;
import static android.view.KeyEvent.*;

/** Isolated emulator only. Inject events into this Activity, never into Android or Telecom. */
public final class KeypadDeviceTest extends Instrumentation {
    private static final int UP=KEYCODE_DPAD_UP,DOWN=KEYCODE_DPAD_DOWN,OK=KEYCODE_DPAD_CENTER,
            YES=KEYCODE_F1,NO=KEYCODE_F2,BACK=KEYCODE_BACK,SPARE=KEYCODE_F6;
    private NativeLauncherActivity stage;
    private SharedPreferences prefs;
    private int checks;
    private final StringBuilder log=new StringBuilder();

    private void check(boolean value,String what){
        if(!value)throw new AssertionError(what);
        checks++;
    }
    private void ui(Runnable work){
        Throwable[] error={null};
        runOnMainSync(()->{try{work.run();}catch(Throwable e){error[0]=e;}});
        if(error[0]!=null)throw new AssertionError(error[0]);
    }
    private KeyEvent event(int code,int scan,int action,int repeat,int delay,int flags){
        long now=SystemClock.uptimeMillis();
        return new KeyEvent(now-delay,now,action,code,repeat,0,-1,scan,flags,
                android.view.InputDevice.SOURCE_KEYBOARD);
    }
    private void tap(int code,int scan,int duration,int flags){
        KeyEvent up=event(code,scan,ACTION_UP,0,duration,flags);
        stage.dispatchKeyEvent(new KeyEvent(up.getDownTime(),up.getDownTime(),ACTION_DOWN,code,
                0,0,-1,scan,0,up.getSource()));
        stage.dispatchKeyEvent(up);
    }
    private void keys(int...codes){for(int code:codes)tap(code,0,50,0);}
    private int mapped(int code,int scan){
        return HardwareKeys.normalize(prefs,event(code,scan,ACTION_DOWN,0,0,0)).getKeyCode();
    }
    private void bind(int target,int source){
        check(HardwareKeys.assign(prefs,target,event(source,0,ACTION_DOWN,0,0,0)),"bind "+source);
        check(mapped(source,0)==target,"mapped "+target);
    }
    private void frame(String name){
        File dir=new File(stage.getFilesDir(),"display-checks");
        check(dir.isDirectory()||dir.mkdirs(),"export folder");
        Bitmap b=stage.originalView.copyNativeFrame();
        try(FileOutputStream out=new FileOutputStream(new File(dir,"keys29-"+name+".png"))){
            check(stage.originalView.renderError()==null,name+" "+stage.originalView.renderError());
            check(b.compress(Bitmap.CompressFormat.PNG,100,out),"encode "+name);
        }catch(Exception e){throw new AssertionError(e);}
        finally{b.recycle();}
    }

    private void setup(){
        stage.home();
        stage.originalView.freezeComparison(1748868000000L,0);
        HardwareKeys.reset(prefs);
        prefs.edit().putInt("left-key",KEYCODE_F8).putInt("right-key",KEYCODE_F9).apply();
        check(mapped(KEYCODE_F8,0)==KEYCODE_SOFT_LEFT&&mapped(KEYCODE_F9,0)==KEYCODE_SOFT_RIGHT,"legacy");
        HardwareKeys.reset(prefs);
        tap(KEYCODE_MENU,0,680,0);
        check(stage.options()!=null&&stage.options().contains("Physical keys"),"long Menu");
        keys(UP);frame("options");keys(OK);
        check(stage.keySetup.visible(),"open setup");
        frame("root");keys(OK);
        frame("test");
        KeyEvent release=event(KEYCODE_DPAD_RIGHT,106,ACTION_UP,0,1180,0);
        long begin=release.getDownTime();
        stage.dispatchKeyEvent(new KeyEvent(begin,begin,ACTION_DOWN,KEYCODE_DPAD_RIGHT,0,0,-1,106));
        stage.dispatchKeyEvent(new KeyEvent(begin,begin+920,ACTION_DOWN,KEYCODE_DPAD_RIGHT,4,0,-1,106));
        frame("hold");
        stage.dispatchKeyEvent(release);
        frame("release");
        keys(KEYCODE_NUMPAD_2,KEYCODE_F3,KEYCODE_ENDCALL);
        check(stage.keySetup.visible()&&stage.number().isEmpty()&&!stage.activityMenu().visible(),"test isolation");
        keys(BACK,DOWN,OK);frame("left");
        keys(OK);frame("capture");
        tap(SPARE,0,60,0);
        check(mapped(SPARE,0)==SPARE,"pending confirmation");frame("confirm");
        keys(NO);
        check(mapped(SPARE,0)==SPARE,"declined");
        keys(OK,SPARE,KEYCODE_MENU);
        check(mapped(SPARE,0)==KEYCODE_SOFT_LEFT,"confirmed");frame("assigned");
        check(!HardwareKeys.assign(prefs,KEYCODE_CALL,event(SPARE,0,ACTION_DOWN,0,0,0)),"conflict denied");
        keys(BACK,BACK);
        check(!stage.keySetup.visible()&&stage.options()!=null,"return to options");
        keys(BACK);stage.home();
        log.append("PASS setup, tester, confirmation, conflict refusal and return\n");
    }
    private void scanning(){
        tap(KEYCODE_MENU,0,710,0);
        keys(DOWN,DOWN,DOWN,DOWN,OK);
        check(stage.keySetup.visible(),"right shortcut");
        keys(OK);tap(KEYCODE_UNKNOWN,740,82,0);frame("scan");keys(YES);
        check(mapped(KEYCODE_UNKNOWN,740)==KEYCODE_SOFT_RIGHT&&mapped(KEYCODE_UNKNOWN,741)==KEYCODE_UNKNOWN,"scan alias");
        stage.home();
        tap(KEYCODE_UNKNOWN,740,0,0);
        check(stage.navigation().screen()==NativeNavigation.Screen.MAIN,"mapped standby Menu");
        keys(BACK,KEYCODE_NUMPAD_MULTIPLY,KEYCODE_NUMPAD_1,KEYCODE_NUMPAD_0,KEYCODE_NUMPAD_2,KEYCODE_POUND);
        check("*102#".equals(stage.number()),"numpad service code, no dispatch");
        frame("digits");
        keys(BACK,KEYCODE_NUMPAD_ADD,KEYCODE_NUMPAD_7,KEYCODE_DEL);
        check("+".equals(stage.number()),"plus and delete");keys(BACK);
        tap(KEYCODE_NUMPAD_0,0,930,FLAG_CANCELED);
        check("0".equals(stage.number()),"canceled hold");keys(BACK);
        tap(KEYCODE_NUMPAD_0,0,930,0);
        check("+".equals(stage.number()),"zero hold");keys(BACK);
        bind(KEYCODE_F3,KEYCODE_F7);
        keys(KEYCODE_F7);
        check(stage.activityMenu().visible(),"Activity alias");keys(KEYCODE_F7);
        check(!stage.activityMenu().visible(),"toggle");
        log.append("PASS scan identity, standby, Activity menu and numpad holds\n");
    }
    private static final class Receiver implements SonyApp {
        int count,code,character,repeats;
        public String appId(){return "key-test";}
        public boolean open(String id,Bundle args){return true;}
        public void draw(Canvas c){}
        public boolean writingKeys(){return true;}
        public boolean key(int key,int ch,int repeat){
            count++;code=key;character=ch;repeats=repeat;return true;
        }
    }
    private void feature(){
        Receiver sink=new Receiver();
        try{
            Field f=NativeLauncherActivity.class.getDeclaredField("activeApp");
            f.setAccessible(true);f.set(stage,sink);
        }catch(Exception e){throw new AssertionError(e);}
        keys(SPARE);check(sink.code==SonyApp.LSK,"left alias");
        tap(KEYCODE_UNKNOWN,740,52,0);check(sink.code==SonyApp.RSK,"right alias");
        bind(KEYCODE_CALL,KEYCODE_F4);bind(KEYCODE_ENDCALL,KEYCODE_F5);
        keys(KEYCODE_F4);check(sink.code==SonyApp.CALL,"call in receiver");
        keys(KEYCODE_F5);check(sink.code==SonyApp.END,"end in receiver");
        bind(KEYCODE_7,KEYCODE_F8);keys(KEYCODE_F8);
        check(sink.code==KEYCODE_7&&sink.character=='7',"Unicode editor digit");
        bind(KEYCODE_POUND,KEYCODE_F9);keys(KEYCODE_F9);
        check(sink.character=='#'&&sink.repeats==0,"editor hash");
        tap(KEYCODE_F9,0,800,0);check(sink.repeats==1,"held hash");
        bind(KEYCODE_DPAD_DOWN,KEYCODE_F10);keys(KEYCODE_F10);
        check(sink.code==SonyApp.DOWN,"direction");
        bind(KEYCODE_DEL,KEYCODE_F11);keys(KEYCODE_F11);check(sink.code==SonyApp.CLEAR,"clear");
        bind(KEYCODE_MENU,KEYCODE_F12);
        int start=sink.count;
        tap(KEYCODE_F12,0,800,0);
        check(stage.options()!=null&&sink.count==start,"held Menu intercept");
        keys(UP,OK,OK,SPARE,KEYCODE_F4,KEYCODE_F5,KEYCODE_F8);
        check(sink.count==start&&stage.keySetup.visible(),"modal intercept");
        stage.onBackPressed();stage.onBackPressed();
        check(!stage.keySetup.visible()&&stage.activeApp()==sink,"preserve activity");
        keys(BACK);check(stage.options()==null&&stage.activeApp()==sink,"resume app");
        stage.home();
        log.append("PASS editor, softkeys, direction, intercepted Call and End, held Menu and modal isolation\n");
    }
    private void recovery(){
        tap(KEYCODE_MENU,0,750,0);
        keys(DOWN,DOWN,DOWN,OK,DOWN,OK);frame("remove");keys(YES);
        check(mapped(SPARE,0)==SPARE&&mapped(KEYCODE_UNKNOWN,740)==KEYCODE_SOFT_RIGHT,"remove one");
        stage.home();
        tap(KEYCODE_MENU,0,750,0);keys(UP,OK,UP);
        frame("last");keys(OK);frame("reset");keys(OK);
        check(mapped(KEYCODE_F4,0)==KEYCODE_CALL,"reset defaults to No");
        keys(OK,UP,OK);
        check(mapped(KEYCODE_F4,0)==KEYCODE_F4&&mapped(KEYCODE_UNKNOWN,740)==KEYCODE_UNKNOWN,"D-pad reset");
        check(mapped(KEYCODE_F1,0)==KEYCODE_SOFT_LEFT&&mapped(KEYCODE_F2,0)==KEYCODE_SOFT_RIGHT,"defaults");
        stage.home();
        tap(KEYCODE_MENU,0,670,0);keys(UP,OK,DOWN,OK,OK);
        tap(SPARE,0,90,FLAG_CANCELED);
        keys(YES);check(mapped(SPARE,0)==SPARE,"canceled candidate");
        stage.home();check(!stage.keySetup.visible()&&stage.options()==null,"home dismisses");
        log.append("PASS remove, reset, canceled capture and Home\n");
    }
    private void run(){
        stage=(NativeLauncherActivity)startActivitySync(new Intent(getTargetContext(),NativeLauncherActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        prefs=stage.getSharedPreferences("native-launcher",0);
        Map<String,?> saved=prefs.getAll();
        try{
            long end=SystemClock.uptimeMillis()+30000;
            while(stage.originalView==null&&SystemClock.uptimeMillis()<end)SystemClock.sleep(80);
            ui(this::setup);ui(this::scanning);ui(this::feature);ui(this::recovery);
        }finally{
            ui(()->{stage.home();stage.finish();});
            waitForIdleSync();
            HardwareKeys.reset(prefs);
            SharedPreferences.Editor restore=prefs.edit();
            for(String key:saved.keySet())
                if(key.equals("left-key")||key.equals("right-key")||key.startsWith("keypad.alias."))
                    restore.putInt(key,(Integer)saved.get(key));
            check(restore.commit(),"restore fixture preferences");
        }
    }
    @Override public void onCreate(Bundle b){super.onCreate(b);start();}
    @Override public void onStart(){
        Bundle result=new Bundle();int code=0;
        try{run();log.append("PASS ").append(checks).append(" physical key checks\n");}
        catch(Throwable e){code=1;log.append("FAIL ").append(android.util.Log.getStackTraceString(e));}
        result.putString("stream",log.toString());finish(code,result);
    }
}
