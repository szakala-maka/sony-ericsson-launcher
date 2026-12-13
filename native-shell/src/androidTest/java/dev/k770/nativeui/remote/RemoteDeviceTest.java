package dev.k770.nativeui.remote;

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
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import static android.view.KeyEvent.*;
import static dev.k770.nativeui.remote.RemotePeers.*;

/** Physical key routing in the real launcher with in-process peers. No adapter, radio, grant or host access. */
public final class RemoteDeviceTest extends Instrumentation {
    private static final int UP=KEYCODE_DPAD_UP,DOWN=KEYCODE_DPAD_DOWN,LEFT=KEYCODE_DPAD_LEFT,
            RIGHT=KEYCODE_DPAD_RIGHT,OK=KEYCODE_DPAD_CENTER,YES=KEYCODE_SOFT_LEFT,
            NO=KEYCODE_SOFT_RIGHT,BACK=KEYCODE_BACK;
    private static final String ADDRESS="02:00:00:00:00:11";
    private NativeLauncherActivity stage;
    private SonyRemoteApp app;
    private int checks,connects,closes,permissions,settings,reads;
    private volatile State state=State.READY;
    private boolean refuse;
    private RemoteLink.Listener callback;
    private final List<byte[]> reports=new ArrayList<>();
    private final StringBuilder log=new StringBuilder();

    private void check(boolean ok,String name){if(!ok)throw new AssertionError(name);checks++;}
    private final class Peers extends RemotePeers {
        Peers(){super(stage);}
        @Override Result read(){
            reads++;
            return state!=State.READY?new Result(state):new Result(State.READY,Arrays.asList(
                    new Peer("Studio laptop",ADDRESS),new Peer("Office PC","02:00:00:00:00:22")));
        }
        @Override boolean settings(){settings++;return true;}
        @Override boolean permission(){permissions++;return true;}
        @Override RemoteLink link(){
            return new RemoteLink(){
                boolean closed;
                public void connect(String address,Listener listener){
                    check(ADDRESS.equals(address),"wrong peer");connects++;callback=listener;
                }
                public void close(){check(!closed,"double close");closed=true;closes++;}
                public boolean send(int id,byte[] report){
                    check(!closed&&stage.hasWindowFocus(),"inactive report");
                    check(id==1&&report.length==8||id==2&&report.length==3,"report size");
                    reports.add(report.clone());return !refuse;
                }
            };
        }
    }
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
        try(FileOutputStream file=new FileOutputStream(new File(dir,"remote34-"+name+".png"))){
            check(stage.originalView.renderError()==null,"render "+name+" "+stage.originalView.renderError());
            check(b.compress(Bitmap.CompressFormat.PNG,100,file),"export "+name);
        }finally{b.recycle();}
    }
    private void page(String expected){
        String actual=app.save().getString("page");
        check(expected.equals(actual),expected+" got "+actual);
    }
    private Object field(Object owner,String name)throws Exception{
        Field f=owner.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(owner);
    }
    @SuppressWarnings("unchecked")
    private void setup()throws Exception{
        stage.home();
        stage.originalView.freezeComparison(1748868000000L,0);
        List<SonyApp> apps=(List<SonyApp>)field(stage,"sonyApps");
        app=new SonyRemoteApp((SonyUi)field(stage,"sonyUi"),new Peers());
        int index=0;
        while(!"remote".equals(apps.get(index).appId()))index++;
        apps.set(index,app).destroy();
        stage.openSonyApp("MenuItem_Bt_HID",new Bundle());
        check(stage.activeApp()==app&&stage.hasWindowFocus(),"foreground remote");
        page("PROFILES");frame("profiles");
        keys(NO);page("GUIDE");frame("desktop");keys(UP);frame("desktop-end");
        keys(YES);page("PRACTICE");frame("practice");keys(RIGHT,DOWN,RIGHT);frame("move");
        keys(KEYCODE_NUMPAD_3);frame("alt");keys(YES,NO,OK,BACK);page("GUIDE");
        keys(BACK,DOWN,NO);frame("media");keys(UP);frame("media-end");keys(BACK,DOWN,NO);
        frame("presenter");keys(UP);frame("presenter-end");keys(OK);frame("offline");
        keys(KEYCODE_VOLUME_UP);frame("slide");keys(BACK,BACK,DOWN);
        check(reads==0&&reports.isEmpty()&&connects==0,"practice touched Bluetooth");
    }
    private void waitHosts(){
        long end=SystemClock.uptimeMillis()+5000;
        boolean[] ready={false};
        do{
            ui(()->ready[0]="HOSTS".equals(app.save().getString("page")));
            if(ready[0])return;
            SystemClock.sleep(20);
        }while(SystemClock.uptimeMillis()<end);
        throw new AssertionError("missing device list");
    }
    private void list(State next){
        state=next;
        ui(()->{page("PROFILES");keys(OK);page("READING");});
        waitHosts();
    }
    private void connect(){
        list(State.READY);
        ui(()->{
            int n=connects;
            frame("hosts");keys(OK);page("CONFIRM");keys(YES);check(connects==n,"unseen approval");
            frame("approve");keys(OK);check(connects==n,"center approval");
            page("HOSTS");frame("devices");keys(OK);frame("confirm");
            if(n==0){keys(LEFT,OK);check(connects==0,"confirm must render");frame("yes");keys(OK);}
            else keys(YES);
            page("CONNECTING");frame("connecting");
            check(connects==n+1,"explicit consent");
        });
    }
    private void mapping(int profile)throws Exception{
        int sent=reports.size();
        callback.connected();page("LIVE");
        keys(KEYCODE_1);check(reports.size()==sent,"no action before live display");
        frame("live"+profile);
        for(int key:RemoteProfile.keys(profile)){
            int code=key=='*'?KEYCODE_STAR:key=='#'?KEYCODE_POUND:key==RemoteProfile.VOL_UP?KEYCODE_VOLUME_UP:
                    key==RemoteProfile.VOL_DOWN?KEYCODE_VOLUME_DOWN:KEYCODE_0+key-'0';
            keys(code);
            byte[] expected=new byte[8];
            expected[0]=(byte)RemoteProfile.modifiers(profile,key);
            expected[2]=(byte)RemoteProfile.usage(profile,key);
            check(reports.size()==sent+2&&Arrays.equals(reports.get(sent),expected)
                    &&Arrays.equals(reports.get(sent+1),new byte[8]),"tap/release "+profile+" "+key);
            sent+=2;
        }
        frame("action"+profile);
        keys(RIGHT,DOWN,UP,LEFT,YES,NO,OK);
        check(reports.size()==sent+10,"mouse input");
        for(byte[] expected:new byte[][]{{0,4,0},{0,0,4},{0,0,-4},{0,-4,0},{1,0,0},{0,0,0},
                {2,0,0},{0,0,0},{1,0,0},{0,0,0}})check(Arrays.equals(reports.get(sent++),expected),"mouse bytes");
        long now=SystemClock.uptimeMillis();
        stage.dispatchKeyEvent(new KeyEvent(now,now,ACTION_DOWN,KEYCODE_2,5));
        check(reports.size()==sent,"ignore repeated command");
        stage.dispatchKeyEvent(new KeyEvent(now,now,ACTION_DOWN,LEFT,20));
        check(reports.get(sent)[1]==-22,"held movement");
    }
    private void run()throws Exception{
        stage=(NativeLauncherActivity)startActivitySync(new Intent(getTargetContext(),NativeLauncherActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try{
            long until=SystemClock.uptimeMillis()+40000;
            while((stage.originalView==null||!stage.hasWindowFocus())&&SystemClock.uptimeMillis()<until)SystemClock.sleep(80);
            ui(this::setup);
            list(State.DENIED);ui(()->{frame("permission");keys(YES);check(permissions==1,"permission boundary");});
            list(State.OFF);ui(()->{frame("off");keys(YES);check(settings==1,"settings boundary");});
            list(State.OLD);ui(()->{frame("old");keys(OK);check(settings==1,"legacy offline");});
            list(State.READY);ui(()->{
                frame("paired");keys(DOWN,OK);page("HOSTS");
                frame("second");keys(OK);page("CONFIRM");frame("second-confirm");keys(NO,BACK);
                check(connects==0,"canceled");
            });
            connect();ui(()->{keys(BACK);callback.connected();callback.failed("late");page("PROFILES");});
            connect();ui(()->{((Runnable)field(app,"timeout")).run();page("ERROR");frame("timeout");keys(BACK);});
            connect();ui(()->{
                mapping(0);keys(KEYCODE_F3);page("PROFILES");keys(BACK);
                check(closes==connects,"activity interruption");keys(DOWN);
            });
            connect();ui(()->{
                mapping(1);Bundle saved=app.save();app.pause();app.restore(saved);app.resume();page("PROFILES");
                check(closes==connects&&!saved.containsKey("address"),"recreation");keys(DOWN);
            });
            connect();ui(()->{
                mapping(2);stage.onWindowFocusChanged(false);page("PROFILES");stage.onWindowFocusChanged(true);
                check(closes==connects,"window interruption");
            });
            connect();ui(()->{
                callback.connected();frame("release");refuse=true;keys(KEYCODE_1);page("ERROR");frame("failed");keys(BACK);
                check(closes==connects,"failure cleanup");refuse=false;
            });
            connect();ui(()->{
                callback.connected();frame("back");keys(BACK);page("PROFILES");
                check(closes==connects,"back cleanup");
            });
            connect();ui(()->{
                callback.connected();frame("end");
                int before=reports.size();
                keys(KEYCODE_ENDCALL,KEYCODE_1);page("PROFILES");
                frame("closing");
                check(closes==connects&&reports.size()==before,"no stale action before posted exit");
            });
            waitForIdleSync();ui(()->check(stage.activeApp()==null,"exit"));
        }finally{ui(()->stage.finish());}
    }
    @Override public void onCreate(Bundle b){super.onCreate(b);start();}
    @Override public void onStart(){
        Bundle result=new Bundle();int code=0;
        try{run();log.append("PASS ").append(checks).append(" remote control checks\n");}
        catch(Throwable e){code=1;log.append("FAIL ").append(android.util.Log.getStackTraceString(e));}
        result.putString("stream",log.toString());finish(code,result);
    }
}
