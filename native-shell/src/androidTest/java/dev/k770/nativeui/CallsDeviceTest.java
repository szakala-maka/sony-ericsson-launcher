package dev.k770.nativeui;

import android.app.Instrumentation;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.KeyEvent;
import dev.k770.nativeui.counters.CounterFixture;
import dev.k770.nativeui.counters.SonyCountersApp;
import dev.k770.nativeui.phone.HistoryFixture;
import dev.k770.nativeui.phone.SonyPhoneApp;
import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import static android.view.KeyEvent.*;

/** Isolated emulator. Synthetic rows only, no call command, no save or send. */
public final class CallsDeviceTest extends Instrumentation {
    private static final int UP=KEYCODE_DPAD_UP,DOWN=KEYCODE_DPAD_DOWN,LEFT=KEYCODE_DPAD_LEFT,
            RIGHT=KEYCODE_DPAD_RIGHT,OK=KEYCODE_DPAD_CENTER,YES=KEYCODE_SOFT_LEFT,
            MORE=KEYCODE_SOFT_RIGHT,BACK=KEYCODE_BACK;
    private NativeLauncherActivity stage;
    private NativeLauncherView view;
    private SonyPhoneApp phone;
    private SonyCountersApp counters;
    private final HistoryFixture data=new HistoryFixture();
    private final CounterFixture totals=new CounterFixture();
    private int checks,exits;
    private String route="";
    private Bundle args;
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
    private void attach(SonyApp app){
        try{
            Field f=NativeLauncherActivity.class.getDeclaredField("activeApp");
            f.setAccessible(true);f.set(stage,app);
        }catch(ReflectiveOperationException e){throw new AssertionError(e);}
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
        try(FileOutputStream out=new FileOutputStream(new File(dir,"calls22-"+name+".png"))){
            check(view.renderError()==null,name+" "+view.renderError());
            check(b.compress(Bitmap.CompressFormat.PNG,100,out),"encode "+name);
        }catch(Exception e){throw new AssertionError(e);}
        finally{b.recycle();}
    }
    private void focus(int tab,long id){
        Bundle state=phone.save();
        check(state.getInt("page")==3&&state.getInt("filter")==tab&&state.getLongArray("call-focus")[tab]==id,
                "focus tab "+tab+" row "+id);
    }
    private void setup(){
        stage.home();
        view=stage.originalView;
        view.freezeComparison(1748868000000L,0);
        SonyUi ui=new SonyUi(stage,view.artwork,view.chrome,view::invalidate,()->exits++,
                (id,b)->{route=id;args=b;});
        ui.motion=view.motion;
        phone=data.create(ui);
        counters=totals.create(ui);
        attach(phone);
        phone.open("Calls",new Bundle());phone.resume();
        check(phone.emptyCallList(),"global empty popup");
        frame("empty");keys(YES);
    }
    private void exercise(){
        check(exits==1,"OK closes empty list");
        data.populate();phone.open("Calls",null);
        focus(0,1);frame("all");
        view.motion.reset();frame("entry",1000);frame("settled",1500);
        keys(RIGHT);focus(1,1);
        for(int i=0;i<9;i++)frame("slide"+i,1600+i*40);
        frame("missed");keys(DOWN);focus(1,5);
        keys(RIGHT);focus(2,2);frame("dialled");
        keys(RIGHT);focus(3,3);frame("answered");keys(OK);
        check(phone.save().getBoolean("call-detail"),"open private detail");
        frame("private");keys(MORE);frame("private-more");keys(BACK,YES);
        check(!phone.save().getBoolean("call-detail"),"private OK");
        keys(LEFT,LEFT);focus(1,5);
        keys(LEFT,DOWN);focus(0,2);keys(OK);frame("details");
        Bundle saved=phone.save();
        check(!saved.containsKey("dial")&&!saved.containsKey("editNumber")&&!saved.containsKey("editor"),
                "history state keeps IDs only");
        phone.pause();data.prepend();phone.restore(saved);phone.resume();
        focus(0,2);check(phone.save().getBoolean("call-detail"),"restore by ID after insertion");
        keys(BACK,MORE);frame("more");keys(UP,UP,OK);
        Bundle dial=phone.save();
        check(dial.getInt("page")==0&&"+12025550129".equals(dial.getBundle("dial").getString("text")),"edit before call");
        frame("edit");keys(BACK);focus(0,2);
        keys(MORE,DOWN,DOWN,OK);
        check(phone.save().getInt("page")==6,"contact name editor");
        keys(OK);
        check(phone.save().getInt("page")==7&&"+12025550129".equals(
                phone.save().getBundle("editor").getString("text")),"unsaved number prefill");
        frame("contact");keys(BACK,BACK);focus(0,2);
        keys(MORE,DOWN,OK);
    }
    private void races(){
        check("Msg_WriteNew".equals(route)&&"+12025550129".equals(args.getString("address"))
                &&args.size()==1,"only the draft address was routed");
        data.delay=true;keys(RIGHT,RIGHT);
        check(data.lastType==2,"outgoing query type");
        keys(OK);
        check(!phone.save().getBoolean("call-detail"),"no old selection while loading");
        data.complete(1);focus(2,2);data.complete(0);focus(2,2);
        data.delay=false;keys(OK);phone.pause();data.remove(2);phone.resume();
        focus(2,6);check(!phone.save().getBoolean("call-detail"),"deleted row loses detail");
        data.delay=true;keys(LEFT);data.grant=false;data.complete(0);
        focus(1,-1);frame("access");keys(OK);check(data.requests==1,"only prompted on approval");
        data.grant=true;data.delay=false;phone.permissionResult(SonyPhoneApp.REQUEST_PERMISSIONS,
                new String[]{android.Manifest.permission.READ_CALL_LOG},new int[]{0});
        focus(1,8);
        data.clear();keys(RIGHT);focus(2,-1);check(!phone.emptyCallList(),"empty tab stays open");
        frame("filtered-empty");keys(LEFT,LEFT);check(phone.emptyCallList(),"all empty");
        data.fail=true;phone.open("Calls",null);
        check(!phone.emptyCallList(),"error is not empty");
        frame("failed");data.fail=false;data.populate();keys(YES);focus(0,1);
        Bundle missed=new Bundle();missed.putBoolean("missed",true);phone.open("Calls",missed);
        focus(1,1);
        keys(LEFT,DOWN,DOWN,DOWN,DOWN,DOWN);focus(0,6);frame("scroll");
        phone.pause();attach(null);
    }
    private void ready(){
        long end=SystemClock.uptimeMillis()+10000;
        boolean[] flag={false};
        while(!flag[0]&&SystemClock.uptimeMillis()<end){
            ui(()->flag[0]=counters.ready());
            if(!flag[0])SystemClock.sleep(30);
        }
        check(flag[0],"counters ready");
    }
    private void openCounter(String id){
        ui(()->{attach(counters);check(counters.open(id,new Bundle()),id);counters.resume();});
        ready();
    }
    private void counterChecks(){
        openCounter(SonyCountersApp.CALLS);
        ui(()->{frame("zero");keys(MORE);frame("reset-menu");keys(DOWN,OK);frame("confirm");keys(BACK,BACK);});
        openCounter(SonyCountersApp.MESSAGES);
        ui(()->{frame("zero-msg");counters.pause();
            totals.addCall(1000,false,65);totals.addCall(2000,true,3605);
            totals.addMessage(1000,false);totals.addMessage(2000,true);});
        openCounter(SonyCountersApp.CALLS);
        ui(()->{frame("timers");keys(MORE,DOWN,OK,YES);});ready();
        ui(()->frame("reset"));
        openCounter(SonyCountersApp.MESSAGES);
        ui(()->{frame("messages");keys(MORE,YES);});ready();
        ui(()->{frame("reset-msg");counters.pause();totals.granted=false;});
        openCounter(SonyCountersApp.MESSAGES);
        ui(()->{
            check(totals.requests==0,"no spontaneous permissions");
            keys(YES);check(totals.requests==1,"message approval");
            counters.pause();attach(null);
            stage.home();stage.right();
            choose("Settings");
            for(int i=0;i<5&&!has("Calls_TimeAndCost_id");i++)keys(RIGHT);
            choose("Calls_TimeAndCost_id");
            check(stage.navigation().countersMenu()&&stage.navigation().entries().size()==3,"three counter entries");
            check(has(SonyCountersApp.CALLS)&&has(SonyCountersApp.MESSAGES)&&has("UINW_PS_DATA_COUNTERS"),"correct entries");
            frame("time-cost");
            choose("UINW_PS_DATA_COUNTERS");
            check("settings".equals(stage.activeApp().appId()),"data counters");
            frame("mobile");keys(DOWN);frame("mobile-boot");
            keys(MORE);frame("mobile-more");keys(BACK,BACK);
        });
        waitForIdleSync();
        ui(()->check(stage.activeApp()==null&&stage.navigation().countersMenu(),"return to time and cost"));
    }
    private boolean has(String id){
        for(OriginalMenu.Entry e:stage.navigation().entries())if(id.equals(e.id()))return true;
        return false;
    }
    private void choose(String id){
        NativeNavigation nav=stage.navigation();
        for(int i=0;i<nav.entries().size();i++)if(id.equals(nav.entries().get(i).id())){
            nav.selectIndex(i);keys(OK);return;
        }
        throw new AssertionError("Missing "+id);
    }
    private void run(){
        stage=(NativeLauncherActivity)startActivitySync(new Intent(getTargetContext(),NativeLauncherActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try{
            long end=SystemClock.uptimeMillis()+30000;
            while(stage.originalView==null&&SystemClock.uptimeMillis()<end)SystemClock.sleep(80);
            ui(this::setup);waitForIdleSync();
            ui(this::exercise);waitForIdleSync();
            ui(this::races);counterChecks();
            log.append("PASS synthetic call log, stale results, withheld numbers, drafts, counter resets and data usage\n");
        }finally{
            ui(()->{if(phone!=null)phone.destroy();if(counters!=null)counters.destroy();stage.finish();});
        }
    }
    @Override public void onCreate(Bundle b){super.onCreate(b);start();}
    @Override public void onStart(){
        Bundle result=new Bundle();int code=0;
        try{run();log.append("PASS ").append(checks).append(" call history checks\n");}
        catch(Throwable e){code=1;log.append("FAIL ").append(android.util.Log.getStackTraceString(e));}
        result.putString("stream",log.toString());finish(code,result);
    }
}
