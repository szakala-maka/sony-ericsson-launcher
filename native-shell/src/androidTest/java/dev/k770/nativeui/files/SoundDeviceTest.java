package dev.k770.nativeui.files;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.provider.DocumentsContract;
import android.view.KeyEvent;
import dev.k770.nativeui.NativeLauncherActivity;
import dev.k770.nativeui.SonyUi;
import dev.k770.nativeui.files.FilesTransfer.Info;
import dev.k770.nativeui.media.SonyPlaybackService;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Field;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import static android.view.KeyEvent.*;

/** Real File manager playback in a disposable SAF tree on a muted emulator. */
public final class SoundDeviceTest extends Instrumentation {
    private static final String AUTHORITY="dev.k770.launcher.test.documents";
    private static final Uri TREE=DocumentsContract.buildTreeDocumentUri(AUTHORITY,"root");
    private static final Uri WONDERFUL=Uri.parse("android.resource://dev.k770.launcher/raw/alarm_wonderful");
    private static final int OK=KEYCODE_DPAD_CENTER,PLAY=KEYCODE_SOFT_LEFT,MORE=KEYCODE_SOFT_RIGHT,
            BACK=KEYCODE_BACK,UP=KEYCODE_DPAD_UP,DOWN=KEYCODE_DPAD_DOWN,
            RIGHT=KEYCODE_DPAD_RIGHT,LEFT=KEYCODE_DPAD_LEFT;
    private final StringBuilder log=new StringBuilder();
    private NativeLauncherActivity stage;
    private SonyFilesApp app;
    private FilesSession session;
    private AudioManager audio;
    private SharedPreferences music;
    private volatile boolean queueChanged;
    private int checks;

    private void check(boolean value,String label){
        if(!value)throw new AssertionError(label);
        checks++;
    }
    private void isolated(){
        check(audio.getStreamVolume(AudioManager.STREAM_MUSIC)==0,"mute STREAM_MUSIC first");
        check(!SonyPlaybackService.running(),"music playback service active");
        check(!queueChanged&&!music.contains("queue"),"music queue present or changed");
    }
    private void control(String command){
        Bundle result=getTargetContext().getContentResolver().call(
                Uri.parse("content://"+AUTHORITY+"/fixture-control"),"fixture.control",command,null);
        check(result!=null,"fixture "+command);
    }
    private void wonderful(SafFiles store,String uri)throws Exception{
        try(InputStream in=store.resolver.openInputStream(WONDERFUL);OutputStream out=store.write(uri)){
            byte[] buf=new byte[16384];
            for(int n;(n=in.read(buf))!=-1;)out.write(buf,0,n);
        }
    }
    private void fixture(SafFiles store)throws Exception{
        String root=DocumentsContract.buildDocumentUriUsingTree(TREE,"root").toString();
        String folder=store.create(root,LocalFiles.DIRECTORY,"Sounds");
        wonderful(store,store.create(folder,"audio/mp4","Wonderful alarm.m4a"));
        try(OutputStream out=store.write(store.create(folder,"text/plain","Notes.txt"))){
            out.write("Skip this document".getBytes("UTF-8"));
        }
        String second=store.create(folder,"audio/mp4","Wonderful encore.m4a");
        wonderful(store,second);
        String broken=store.create(folder,"audio/mp4","Recording.m4a");
        try(OutputStream out=store.write(broken)){out.write(new byte[]{1,2,3,4});}
        Info directory=store.info(folder);
        List<Info> rows=store.children(folder);
        check(rows.size()==4&&"Wonderful alarm.m4a".equals(rows.get(0).name)
                &&"Notes.txt".equals(rows.get(1).name)&&second.equals(rows.get(2).uri)
                &&broken.equals(rows.get(3).uri),"fixture listing order");
        stage=(NativeLauncherActivity)startActivitySync(new Intent(getTargetContext(),NativeLauncherActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        long limit=SystemClock.elapsedRealtime()+45000;
        while(!ui(()->stage.originalView!=null&&stage.hasWindowFocus())){
            if(SystemClock.elapsedRealtime()>=limit)throw new AssertionError("launcher readiness timeout");
            SystemClock.sleep(75);
        }
        ui(()->{
            stage.home();
            SonyUi sony=new SonyUi(stage,stage.originalView.artwork,stage.originalView.chrome,
                    stage.originalView::invalidate,()->{throw new AssertionError("unexpected exit");},
                    (id,args)->{throw new AssertionError("unexpected route "+id);});
            session=FilesSession.obtain(stage,null);
            session.ready=session.started=session.writable=true;
            session.tree=TREE.toString();session.path.add(root);session.path.add(folder);
            session.title=directory.name;session.folder=directory;session.entries.addAll(rows);
            session.pictures=new PictureBrowser(session.entries,session.title);
            app=new SonyFilesApp(sony);app.restore(session.save());
            Field active=NativeLauncherActivity.class.getDeclaredField("activeApp");
            active.setAccessible(true);active.set(stage,app);
            check(app.open("FileManager",null),"File manager route");
            return null;
        });
        browse(0);frame("list");
        controls();

        keys(DOWN);browse(3);keys(OK);failure(3);frame("corrupt");
        keys(BACK);browse(3);
        // Refuse the changed row until the provider returns a fresh snapshot.
        wonderful(store,broken);
        keys(PLAY);failure(3);keys(BACK);browse(3);
        Info repaired=store.info(broken);
        ui(()->{session.entries.set(3,repaired);return null;});
        keys(PLAY);playing(3,250);keys(BACK);browse(3);
        keys(UP);browse(2);
        check(store.delete(second),"delete listed sound");
        keys(OK);failure(2);frame("deleted");keys(BACK);browse(2);
        keys(UP,UP);browse(0);
        keys(PLAY);playing(0,250);
        ui(()->{app.interruptSound();return null;});browse(0);
        keys(OK);playing(0,250);
        keys(KEYCODE_ENDCALL);
        check(ui(()->stage.activeApp()==null&&app.sound==null),"End returns Home and stops file audio");
        ui(()->{
            Field active=NativeLauncherActivity.class.getDeclaredField("activeApp");
            active.setAccessible(true);active.set(stage,app);
            check(app.open("FileManager",null),"return after End");
            return null;
        });
        keys(OK);playing(0,250);
        ui(()->{app.pause();return null;});browse(0);
    }

    // FutureTask captures exceptions and assertion failures before they escape the main looper.
    private <T> T ui(Callable<T> work)throws Exception{
        FutureTask<T> task=new FutureTask<>(work);
        runOnMainSync(task);
        return task.get();
    }
    private void dispatch(int code){
        stage.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,code));
        stage.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP,code));
    }
    private void keys(int... codes)throws Exception{
        isolated();
        ui(()->{for(int code:codes)dispatch(code);return null;});
    }
    private int selected(){return app.save().getInt("selected",-1);}
    private void browse(int row)throws Exception{
        check(ui(()->stage.activeApp()==app&&app.sound==null&&selected()==row
                &&"browse".equals(app.save().getString("mode"))),"expected browser at row "+row);
        isolated();
    }
    private interface Condition {boolean matches(SoundPanel panel);}
    private int await(int row,String label,Condition condition)throws Exception{
        long limit=SystemClock.elapsedRealtime()+25000;
        do{
            int position=ui(()->{
                SoundPanel panel=app.sound;
                if(panel==null||panel.loading()||selected()!=row||!condition.matches(panel))return -1;
                return panel.failed()?0:panel.position();
            });
            if(position>=0){
                isolated();
                log.append("PASS ").append(label).append(" row ").append(row)
                        .append(" at ").append(position).append(" ms\n");
                checks++;
                return position;
            }
            SystemClock.sleep(50);
        }while(SystemClock.elapsedRealtime()<limit);
        throw new AssertionError(label+" timeout at row "+row+ui(()->{
            SoundPanel p=app.sound;
            return " selected="+selected()+(p==null?" closed":" loading="+p.loading()+" failed="+p.failed()
                    +" playing="+p.playing()+" position="+p.position()+" duration="+p.duration());
        }));
    }
    private void playing(int row,int minimum)throws Exception{
        await(row,"playing",p->!p.failed()&&p.playing()&&p.duration()>5000&&p.position()>=minimum);
    }
    private void failure(int row)throws Exception{
        await(row,"unavailable sound",p->p.failed()&&!p.playing());
    }
    private int pausedAt(int target)throws Exception{
        return await(0,"paused near "+target,p->!p.failed()&&!p.playing()&&p.duration()>5000
                &&Math.abs(p.position()-target)<400);
    }
    private static SoundEngine readEngine(SoundPanel panel){
        try{
            Field field=SoundPanel.class.getDeclaredField("engine");field.setAccessible(true);
            return (SoundEngine)field.get(panel);
        }catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
    private SoundEngine engine()throws Exception{return ui(()->readEngine(app.sound));}
    private void finishTrack()throws Exception{
        // Exercise real completion without waiting through the full track.
        ui(()->{SoundPanel p=app.sound;readEngine(p).seek(p.duration()-p.position()-1000);return null;});
    }
    private void controls()throws Exception{
        keys(OK);playing(0,500);frame("playing");
        keys(OK);
        int paused=await(0,"paused",p->!p.failed()&&!p.playing()&&p.position()>=400);
        frame("paused");
        SystemClock.sleep(500);
        check(Math.abs(pausedAt(paused)-paused)<100,"paused clock stable");
        keys(UP);int forward=pausedAt(paused+5000);frame("seek");
        keys(DOWN);int back=pausedAt(forward-5000);
        keys(OK);playing(0,back+300);
        keys(RIGHT);playing(2,250);frame("next");
        keys(LEFT);playing(0,250);
        keys(RIGHT);playing(2,250);
        keys(MORE);frame("more");keys(BACK);playing(2,250);
        keys(MORE,DOWN,DOWN,DOWN,OK);
        check(ui(()->"sound-info".equals(app.save().getString("mode"))
                &&app.save().getString("result_body","").contains("00:16")),"sound information duration");
        frame("information");keys(PLAY);browse(2);frame("return");
        keys(PLAY);playing(2,250);
        keys(MORE,DOWN,OK);playing(0,250);frame("all");
        finishTrack();
        playing(2,250);
        keys(MORE,DOWN,OK);browse(2);
        keys(PLAY);playing(2,250);
        keys(MORE,DOWN,DOWN,OK);frame("loop");
        SoundEngine first=engine();
        finishTrack();
        await(2,"restarted loop",p->!p.failed()&&p.playing()&&p.position()>=250&&readEngine(p)!=first);
        keys(BACK);browse(2);

        // Cancel before the main thread gets a chance to deliver preparation callbacks.
        isolated();
        ui(()->{
            dispatch(PLAY);check(app.sound!=null,"softkey opened sound");
            dispatch(BACK);check(app.sound==null,"Back cancelled open");
            return null;
        });
        SystemClock.sleep(750);browse(2);
    }
    private void frame(String name)throws Exception{
        File dir=new File(stage.getFilesDir(),"display-checks");
        check(dir.isDirectory()||dir.mkdirs(),"frame directory");
        File output=new File(dir,"sound43-"+name+".png");
        Bitmap frame=ui(()->stage.originalView.copyNativeFrame());
        try(FileOutputStream file=new FileOutputStream(output)){
            check(ui(()->stage.originalView.renderError())==null,"render "+name);
            check(frame.getWidth()==240&&frame.getHeight()==320,"native dimensions");
            check(frame.compress(Bitmap.CompressFormat.PNG,100,file),"export "+name);
            log.append("display-checks/").append(output.getName()).append('\n');
        }finally{frame.recycle();}
    }
    private void run()throws Exception{
        check(Build.HARDWARE.startsWith("ranchu"),"dedicated emulator required");
        Context context=getTargetContext();
        audio=context.getSystemService(AudioManager.class);
        music=context.getSharedPreferences("sony-native-music-v1",Context.MODE_PRIVATE);
        isolated();
        SharedPreferences.OnSharedPreferenceChangeListener listener=(prefs,key)->{
            if("queue".equals(key))queueChanged=true;
        };
        music.registerOnSharedPreferenceChangeListener(listener);
        try{
            control("reset");
            fixture(new SafFiles(context.getContentResolver()));
        }finally{
            try{
                if(stage!=null){
                    ui(()->{
                        try{stage.home();}
                        finally{
                            try{if(app!=null)app.destroy();else if(session!=null)session.release(false);}
                            finally{stage.finish();}
                        }
                        return null;
                    });
                    waitForIdleSync();
                }
            }finally{
                music.unregisterOnSharedPreferenceChangeListener(listener);
                control("cleanup");
            }
        }
        isolated();
    }
    @Override public void onCreate(Bundle b){super.onCreate(b);start();}
    @Override public void onStart(){
        Bundle result=new Bundle();int code=0;
        try{run();log.append("PASS ").append(checks).append(" file sound checks\n");}
        catch(Throwable e){code=1;log.append("FAIL ").append(android.util.Log.getStackTraceString(e));}
        result.putString("stream",log.toString());finish(code,result);
    }
}
