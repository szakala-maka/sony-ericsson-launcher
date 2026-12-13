package dev.k770.nativeui;

import android.app.Instrumentation;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.KeyEvent;
import dev.k770.nativeui.phone.VoiceFixture;
import static android.telecom.Call.*;
import dev.k770.nativeui.phone.SonyPhoneApp;
import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import static android.view.KeyEvent.*;

/** Isolated emulator. Synthetic voice states and SIMs only. No live calls or network requests. */
public final class InCallDeviceTest extends Instrumentation {
    private static final int UP=KEYCODE_DPAD_UP,DOWN=KEYCODE_DPAD_DOWN,LEFT=KEYCODE_DPAD_LEFT,
            RIGHT=KEYCODE_DPAD_RIGHT,OK=KEYCODE_DPAD_CENTER,YES=KEYCODE_SOFT_LEFT,
            MORE=KEYCODE_SOFT_RIGHT,BACK=KEYCODE_BACK;
    private NativeLauncherActivity stage;
    private NativeLauncherView view;
    private SonyPhoneApp phone;
    private final VoiceFixture fake=new VoiceFixture();
    private int checks,exits;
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
    private void keys(int... codes){
        for(int code:codes){
            stage.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,code));
            stage.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP,code));
        }
    }
    private void frame(String name){frame(name,-1);}
    private void frame(String name,long millis){
        File dir=new File(stage.getFilesDir(),"display-checks");
        check(dir.isDirectory()||dir.mkdirs(),"export folder");
        Bitmap b=millis<0?view.copyNativeFrame():view.copyMotionFrame(millis);
        try(FileOutputStream out=new FileOutputStream(new File(dir,"voice24-"+name+".png"))){
            check(view.renderError()==null,name+" "+view.renderError());
            check(b.compress(Bitmap.CompressFormat.PNG,100,out),"encode "+name);
        }catch(Exception e){throw new AssertionError(e);}
        finally{b.recycle();}
    }
    @SuppressWarnings("unchecked")
    private void setup(){
        stage.home();view=stage.originalView;
        view.freezeComparison(1748868000000L,0);
        SonyUi ui=new SonyUi(stage,view.artwork,view.chrome,view::invalidate,()->exits++,(id,b)->{});
        ui.motion=view.motion;
        phone=fake.create(ui);
        try{
            Field apps=NativeLauncherActivity.class.getDeclaredField("sonyApps");
            apps.setAccessible(true);
            java.util.List<SonyApp> list=(java.util.List<SonyApp>)apps.get(stage);
            check(list.get(0) instanceof SonyPhoneApp,"native phone first");
            list.set(0,phone).destroy();
        }catch(Exception e){throw new AssertionError(e);}
    }
    private void codes(){
        keys(KEYCODE_STAR,KEYCODE_1,KEYCODE_0,KEYCODE_2,KEYCODE_POUND);
        check("*102#".equals(stage.number()),"standby code intact");
        frame("code");keys(KEYCODE_CALL);
        check(stage.activeApp()==phone&&fake.sent==0&&stage.number().isEmpty(),"Call opens SIM selection");
        check(phone.save().getInt("page")==11,"USSD ownership");
        keys(DOWN);frame("sim");keys(OK);
        check(fake.sent==0,"no implicit send");frame("confirm");
        phone.key(SonyApp.SELECT,0,1);check(fake.sent==0,"held confirmation");
        keys(YES,YES,OK);
        check(fake.sent==1&&"*102#".equals(fake.code)&&fake.sim==18,"explicit send on SIM 2");
        frame("pending");fake.respond();frame("response");
        Bundle saved=phone.save();
        check(saved.getBundle("dial").getString("text","").isEmpty(),"no code in draft");
        keys(YES);fake.respond();
        check(phone.save().getInt("page")==0,"late response ignored");
        phone.restore(saved);check(fake.sent==1&&phone.save().getInt("page")==0,"no replay");
        keys(KEYCODE_STAR,KEYCODE_1,KEYCODE_0,KEYCODE_2,KEYCODE_POUND);
        check(!phone.save().containsKey("dial"),"no saved service code");
        keys(YES,OK,MORE);
        check(phone.save().getInt("page")==0&&fake.sent==1,"cancel without send");
        Bundle args=new Bundle();args.putString("number","*123*45#");phone.open("Dial",args);
        check(fake.sent==1,"prefill never sends");keys(KEYCODE_CALL,OK,OK);
        check(fake.sent==2&&fake.sim==6&&"*123*45#".equals(fake.code),"multipart code");
        keys(BACK);fake.respond();check(phone.save().getInt("page")==0,"late reply after back");
    }
    private void action(String value){check(fake.action.equals(value),value+" actual "+fake.action);}
    private void animation(String name,int state){
        fake.show(state,false,false,false);
        for(int i=0;i<5;i++){fake.age(300*i+30);frame(name+i);}
    }
    private void calls(){
        fake.headset=true;
        fake.show(STATE_DIALING,false,false,false);fake.age(1540);frame("out-headset");
        fake.show(STATE_RINGING,false,false,false);fake.age(1540);frame("in-headset");
        fake.show(STATE_ACTIVE,false,false,false);frame("headset");
        fake.headset=false;
        animation("dial",STATE_DIALING);
        keys(YES);action("END");
        animation("incoming",STATE_RINGING);
        android.content.SharedPreferences answer=stage.getSharedPreferences("sony-answer-v1",0);
        boolean existed=answer.contains("any-key"),old=answer.getBoolean("any-key",false);
        try{
            int start=fake.count;
            answer.edit().putBoolean("any-key",false).apply();
            keys(KEYCODE_7,DOWN);check(fake.count==start,"Normal ignores digits and directions");
            answer.edit().putBoolean("any-key",true).apply();
            phone.key(SonyApp.UP,0,1);phone.key(KEYCODE_7,'7',1);
            check(fake.count==start,"Any key ignores repeated digits and directions");
            keys(KEYCODE_7);action("ANSWER");keys(LEFT);action("ANSWER");
            keys(KEYCODE_STAR);action("ANSWER");keys(KEYCODE_POUND);action("SILENCE");
        }finally{
            if(existed)answer.edit().putBoolean("any-key",old).apply();
            else answer.edit().remove("any-key").apply();
        }
        keys(KEYCODE_POUND);action("SILENCE");
        fake.volume();action("SILENCE");fake.volume();action("END");
        keys(MORE);action("END");
        keys(YES);action("ANSWER");
        fake.show(STATE_ACTIVE,false,false,false);frame("active");
        keys(KEYCODE_POUND);action("TONE");
        int count=fake.count;phone.key(KEYCODE_7,'7',1);check(count==fake.count,"DTMF repeat ignored");
        keys(MORE);frame("more");keys(OK);action("SPEAKER");
        fake.show(STATE_ACTIVE,false,true,false);frame("speaker");
        phone.key(SonyApp.CLEAR,0,1);action("MUTE");
        fake.show(STATE_ACTIVE,true,true,false);frame("both");
        fake.show(STATE_ACTIVE,true,false,false);frame("mute");
        keys(MORE,DOWN,DOWN,OK);action("HOLD");
        fake.show(STATE_HOLDING,false,false,false);frame("held");
        count=fake.count;keys(KEYCODE_2);check(fake.count==count,"held no tone");
        keys(MORE,OK);action("HOLD");
        fake.show(STATE_ACTIVE,false,false,true);frame("two");
        keys(MORE,DOWN,DOWN,OK);action("SWITCH");
        keys(MORE,DOWN);
        fake.show(STATE_RINGING,false,false,true);frame("waiting");keys(KEYCODE_CALL);
        action("ANSWER");count=fake.count;
        phone.key(SonyApp.LSK,0,1);check(count==fake.count,"no repeated answer");
        fake.show(STATE_ACTIVE,false,false,false);keys(KEYCODE_ENDCALL);action("END");
        fake.show(STATE_DISCONNECTING,false,false,false);frame("ending");
        fake.show(-1,false,false,false);frame("ended");keys(YES);
    }
    private void run(){
        stage=(NativeLauncherActivity)startActivitySync(new Intent(getTargetContext(),NativeLauncherActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try{
            long end=SystemClock.uptimeMillis()+30000;
            while(stage.originalView==null&&SystemClock.uptimeMillis()<end)SystemClock.sleep(80);
            ui(this::setup);ui(this::codes);ui(this::calls);waitForIdleSync();
            ui(()->check(exits==1,"dismiss ended call"));
        }finally{ui(()->stage.finish());}
    }
    @Override public void onCreate(Bundle b){super.onCreate(b);start();}
    @Override public void onStart(){
        Bundle result=new Bundle();int code=0;
        try{run();log.append("PASS ").append(checks).append(" voice and USSD checks\n");}
        catch(Throwable e){code=1;log.append("FAIL ").append(android.util.Log.getStackTraceString(e));}
        result.putString("stream",log.toString());finish(code,result);
    }
}
