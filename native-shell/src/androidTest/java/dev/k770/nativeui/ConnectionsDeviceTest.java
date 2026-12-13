package dev.k770.nativeui;

import android.app.Instrumentation;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.KeyEvent;
import dev.k770.nativeui.answer.SonyAnswerApp;
import dev.k770.nativeui.connections.*;
import dev.k770.nativeui.light.*;
import dev.k770.nativeui.bluetooth.*;
import java.util.Arrays;
import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import static android.view.KeyEvent.*;

/** Isolated emulator. All system controls and data sources are synthetic. */
public final class ConnectionsDeviceTest extends Instrumentation {
    private static final int UP=KEYCODE_DPAD_UP,DOWN=KEYCODE_DPAD_DOWN,LEFT=KEYCODE_DPAD_LEFT,
            RIGHT=KEYCODE_DPAD_RIGHT,OK=KEYCODE_DPAD_CENTER,YES=KEYCODE_SOFT_LEFT,
            MORE=KEYCODE_SOFT_RIGHT,BACK=KEYCODE_BACK;
    private NativeLauncherActivity stage;
    private NativeLauncherView view;
    private final ConnectionFixture fake=new ConnectionFixture();
    private final Lamp lamp=new Lamp();
    private final Devices devices=new Devices();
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
        try(FileOutputStream out=new FileOutputStream(new File(dir,"link25-"+name+".png"))){
            check(view.renderError()==null,name+" "+view.renderError());
            check(b.compress(Bitmap.CompressFormat.PNG,100,out),"encode "+name);
        }catch(Exception e){throw new AssertionError(e);}
        finally{b.recycle();}
    }
    private static final class Lamp implements LightBackend {
        int starts, stops;
        State state=State.ON;
        public void start(Listener l){starts++;l.onState(state);}
        public void stop(){stops++;}
    }
    private static final class Devices implements BluetoothBackend {
        int launches;
        State state=State.ON;
        public void start(Listener l){
            l.onState(state,Arrays.asList(new Device("HBH-DS970",true,true,true,true),
                    new Device("K770i",true,false,false,false)));
        }
        public void stop(){}
        public boolean openSettings(){launches++;return true;}
    }
    @SuppressWarnings("unchecked")
    private void setup(){
        stage.home();view=stage.originalView;view.freezeComparison(1748868000000L,0);
        SonyUi ui=new SonyUi(stage,view.artwork,view.chrome,view::invalidate,()->exits++,(id,b)->{});
        ui.motion=view.motion;
        try{
            Field apps=NativeLauncherActivity.class.getDeclaredField("sonyApps");
            apps.setAccessible(true);
            java.util.List<SonyApp> list=(java.util.List<SonyApp>)apps.get(stage);
            for(SonyApp app:new SonyApp[]{new SonyLightApp(ui,lamp,170),new SonyBluetoothApp(ui,devices),
                    new SonyAnswerApp(ui),fake.create(ui)}){
                int pos=0;while(!app.appId().equals(list.get(pos).appId()))pos++;
                list.set(pos,app).destroy();
            }
        }catch(Exception e){throw new AssertionError(e);}
    }
    private SonyApp open(String entry,String module){
        stage.openSonyApp(entry,new Bundle());
        check(stage.activeApp()!=null&&module.equals(stage.activeApp().appId()),entry);
        return stage.activeApp();
    }
    private void verify(String entry,SystemPage first){
        int n=fake.opens;
        SonyApp app=open(entry,"connections");
        check(entry.equals(app.save().getString("entry")),entry+" exact");
        app.key(SonyApp.LSK,0,1);
        keys(MORE);check(app.save().getBoolean("help"),entry+" help");
        Bitmap b=view.copyNativeFrame();b.recycle();
        check(view.renderError()==null,entry+" "+view.renderError());
        Bundle state=app.save();app.pause();app.restore(state);app.resume();keys(BACK);
        check(fake.opens==n,entry+" no automatic launch");
        keys(OK);
        if(first==SystemPage.STATUS||first==SystemPage.CABLE||first==SystemPage.CONNECTION)
            check(fake.opens==n&&app.save().getBoolean("report"),entry+" report");
        else check(fake.opens==n+1&&fake.last==first,entry+" page");
    }
    // Resolve real exported system components, intercept every start before it can leave the test.
    private void resolvePages(){
        for(SystemPage page:new SystemPage[]{SystemPage.CALLS,SystemPage.MOBILE,SystemPage.SIM,
                SystemPage.NETWORK,SystemPage.TETHER,SystemPage.APN,SystemPage.SYNC,SystemPage.STORAGE,
                SystemPage.SECURITY,SystemPage.ADMIN,SystemPage.WIFI,SystemPage.BLUETOOTH,SystemPage.UPDATE}){
            android.content.ContextWrapper spy=new android.content.ContextWrapper(stage){
                @Override public void startActivity(Intent intent){
                    check(intent.getComponent()!=null&&intent.getData()==null&&intent.getExtras()==null,
                            "explicit, no arguments "+page);
                    if(page==SystemPage.SIM)check(!intent.getComponent().getClassName().contains("Onboarding"),
                            "no onboarding");
                }
            };
            check(page.open(spy),"API 36 system handler for "+page);
        }
    }
    private void routes(){
        verify("UINW_SS_DIVERT_ALL_LINE1",SystemPage.CALLS);
        verify("UINW_SS_DIVERT_ALL_LINE2",SystemPage.CALLS);
        verify("UINW_SS_DIVERT_WHEN_BUSY",SystemPage.CALLS);
        verify("UINW_SS_DIVERT_WHEN_NOT_REACHABLE",SystemPage.CALLS);
        verify("UINW_SS_DIVERT_WHEN_NO_REPLY",SystemPage.CALLS);
        verify("UINW_SS_DIVERT_CONDITIONAL",SystemPage.CALLS);
        verify("UINW_SS_DIVERT_CHECK_STATUS_ALL",SystemPage.CALLS);
        verify("UINW_SS_DIVERT_CANCEL_ALL",SystemPage.CALLS);
        verify("UINW_SS_BARRING_ALL_OUTGOING",SystemPage.CALLS);
        verify("UINW_SS_BARRING_OUTGOING_INTERNATIONAL",SystemPage.CALLS);
        verify("UINW_SS_BARRING_OUTGOING_INT_WHEN_ROAMING",SystemPage.CALLS);
        verify("UINW_SS_BARRING_INCOMING",SystemPage.CALLS);
        verify("UINW_SS_BARRING_INCOMING_WHEN_ROAMING",SystemPage.CALLS);
        verify("UINW_SS_BARRING_CANCEL_ALL",SystemPage.CALLS);
        verify("UINW_SS_BARRING_CHANGE_PWD",SystemPage.CALLS);
        verify("UINW_SS_CALL_WAITING",SystemPage.CALLS);
        verify("UINW_SS_CALLER_ID",SystemPage.CALLS);
        verify("AllowedCallers_Id",SystemPage.POLICY);
        verify("MenuItem_USB_Internet_Toggle_ONOFF_ID",SystemPage.TETHER);
        verify("MenuItem_USB_Internet_Account_ID",SystemPage.SIM);
        verify("USB_Mass_Storage",SystemPage.CABLE);
        verify("MenuItem_Bt_Internet",SystemPage.TETHER);
        verify("Settings_Synchronisation",SystemPage.SYNC);
        verify("Settings_DeviceManagement",SystemPage.ADMIN);
        verify("Fota_Discovery_Id",SystemPage.UPDATE);
        verify("UILocks_Cardlock_Id",SystemPage.SECURITY);
        verify("VoiceControl_VoiceDial_Id",SystemPage.VOICE);
        verify("SimApplicationToolkit",SystemPage.TOOLKIT);
        verify("TechMode",SystemPage.STATUS);
        verify("UINW_NET_SYSTEM_MODE_SWITCH",SystemPage.STATUS);
        verify("UINW_NET_NEW_SEARCH",SystemPage.NETWORK);
        verify("UINW_NET_SELECT_NET",SystemPage.NETWORK);
        verify("UINW_NET_SEARCH_MODE",SystemPage.NETWORK);
        verify("UINW_NET_PREFERRED_LIST",SystemPage.NETWORK);
        verify("UINW_PS_CLOSE_CONNECTION",SystemPage.CONNECTION);
        SonyApp app=open("UINW_SS_CALL_WAITING","connections");
        int count=fake.opens;
        frame("waiting");keys(MORE);frame("help");keys(BACK,DOWN,OK);
        check(app.save().getBoolean("report")&&fake.opens==count,"open read-only status");
    }
    private void restoreReport(){
        SonyApp app=stage.activeApp();
        check(fake.reads>0,"worker ran");frame("status");
        int n=fake.opens;Bundle state=app.save();app.pause();app.restore(state);app.resume();
        check(app.save().getBoolean("report")&&n==fake.opens,"resume report");
        keys(BACK);fake.fail=true;
        open("Settings_Synchronisation","connections");frame("sync");
        keys(YES);frame("unavailable");keys(OK);
        check(fake.opens==n+1,"unavailable dismissed without repeat");
        open("USB_Mass_Storage","connections");frame("usb");
        keys(OK);
    }
    private void wireless(){
        frame("denied");fake.fail=false;
        SonyApp app=open("MenuItem_Bt_MyDevices","bluetooth");frame("paired");
        keys(OK);frame("details");check("detail".equals(app.save().getString("page")),"details");
        keys(BACK,MORE);frame("bt-more");keys(DOWN,YES);
        check(devices.launches==1,"explicit settings");
        open("MenuItem_Bt_Connected","bluetooth");keys(DOWN);
        check(app.save().getInt("selected")==0,"filter disconnected");frame("connected");
        open("MenuItem_Bt_Handsfree","bluetooth");frame("handsfree");
        open("MenuItem_Bt_Visibility","bluetooth");frame("visibility");
        app.key(SonyApp.SELECT,0,1);check(devices.launches==1,"ignore repeat");
        keys(YES);check(devices.launches==2,"settings on select");
        devices.state=BluetoothBackend.State.DENIED;app.pause();app.resume();frame("bt-denied");
        devices.state=BluetoothBackend.State.OFF;app.pause();app.resume();frame("bt-off");
    }
    private void answers(){
        android.content.SharedPreferences prefs=stage.getSharedPreferences("sony-answer-v1",0);
        boolean existed=prefs.contains("any-key"),old=prefs.getBoolean("any-key",false);
        try{
            prefs.edit().remove("any-key").apply();
            SonyApp a=open("Settings_AnswerMode_Id","answer");frame("normal");keys(DOWN);
            a.key(SonyApp.SELECT,0,1);check(!SonyAnswerApp.anyKey(stage),"repeat");
            keys(OK);check(SonyAnswerApp.anyKey(stage),"saved any key");
            open("Settings_AnswerMode_Id","answer");frame("any-key");
            keys(UP,BACK);check(SonyAnswerApp.anyKey(stage),"cancelled edit");
            open("VoiceControl_CallerIdPlayBack_Id","answer");frame("caller");keys(BACK);
        }finally{
            if(existed)prefs.edit().putBoolean("any-key",old).apply();
            else prefs.edit().remove("any-key").apply();
        }
    }
    private void light(){
        SonyApp app=open("Menu_FlashLight","light");frame("light");
        app.key(SonyApp.SELECT,0,1);check(lamp.starts==0,"repeat");
        keys(OK);frame("timer");check(lamp.starts==1,"timed");
    }
    private void expired(){
        SonyApp app=stage.activeApp();
        check(lamp.stops==1,"timer expired");keys(DOWN,OK);frame("steady");
        Bundle saved=app.save();app.pause();app.restore(saved);app.resume();
        check(lamp.starts==2&&lamp.stops==2,"restore stays off");
        keys(OK,DOWN,OK);check(lamp.starts==3&&lamp.stops==3,"explicit off");
        lamp.state=LightBackend.State.IN_USE;keys(UP,OK);frame("in-use");keys(BACK);
        check(lamp.stops==3,"do not switch someone else's light off");
    }
    private void run(){
        stage=(NativeLauncherActivity)startActivitySync(new Intent(getTargetContext(),NativeLauncherActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try{
            long end=SystemClock.uptimeMillis()+30000;
            while(stage.originalView==null&&SystemClock.uptimeMillis()<end)SystemClock.sleep(80);
            ui(this::setup);ui(this::resolvePages);ui(this::routes);SystemClock.sleep(220);
            ui(this::restoreReport);SystemClock.sleep(220);
            ui(this::wireless);ui(this::answers);ui(this::light);SystemClock.sleep(400);
            ui(this::expired);waitForIdleSync();
        }finally{ui(()->stage.finish());}
    }
    @Override public void onCreate(Bundle b){super.onCreate(b);start();}
    @Override public void onStart(){
        Bundle result=new Bundle();int code=0;
        try{run();log.append("PASS ").append(checks).append(" connectivity checks\n");}
        catch(Throwable e){code=1;log.append("FAIL ").append(android.util.Log.getStackTraceString(e));}
        result.putString("stream",log.toString());finish(code,result);
    }
}
