package dev.k770.nativeui.messages;

import android.app.Instrumentation;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Bundle;
import android.os.SystemClock;
import dev.k770.nativeui.NativeLauncherActivity;
import dev.k770.nativeui.SonyUi;
import java.io.File;
import java.io.FileOutputStream;
import java.util.HashSet;
import java.util.UUID;
import static dev.k770.nativeui.SonyApp.*;
import static dev.k770.nativeui.messages.MessageTones.*;

/** Disposable emulator. No incoming event, real notification, audio output, permission or role change. */
public final class MessageToneDeviceTest extends Instrumentation {
    private final StringBuilder log=new StringBuilder();
    private NativeLauncherActivity stage;
    private SonyMessagesApp app;
    private SonyUi ui;
    private MessageSettings settings;
    private int checks;

    private void check(boolean ok,String name){if(!ok)throw new AssertionError(name);checks++;}
    private void key(int... codes){
        for(int code:codes)check(app.key(code,0,0),"key "+code);
    }
    private void frame(String name)throws Exception{
        File dir=new File(stage.getFilesDir(),"display-checks");
        check(dir.isDirectory()||dir.mkdirs(),"frames directory");
        Bitmap bitmap=Bitmap.createBitmap(240,320,Bitmap.Config.ARGB_8888);
        try(FileOutputStream file=new FileOutputStream(new File(dir,"tone39-"+name+".png"))){
            Canvas c=new Canvas(bitmap);app.draw(c);ui.chrome.drawStatus(c,false,System.currentTimeMillis());
            check(bitmap.compress(Bitmap.CompressFormat.PNG,100,file),"frame "+name);
        }finally{bitmap.recycle();}
    }

    private void exercise(Context context,SharedPreferences prefs)throws Exception{
        stage.home();
        ui=new SonyUi(stage,stage.originalView.artwork,stage.originalView.chrome,
                ()->{},()->{},(id,args)->{throw new AssertionError("Unexpected launch "+id);});
        app=new SonyMessagesApp(ui,new MessageRepository(context,prefs));
        settings=new MessageSettings(prefs);
        check(app.open("Msg_Sett_MessageAlert",null),"messaging entry");app.resume();
        check(settings.choice()==DEFAULT,"existing channel");frame("start");
        key(SELECT);frame("confirm");app.key(SELECT,0,1);
        check(settings.choice()==DEFAULT,"ignore repeat");
        key(LSK);check(settings.choice()==1,"save first alert");frame("saved");key(BACK);frame("one");
        key(DOWN);frame("focus");key(SELECT);frame("second");key(RSK);
        check(settings.choice()==1,"cancel second");key(SELECT);frame("review");
        Bundle restore=app.save();app.pause();app.restore(restore);app.resume();frame("restore");
        check(app.save().getInt("tone_row")==2&&settings.choice()==1,"no replay");
        key(SELECT);frame("apply");key(SELECT);check(settings.choice()==2,"save second");key(BACK);
        check(app.open("Settings_Sounds_SetMessageAlert_Id",null),"settings entry");
        check(app.save().getInt("tone_row")==2,"same preference");frame("two");
        key(DOWN,DOWN,DOWN,DOWN,DOWN);frame("drops");
        key(SELECT);frame("dropsconfirm");key(LSK);check(settings.choice()==DROPS,"drops");key(BACK);
        key(DOWN,SELECT);frame("silent");key(LSK);
        check(settings.choice()==SILENT&&settings.alerts(),"silent stays visible");key(BACK);
        key(DOWN,DOWN,SELECT);frame("off");key(LSK);check(!settings.alerts(),"off suppresses incoming");
        check(MessageChannels.forPost(context,null,true,settings)==null,"no manager needed when off");
        key(BACK,UP,SELECT);frame("original");key(LSK,BACK);
        check(settings.choice()==DEFAULT&&settings.alerts(),"revert to original");
        app.key(0,'#',0);frame("options");key(SELECT);frame("current");
        log.append("PASS review, cancel, rotation state, both routes, saved selection, silent, Off and original channel\n");
    }
    private void channels(Context context){
        NotificationManager manager=context.getSystemService(NotificationManager.class);
        HashSet<String> ids=new HashSet<>();
        NotificationChannel base=MessageChannels.definition(context,DEFAULT);
        check(base.getId().equals("sony_messages"),"original channel ID");
        for(int i=0;i<=DEFAULT;i++){
            NotificationChannel channel=MessageChannels.definition(context,i);
            check(ids.add(channel.getId()),"distinct ID");
            if(i<SILENT){
                check(MessageChannels.sound(context,i).equals(channel.getSound()),"URI "+i);
                check(channel.getAudioAttributes().getUsage()==android.media.AudioAttributes.USAGE_NOTIFICATION,"usage");
            }else if(i==SILENT)check(channel.getSound()==null&&MessageChannels.quiet(channel),"no sound");
            check(channel.getId().equals(MessageChannels.route(base,channel)),"routing "+i);
        }
        NotificationChannel tone=MessageChannels.definition(context,1);
        NotificationChannel quiet=MessageChannels.definition(context,SILENT);
        check(MessageChannels.BASE.equals(MessageChannels.route(quiet,tone)),"quiet original channel");
        quiet.setImportance(NotificationManager.IMPORTANCE_NONE);
        check(MessageChannels.route(quiet,tone)==null&&MessageChannels.route(base,quiet)==null,"blocked either side");
        // Exercise Android's channel store only under a new disposable ID.
        String id="k770-test-"+UUID.randomUUID();
        NotificationChannel test=new NotificationChannel(id,"Temporary K770 alert test",tone.getImportance());
        test.setSound(tone.getSound(),tone.getAudioAttributes());
        try{
            manager.createNotificationChannel(test);
            NotificationChannel read=manager.getNotificationChannel(id);
            check(read!=null&&tone.getSound().equals(read.getSound()),"Android channel sound readback");
        }finally{manager.deleteNotificationChannel(id);}
        check(manager.getNotificationChannel(id)==null,"removed test channel");
        log.append("PASS bounded channel IDs, silent and blocked routing, temporary Android channel readback and removal\n");
    }
    private void run()throws Exception{
        Context c=getTargetContext();
        check(android.os.Build.HARDWARE.startsWith("ranchu"),"disposable AVD only");
        MessageToneDecode.verify(c,log);
        channels(c);
        String name="tone-fixture-"+UUID.randomUUID();
        SharedPreferences prefs=c.getSharedPreferences(name,0);
        stage=(NativeLauncherActivity)startActivitySync(new Intent(c,NativeLauncherActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        long end=SystemClock.uptimeMillis()+40000;
        while(stage.originalView==null&&SystemClock.uptimeMillis()<end)SystemClock.sleep(60);
        Throwable[] failure={null};
        try{
            runOnMainSync(()->{
                try{exercise(c,prefs);}catch(Throwable e){failure[0]=e;}
                finally{if(app!=null)app.destroy();stage.finish();}
            });
            if(failure[0]!=null)throw new AssertionError(failure[0]);
        }finally{c.deleteSharedPreferences(name);}
    }
    @Override public void onCreate(Bundle b){super.onCreate(b);start();}
    @Override public void onStart(){
        Bundle result=new Bundle();int code=0;
        try{run();log.append("PASS ").append(checks).append(" message alert checks\n");}
        catch(Throwable e){code=1;log.append("FAIL ").append(android.util.Log.getStackTraceString(e));}
        result.putString("stream",log.toString());finish(code,result);
    }
}
