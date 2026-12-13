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


/** Physical key routing in the real launcher with a simulated role and contacts and a private store. No calls or audio I/O. */
public final class AcceptDeviceTest extends Instrumentation {
    private static final int UP=KEYCODE_DPAD_UP,DOWN=KEYCODE_DPAD_DOWN,LEFT=KEYCODE_DPAD_LEFT,
            RIGHT=KEYCODE_DPAD_RIGHT,OK=KEYCODE_DPAD_CENTER,YES=KEYCODE_SOFT_LEFT,
            NO=KEYCODE_SOFT_RIGHT,BACK=KEYCODE_BACK;
    private NativeLauncherActivity stage;
    private SonyPhoneApp app;
    private static final String ID="AllowedCallers_Id";
    private AcceptPanel panel;
    private AcceptStore store;
    private File directory;
    private boolean held,permission=true;
    private int checks,requests;
    private final StringBuilder log=new StringBuilder();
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
        try(FileOutputStream file=new FileOutputStream(new File(dir,"accept37-"+name+".png"))){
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
        AcceptPanel.Access access=new AcceptPanel.Access(stage){
            boolean held(){return held;}
            boolean request(){requests++;return true;}
            boolean contacts(){return permission;}
            String name(String number){return number.equals("5550100")?"A":"";}
            String country(){return "US";}
        };
        panel=new AcceptPanel(ui,store,access,rows->rows.add(7,8,"A","5550100"));
        VoiceFixture voice=new VoiceFixture();
        app=new SonyPhoneApp(ui,null,voice,voice,null,new VideoPanel(ui,new VideoPanel.Android(stage),null),
                new CommandStore(directory),new CommandMic(stage),new CommandPanel.Access(stage){
                    boolean shortcut(){return false;}
                },null,panel);
        int index=0;
        while(!"phone".equals(apps.get(index).appId()))index++;
        apps.set(index,app).destroy();
    }
    private void until(String wanted){
        long end=SystemClock.uptimeMillis()+9000;
        String[] now={""};
        do{
            ui(()->now[0]=field(panel,"page").toString());
            if(now[0].equals(wanted))return;
            SystemClock.sleep(35);
        }while(SystemClock.uptimeMillis()<end);
        throw new AssertionError(wanted+" got "+now[0]+" at "+log);
    }
    private void paint()throws Exception{
        Bitmap frame=stage.originalView.copyNativeFrame();
        check(stage.originalView.renderError()==null,"render "+stage.originalView.renderError());
        frame.recycle();
    }
    private void press(int... codes){
        ui(()->{for(int key:codes){paint();keys(key);}});
    }
    private void shot(String name){ui(()->frame(name));}
    private void focus(String id){
        ui(()->{
            stage.home();
            for(dev.k770.nativeui.NativeNavigation.ProfileDecision d:stage.navigation().profileDecisions()){
                if(id.equals(d.entryId)&&d.included&&stage.navigation().focusEntry(d.entryPath))return;
            }
            throw new AssertionError(id);
        });
    }
    private void open(){
        ui(()->{
            stage.openSonyApp(ID,new Bundle());
            check(stage.activeApp()==app&&stage.hasWindowFocus(),"not phone");
        });
        until("MODES");
    }
    private void number(int last){
        press(KEYCODE_5,KEYCODE_5,KEYCODE_5,KEYCODE_NUMPAD_0,KEYCODE_1,KEYCODE_0,KEYCODE_0+last);
    }
    private void status(int mode,int size){
        AcceptStore.Snapshot s=store.read();
        check(!s.damaged&&s.mode==mode&&s.numbers.size()==size,"store "+mode+" / "+size);
    }
    private void navigation(){
        log.append("nested ");
        focus("VoiceControl_VoiceDial_Id");
        shot("voice");
        long timeout=SystemClock.uptimeMillis()+6000;
        boolean[] empty={false};
        do{ui(()->empty[0]=app.voiceEmpty());if(!empty[0])SystemClock.sleep(30);}
        while(!empty[0]&&SystemClock.uptimeMillis()<timeout);
        check(empty[0],"empty voice list");
        shot("voice");
        for(int i=0;i<4;i++){
            press(i==0?RIGHT:NO);
            ui(()->check(!stage.helpText().trim().isEmpty(),"empty voice help"));
            shot("voice-help"+i);
            if(i==3){
                for(int n=0;n<18;n++)press(DOWN);
                int[] offset={0};ui(()->offset[0]=stage.helpScroll());check(offset[0]>0,"long help");
                press(UP);ui(()->check(stage.helpScroll()==offset[0]-1,"help scroll bound"));
            }
            press(BACK,DOWN);
        }
        press(OK,NO);
        ui(()->check(stage.activeApp()==null&&stage.helpText().isEmpty()&&stage.navigation().selectedIndex()==4,"empty delete"));
        focus("UINW_SS_CALL_WAITING");
        press(NO);
        ui(()->check(!stage.helpText().isEmpty(),"call waiting help"));
        shot("waiting");press(BACK,DOWN);shot("manage");press(NO);
        ui(()->check(stage.navigation().entries().size()==4&&stage.navigation().selectedIndex()==1&&stage.helpText().isEmpty(),"manage focus"));
        press(OK);until("MODES");shot("root");
    }
    private void list(){
        log.append("list ");
        press(DOWN);shot("edit");press(OK);until("EMPTY");shot("empty");
        until("LIST");shot("new");press(OK);shot("add");press(OK);
        long limit=SystemClock.uptimeMillis()+6000;
        boolean[] ready={false};
        do{
            ui(()->ready[0]=field(field(panel,"contacts"),"page").toString().equals("CONTACTS"));
            if(!ready[0])SystemClock.sleep(40);
        }while(!ready[0]&&SystemClock.uptimeMillis()<limit);
        check(ready[0],"contact lookup");shot("contacts");press(OK);until("SAVE");shot("save");status(0,0);
        press(YES);until("LIST");status(0,1);
        limit=SystemClock.uptimeMillis()+6000;
        do{
            ui(()->ready[0]=((String[])field(panel,"names"))[0].equals("A"));
            if(!ready[0])SystemClock.sleep(40);
        }while(!ready[0]&&SystemClock.uptimeMillis()<limit);
        check(ready[0],"resolved name");shot("added");
        press(DOWN);shot("selected");press(NO);until("INFO");shot("detail");press(BACK,YES);until("DELETE");shot("delete");
        press(NO);status(0,1);
        ui(()->{permission=false;app.pause();app.resume();});
        shot("denied");
        ui(()->check(((String[])field(panel,"names"))[0].equals("5550100"),"name revoke"));
        press(UP);number(0);press(OK);until("INFO");status(0,1);press(BACK,BACK,BACK);
        until("LIST");press(OK,DOWN,OK);until("NUMBER");number(1);shot("number");
        press(OK);until("SAVE");press(OK);until("LIST");status(0,2);
        press(BACK,OK);until("ACCESS");shot("access");check(requests==0,"premature request");
        press(OK);until("MODES");check(requests==1,"request");status(0,2);
        ui(()->{app.pause();held=true;app.resume();});
        status(0,2);press(OK);until("CONFIRM");shot("confirm");press(OK);status(0,2);
        press(OK);ui(()->app.interruptForeground());until("MODES");status(0,2);
        press(OK,YES);until("CLOSED");waitForIdleSync();status(1,2);
        shot("back");open();shot("enabled");
    }
    private void filtering(){
        log.append("filter ");
        AcceptStore.Snapshot s=store.read();
        check(!AcceptCallService.silence(s,"555-0100","US"),"saved");
        check(AcceptCallService.silence(s,"5550199","US"),"other");
        check(!AcceptCallService.silence(s,"112","US"),"short");
        press(UP,RIGHT);until("MORE");shot("more");press(DOWN,OK);until("TEST");number(9);press(OK);
        until("INFO");shot("test");
        ui(()->check(((String)field(panel,"message")).contains("Silence"),"test result"));
        press(BACK,BACK,BACK,UP,OK);until("CONFIRM");press(UP,OK);until("CLOSED");waitForIdleSync();
        status(2,2);
        check(AcceptCallService.silence(store.read(),"5550100","US"),"none");
        ui(()->held=false);open();shot("lost");check(!panel.screening(),"lost role");
        press(DOWN,OK);until("CLOSED");waitForIdleSync();status(0,2);
        ui(()->held=true);open();press(DOWN,OK,YES);until("CLOSED");waitForIdleSync();
        open();press(RIGHT,DOWN,OK,UP,OK);until("LIST");status(1,1);
        press(DOWN,YES);shot("last");press(YES);until("LIST");status(0,0);
        press(BACK,UP,NO,DOWN,DOWN,DOWN,DOWN,OK);until("INFO");press(BACK,BACK);
        ui(()->{
            Bundle state=app.save();
            check(state.size()==1,"private state");app.restore(state);
        });
        until("MODES");check(requests==1,"extra request");
        press(DOWN,NO);number(3);press(OK,YES);until("LIST");status(0,1);
        press(BACK,UP,NO,DOWN,DOWN,DOWN,DOWN,OK);until("CLEAR_LIST");press(NO);status(0,1);
        press(OK,YES);until("MODES");status(0,0);
        ui(()->{stage.home();check(stage.activeApp()==null,"home");});
    }
    private void run()throws Exception{
        directory=java.nio.file.Files.createTempDirectory(getTargetContext().getCacheDir().toPath(),"accept-").toFile();
        store=new AcceptStore(directory);
        android.content.pm.ServiceInfo service=getTargetContext().getPackageManager().getServiceInfo(
                new android.content.ComponentName(getTargetContext(),AcceptCallService.class),0);
        check(service.exported&&service.enabled&&"android.permission.BIND_SCREENING_SERVICE".equals(service.permission),"service");
        stage=(NativeLauncherActivity)startActivitySync(new Intent(getTargetContext(),NativeLauncherActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try{
            long until=SystemClock.uptimeMillis()+40000;
            while((stage.originalView==null||!stage.hasWindowFocus())&&SystemClock.uptimeMillis()<until)SystemClock.sleep(80);
            ui(this::setup);navigation();list();filtering();log.append("\n");
        }finally{
            ui(()->stage.finish());
            File[] files=directory.listFiles();
            if(files!=null)for(File file:files)if(file.isFile())file.delete();
            directory.delete();
        }
    }
    @Override public void onCreate(Bundle b){super.onCreate(b);start();}
    @Override public void onStart(){
        Bundle result=new Bundle();int code=0;
        try{run();log.append("PASS ").append(checks).append(" accepted caller checks\n");}
        catch(Throwable e){code=1;log.insert(0,"FAIL ").append(android.util.Log.getStackTraceString(e));}
        result.putString("stream",log.toString());finish(code,result);
    }
}
