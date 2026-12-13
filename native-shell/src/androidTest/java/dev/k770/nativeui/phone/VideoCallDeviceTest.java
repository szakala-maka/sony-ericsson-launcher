package dev.k770.nativeui.phone;

import android.app.Instrumentation;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.KeyEvent;
import dev.k770.nativeui.NativeLauncherActivity;
import dev.k770.nativeui.SonyApp;
import dev.k770.nativeui.SonyUi;
import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.List;
import static android.view.KeyEvent.*;
import android.content.ComponentName;

/** Physical key routing in the real launcher with synthetic contacts, apps and dialer. No calls. */
public final class VideoCallDeviceTest extends Instrumentation {
    private static final int UP=KEYCODE_DPAD_UP,DOWN=KEYCODE_DPAD_DOWN,LEFT=KEYCODE_DPAD_LEFT,
            RIGHT=KEYCODE_DPAD_RIGHT,OK=KEYCODE_DPAD_CENTER,YES=KEYCODE_SOFT_LEFT,
            NO=KEYCODE_SOFT_RIGHT,BACK=KEYCODE_BACK;
    private NativeLauncherActivity stage;
    private SonyPhoneApp app;
    private VideoPanel panel;
    private int checks,attempts,launches;
    private String sent="",saved="",launched="";
    private boolean missing;
    private final StringBuilder log=new StringBuilder();
    private final ComponentName system=new ComponentName("example.phone","example.phone.Dial");
    private final class Fake extends VideoPanel.Android {
        Fake(){super(stage);}
        ComponentName target(){return missing?null:system;}
        String label(ComponentName target){return "System Phone";}
        String status(){return "Video accounts unknown";}
        boolean dial(ComponentName expected,String number){
            attempts++;
            if(!expected.equals(target()))return false;
            sent=number;return true;
        }
        List<VideoPanel.Entry> catalog(){
            return Arrays.asList(new VideoPanel.Entry("example.chat/.Main","Chat"),
                    new VideoPanel.Entry("example.meet/.Main","Meet"));
        }
        boolean launch(String id){launches++;launched=id;return true;}
        String load(){return saved;}
        void save(String value){saved=value;}
    }
    private void check(boolean ok,String name){if(!ok)throw new AssertionError(name);checks++;}
    private interface Step {void run()throws Exception;}
    private void ui(Step work){
        Throwable[] error={null};
        runOnMainSync(()->{try{work.run();}catch(Throwable e){error[0]=e;}});
        if(error[0]!=null)throw new AssertionError(error[0]);
    }
    private void keys(int... codes){
        for(int code:codes){
            long now=SystemClock.uptimeMillis();
            stage.dispatchKeyEvent(new KeyEvent(now,now,ACTION_DOWN,code,0));
            stage.dispatchKeyEvent(new KeyEvent(now,now,ACTION_UP,code,0));
        }
    }
    private void frame(String name)throws Exception{
        File dir=new File(stage.getFilesDir(),"display-checks");
        if(!dir.isDirectory()&&!dir.mkdirs())throw new AssertionError("exports");
        Bitmap b=stage.originalView.copyNativeFrame();
        try(FileOutputStream file=new FileOutputStream(new File(dir,"video35-"+name+".png"))){
            check(stage.originalView.renderError()==null,"render "+name+" "+stage.originalView.renderError());
            check(b.compress(Bitmap.CompressFormat.PNG,100,file),"export "+name);
        }finally{b.recycle();}
    }
    private Object field(Object owner,String name)throws Exception{
        Field f=owner.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(owner);
    }
    @SuppressWarnings("unchecked")
    private void setup()throws Exception{
        stage.home();
        stage.originalView.freezeComparison(1748868000000L,0);
        List<SonyApp> apps=(List<SonyApp>)field(stage,"sonyApps");
        SonyUi ui=(SonyUi)field(stage,"sonyUi");
        panel=new VideoPanel(ui,new Fake(),rows->{
            rows.add(1,11,"Ada Morgan","+12025550100");
            rows.add(1,12,"Ada Morgan","2025550101");
            rows.add(2,21,"Ben Taylor","2025550102");
        });
        VoiceFixture voice=new VoiceFixture();
        app=new SonyPhoneApp(ui,null,voice,voice,null,panel);
        int index=0;
        while(!"phone".equals(apps.get(index).appId()))index++;
        apps.set(index,app).destroy();
        Bundle injected=new Bundle();injected.putString("number","2025550198");
        stage.openSonyApp("MultimediaTelephony",injected);
        check(stage.activeApp()==app&&stage.hasWindowFocus(),"foreground video");
        page("HOME");frame("home");
        check(number().isEmpty(),"ignored external prefill");
        keys(KEYCODE_0);app.key(KEYCODE_0,'0',1);check(number().equals("+"),"hold zero");
        keys(KEYCODE_1,KEYCODE_2,KEYCODE_3,KEYCODE_POUND);page("NOTICE");
        keys(BACK);check(number().isEmpty(),"service code cleared");keys(BACK);
        keys(OK,KEYCODE_1,OK);page("NOTICE");keys(BACK,BACK);
        keys(KEYCODE_STAR,KEYCODE_NUMPAD_1,KEYCODE_2,KEYCODE_0,KEYCODE_2,
                KEYCODE_5,KEYCODE_5,KEYCODE_5,KEYCODE_0,KEYCODE_1,KEYCODE_0,KEYCODE_7);
        page("NUMBER");frame("number");
        check(number().equals("+12025550107"),"physical digits "+number());
        keys(LEFT,KEYCODE_DEL,KEYCODE_4,RIGHT);
        check(number().equals("+12025550147"),"cursor");
        frame("edited");keys(KEYCODE_CALL);page("REVIEW");
        app.key(SonyApp.SELECT,0,0);
        check(attempts==0,"undrawn confirmation");
        frame("review");app.key(SonyApp.LSK,0,1);keys(KEYCODE_CALL);
        check(attempts==0,"repeat or call bypass");
        keys(NO);page("NUMBER");keys(OK);frame("again");
        app.pause();app.resume();page("NUMBER");check(attempts==0,"interruption");
        keys(OK);frame("focus");
        stage.onWindowFocusChanged(false);page("NUMBER");stage.onWindowFocusChanged(true);
        keys(OK);frame("menu");keys(KEYCODE_F3);page("NUMBER");keys(KEYCODE_F3);
        keys(OK);frame("restart");
        Bundle state=app.save();
        check(state.size()==1&&state.containsKey("page"),"private saved state");
        app.restore(state);page("HOME");check(number().isEmpty(),"restart lost number");
        stage.openSonyApp("Dial",injected);
        keys(OK);frame("more");keys(UP);frame("shortcut");keys(OK);
        page("NUMBER");check(number().equals("2025550198"),"prefill from dial");
        keys(BACK,DOWN,OK);page("CONTACTS");
    }
    private void page(String expected)throws Exception{
        Object actual=field(panel,"page");
        check(expected.equals(actual.toString()),expected+" got "+actual);
    }
    private String number()throws Exception{return (String)field(panel,"number");}
    private void contacts(){
        long end=SystemClock.uptimeMillis()+6000;
        boolean[] ready={false};
        do{
            ui(()->ready[0]="CONTACTS".equals(field(field(panel,"contacts"),"page").toString()));
            if(ready[0])return;
            SystemClock.sleep(60);
        }while(SystemClock.uptimeMillis()<end);
        throw new AssertionError("contact timeout");
    }
    private void run()throws Exception{
        stage=(NativeLauncherActivity)startActivitySync(new Intent(getTargetContext(),NativeLauncherActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try{
            long until=SystemClock.uptimeMillis()+40000;
            while((stage.originalView==null||!stage.hasWindowFocus())&&SystemClock.uptimeMillis()<until)SystemClock.sleep(80);
            ui(this::setup);
            contacts();
            ui(()->{
                frame("contacts");keys(KEYCODE_2,KEYCODE_3,KEYCODE_2);frame("search");
                keys(OK);frame("numbers");keys(DOWN);frame("second");keys(OK);
                page("NUMBER");check(number().equals("2025550101"),"selected "+number());
                frame("selected");keys(OK);page("REVIEW");frame("recipient");
                missing=true;keys(OK);page("NOTICE");frame("changed");
                check(sent.isEmpty(),"dialer changed");
                keys(BACK,OK);page("NOTICE");frame("unavailable");keys(BACK);
                missing=false;keys(OK);frame("confirm");keys(YES);page("NUMBER");
                check(sent.equals("2025550101")&&attempts==2,"explicit handoff");
                keys(BACK,DOWN,OK);page("APPS");frame("apps");
                keys(OK);page("PICK");frame("catalog");
                keys(KEYCODE_6,KEYCODE_3,KEYCODE_3,KEYCODE_8);frame("meet");
                keys(OK);page("DETAIL");frame("detail");keys(BACK);
                check(saved.isEmpty(),"cancelled pin");frame("retry");keys(OK);frame("add");keys(OK);
                page("APPS");check("example.meet/.Main".equals(saved)&&launches==0,"saved only");
                app.pause();app.resume();frame("pinned");keys(OK);
                check(launches==1&&launched.equals(saved),"launch");
                keys(NO);page("REMOVE");frame("remove");keys(BACK);
                check(!saved.isEmpty(),"cancelled removal");keys(NO);frame("unpin");keys(YES);
                check(saved.isEmpty()&&launches==1,"removed only");
                keys(BACK,DOWN,OK);page("INFO");frame("info");
                keys(DOWN,DOWN,DOWN,DOWN,DOWN,DOWN);frame("limits");keys(BACK,BACK);
                check(attempts==2,"unexpected dialer");
            });
            waitForIdleSync();ui(()->check(stage.activeApp()==null,"exit"));
        }finally{ui(()->stage.finish());}
    }
    @Override public void onCreate(Bundle b){super.onCreate(b);start();}
    @Override public void onStart(){
        Bundle result=new Bundle();int code=0;
        try{run();log.append("PASS ").append(checks).append(" video call checks\n");}
        catch(Throwable e){code=1;log.append("FAIL ").append(android.util.Log.getStackTraceString(e));}
        result.putString("stream",log.toString());finish(code,result);
    }
}
