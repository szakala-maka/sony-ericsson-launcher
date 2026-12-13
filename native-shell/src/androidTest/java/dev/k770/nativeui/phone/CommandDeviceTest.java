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


/** Physical key routing in the real launcher with synthetic speech and a private store. No calls or audio I/O. */
public final class CommandDeviceTest extends Instrumentation {
    private static final int UP=KEYCODE_DPAD_UP,DOWN=KEYCODE_DPAD_DOWN,LEFT=KEYCODE_DPAD_LEFT,
            RIGHT=KEYCODE_DPAD_RIGHT,OK=KEYCODE_DPAD_CENTER,YES=KEYCODE_SOFT_LEFT,
            NO=KEYCODE_SOFT_RIGHT,BACK=KEYCODE_BACK;
    private NativeLauncherActivity stage;
    private SonyPhoneApp app;
    private static final String DIAL="VoiceControl_VoiceDial_Id",ANSWER="VoiceControl_AnswerCalls_Id",
            MAGIC="VoiceControl_MagicWord_Id",ERASE="VoiceControl_EraseAll_Id";
    private CommandPanel panel;
    private CommandStore store;
    private File directory;
    private Mic mic;
    private final VoiceFixture voice=new VoiceFixture();
    private final StringBuilder log=new StringBuilder();
    private int checks,starts,permissions;
    private boolean granted,shortcut;
    private final short[][] sounds=new short[8][];
    private final class Mic extends CommandMic {
        Listener current;
        Mic(){super(stage);}
        @Override void start(Listener listener){
            check(current==null&&granted,"mic overlap or denied");current=listener;starts++;
            listener.level(1150,17200);
        }
        @Override void cancel(){current=null;}
        @Override void finish(){check(current!=null,"stop outside capture");}
        void emit(short[] buffer){
            check(current!=null,"no active mic");
            Listener target=current;current=null;target.done(buffer);
        }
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
        try(FileOutputStream file=new FileOutputStream(new File(dir,"command36-"+name+".png"))){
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
        mic=new Mic();
        CommandPanel.Access access=new CommandPanel.Access(stage){
            boolean granted(){return granted;}
            void request(){permissions++;}
            boolean shortcut(){return shortcut;}
            void shortcut(boolean on){shortcut=on;}
        };
        app=new SonyPhoneApp(ui,null,voice,voice,null,new VideoPanel(ui,new VideoPanel.Android(stage),null),
                store,mic,access,rows->rows.add(7,8,"Ada","5550100"));
        panel=(CommandPanel)field(app,"commands");
        Field owner=VoiceFixture.class.getDeclaredField("app");
        owner.setAccessible(true);owner.set(voice,app);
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
    private void open(String id){
        ui(()->{
            stage.openSonyApp(id,new Bundle());
            check(stage.activeApp()==app&&stage.hasWindowFocus(),"not phone");
        });
        until(id.equals(ERASE)?"ERASE":id.equals("VoiceShortcut")?"READY":"HOME");
    }
    private void speak(int index,boolean repeat,String expected){
        short[] pcm=sounds[index*2+(repeat?1:0)].clone();
        ui(()->mic.emit(pcm));
        until(expected);
        check(Arrays.equals(pcm,new short[pcm.length]),"transient audio cleared");
    }
    private void enroll(int word,String id){
        until("ITEM");press(OK);until("READY");shot(id+"-ready");
        press(OK);until("LISTEN");shot(id+"-listen");
        press(OK);speak(word,false,"READY");shot(id+"-repeat");
        press(OK);speak(word,true,"SAVE");shot(id+"-save");
        press(OK);until("ITEM");
        check(store.read().tags.size()==word+1,"stored "+id);
    }
    private void dial(){
        log.append("dial ");
        open(DIAL);shot("dial");press(OK);until("INFO");press(BACK,DOWN,OK);
        long limit=SystemClock.uptimeMillis()+6000;
        boolean[] ready={false};
        do{
            ui(()->ready[0]=field(field(panel,"contacts"),"page").toString().equals("CONTACTS"));
            if(!ready[0])SystemClock.sleep(40);
        }while(!ready[0]&&SystemClock.uptimeMillis()<limit);
        check(ready[0],"synthetic contacts");shot("contacts");press(OK);until("ITEM");
        ui(()->check(field(panel,"key").equals("5550100"),"contact number"));
        press(BACK,DOWN,OK);
        until("NUMBER");press(KEYCODE_5,KEYCODE_5,KEYCODE_5,KEYCODE_NUMPAD_0,KEYCODE_1,KEYCODE_0,KEYCODE_0);
        shot("number");press(OK,OK);until("READY");shot("allow");
        press(OK);check(permissions==1&&starts==0,"permission boundary");
        ui(()->{granted=true;app.pause();app.resume();check(starts==0,"permission started capture");});
        press(OK);until("LISTEN");
        ui(()->{
            CommandMic.Listener late=mic.current;
            stage.onWindowFocusChanged(false);check(mic.current==null,"focus cancellation");
            late.done(sounds[0].clone());stage.onWindowFocusChanged(true);
        });
        until("READY");press(OK);ui(()->mic.emit(new short[12000]));until("INFO");shot("silence");
        press(BACK,OK);speak(0,false,"READY");press(OK);speak(1,false,"INFO");
        check(store.read().tags.isEmpty(),"mismatch saved");
        press(BACK,BACK);enroll(0,"name");
        press(DOWN,OK,OK);speak(0,true,"INFO");shot("test");
        press(BACK,BACK,DOWN,OK);until("TAGS");shot("names");
        press(OK,DOWN,DOWN,OK);until("DELETE");shot("delete");press(OK);
        check(store.read().tags.size()==1,"default delete");
        press(BACK,BACK,DOWN,OK);check(shortcut,"volume switch");
        ui(()->{
            stage.home();
            long now=SystemClock.uptimeMillis();
            stage.dispatchKeyEvent(new KeyEvent(now,now,ACTION_DOWN,KEYCODE_VOLUME_UP,0));
            stage.dispatchKeyEvent(new KeyEvent(now,now+960,ACTION_UP,KEYCODE_VOLUME_UP,0));
            check(stage.activeApp()==app&&mic.current==null,"opt-in hold only opens prompt");
        });
        until("READY");shot("quick");press(OK);
        ui(()->{app.pause();app.resume();check(mic.current==null,"pause");});
        press(OK);speak(0,true,"RESULT");shot("result");
        ui(()->check(app.save().size()==1,"number persisted"));press(OK);until("CLOSED");shot("prefill");
        ui(()->check(((dev.k770.nativeui.SonyEditor)field(app,"dial")).text.equals("5550100")&&voice.count==0,"prefill only"));
    }
    private void answering(){
        log.append("answer ");
        open(ANSWER);shot("answer");press(DOWN,DOWN,OK);until("INFO");
        check(!store.read().answer,"enabled without commands");
        press(BACK,UP,UP,OK);enroll(1,"answer");press(BACK,DOWN,OK);enroll(2,"busy");
        press(BACK,DOWN,OK);until("HOME");check(store.read().answer,"enable");shot("enabled");
        ui(()->{
            voice.show(android.telecom.Call.STATE_RINGING,false,false,false);keys(KEYCODE_DEL);
            check(!panel.visible(),"no headset");
            voice.headset=true;voice.show(android.telecom.Call.STATE_RINGING,false,false,false);
        });
        shot("ring");press(KEYCODE_DEL);until("READY");press(OK);
        ui(()->{
            CommandMic.Listener late=mic.current;
            voice.show(android.telecom.Call.STATE_RINGING,false,false,true);
            check(mic.current==null,"stale microphone");
            late.done(sounds[2].clone());
            check(voice.count==0&&!panel.visible(),"different caller");
            voice.show(android.telecom.Call.STATE_RINGING,false,false,false);
        });
        press(KEYCODE_DEL);until("READY");press(OK);speak(2,true,"RESULT");shot("reject");press(OK);
        check(voice.count==0,"default No");
        press(KEYCODE_DEL);until("READY");press(OK);speak(1,true,"RESULT");shot("accept");
        check(voice.count==0,"answer without confirmation");press(YES);
        check(voice.count==1&&voice.action.equals("ANSWER"),"answer");
        press(KEYCODE_DEL);until("READY");press(OK);speak(2,true,"RESULT");press(UP,OK);
        check(voice.count==2&&voice.action.equals("END"),"busy");
        ui(()->{voice.show(-1,false,false,false);keys(OK);});
        waitForIdleSync();
    }
    private void magic(){
        log.append("magic ");
        open(MAGIC);shot("magic");press(OK);enroll(3,"wake");
        press(BACK,DOWN,OK);until("HOME");check(store.read().magic,"magic enabled");
        open(DIAL);press(OK);until("READY");shot("wake");
        int before=starts;
        press(OK);speak(0,true,"INFO");check(starts==before+1,"false wake");
        press(BACK,OK);speak(3,true,"LISTEN");shot("next");speak(0,true,"RESULT");
        check(starts==before+3,"two phase");press(BACK);
        open(ERASE);shot("erase");press(NO);waitForIdleSync();
        check(store.read().tags.size()==4,"cancel erase");
        open(ERASE);press(YES);until("CLOSED");waitForIdleSync();
        CommandStore.Snapshot clean=store.read();
        check(clean.tags.isEmpty()&&!clean.answer&&!clean.magic&&!shortcut,"erase all");
        check(voice.count==2&&mic.current==null&&voice.sent==0,"no additional phone actions");
    }
    private void run()throws Exception{
        directory=java.nio.file.Files.createTempDirectory(getTargetContext().getCacheDir().toPath(),"commands-").toFile();
        store=new CommandStore(directory);
        for(int i=0;i<sounds.length;i++)sounds[i]=VoicePrintTest.synthetic(i/2,i%2==1);
        stage=(NativeLauncherActivity)startActivitySync(new Intent(getTargetContext(),NativeLauncherActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try{
            long until=SystemClock.uptimeMillis()+40000;
            while((stage.originalView==null||!stage.hasWindowFocus())&&SystemClock.uptimeMillis()<until)SystemClock.sleep(80);
            ui(this::setup);dial();answering();magic();log.append("\n");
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
        try{run();log.append("PASS ").append(checks).append(" voice control checks\n");}
        catch(Throwable e){code=1;log.insert(0,"FAIL ").append(android.util.Log.getStackTraceString(e));}
        result.putString("stream",log.toString());finish(code,result);
    }
}
