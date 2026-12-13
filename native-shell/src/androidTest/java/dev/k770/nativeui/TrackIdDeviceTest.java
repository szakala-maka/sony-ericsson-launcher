package dev.k770.nativeui;

import android.app.Instrumentation;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.KeyEvent;
import dev.k770.nativeui.media.*;
import android.content.Context;
import android.content.SharedPreferences;
import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import static android.view.KeyEvent.*;

/** Isolated emulator. Use private settings and allow-listed bundled music. No playback or recording. */
public final class TrackIdDeviceTest extends Instrumentation {
    private static final int UP=KEYCODE_DPAD_UP,DOWN=KEYCODE_DPAD_DOWN,LEFT=KEYCODE_DPAD_LEFT,
            RIGHT=KEYCODE_DPAD_RIGHT,OK=KEYCODE_DPAD_CENTER,YES=KEYCODE_SOFT_LEFT,
            MORE=KEYCODE_SOFT_RIGHT,BACK=KEYCODE_BACK;
    private NativeLauncherActivity stage;
    private NativeLauncherView view;
    private Fixture fixture;
    private SonyMediaApp app;
    private int checks,exits;
    private boolean continuous;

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
        try(FileOutputStream out=new FileOutputStream(new File(dir,"tid42-"+name+".png"))){
            check(view.renderError()==null,name+" "+view.renderError());
            check(b.compress(Bitmap.CompressFormat.PNG,100,out),"encode "+name);
        }catch(Exception e){throw new AssertionError(e);}
        finally{b.recycle();}
    }
    private static final class Fixture extends android.app.Activity {
        final String prefix="tid-"+java.util.UUID.randomUUID()+"-";
        final java.util.Set<String> names=new java.util.HashSet<>();
        final File dir;
        boolean access=true;
        int plays,request;
        Intent picker;
        Fixture(Context base){
            attachBaseContext(base);dir=new File(base.getCacheDir(),prefix);
            if(!dir.mkdir())throw new AssertionError("test folder");
        }
        @Override public File getNoBackupFilesDir(){return dir;}
        @Override public Context getApplicationContext(){return this;}
        @Override public SharedPreferences getSharedPreferences(String name,int mode){
            names.add(prefix+name);return getBaseContext().getSharedPreferences(prefix+name,mode);
        }
        @Override public SharedPreferences getPreferences(int mode){return getSharedPreferences("activity",mode);}
        @Override public int checkSelfPermission(String perm){
            return access&&(perm.equals("android.permission.READ_MEDIA_AUDIO")||perm.equals("android.permission.RECORD_AUDIO")
                    ||perm.equals("android.permission.READ_EXTERNAL_STORAGE"))?0:-1;
        }
        @Override public boolean bindService(Intent intent,android.content.ServiceConnection connection,int flags){
            if((flags&Context.BIND_AUTO_CREATE)!=0)plays++;
            return false;
        }
        @Override public void startActivityForResult(Intent i,int code){picker=i;request=code;}
        void clean(){
            for(String name:names)getBaseContext().deleteSharedPreferences(name);
            File[] files=dir.listFiles();
            if(files!=null)for(File file:files)if(!file.delete())throw new AssertionError("temp file");
            if(!dir.delete())throw new AssertionError("temp folder");
        }
    }
    private final TrackIdFixture fake=new TrackIdFixture();
    private Object panel;
    private static Object field(Object owner,String name){
        try{
            Field f=owner.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(owner);
        }catch(Exception e){throw new AssertionError(e);}
    }
    private String current(){return String.valueOf(field(panel,"page"));}
    private void state(String name){check(name.equals(current()),"expected "+name+" got "+current()+" "+field(panel,"message"));}
    // Wait for redraw requests instead of waking the UI thread throughout a decode.
    private final java.util.concurrent.Semaphore redraws=new java.util.concurrent.Semaphore(0);
    private void await(String name){
        long end=SystemClock.uptimeMillis()+20000;
        boolean[] ready={false};
        do{
            redraws.drainPermits();
            ui(()->ready[0]=!current().equals("BUSY"));
            if(ready[0])break;
            try{
                if(!redraws.tryAcquire(Math.max(0,end-SystemClock.uptimeMillis()),
                        java.util.concurrent.TimeUnit.MILLISECONDS))break;
            }catch(InterruptedException stopped){
                Thread.currentThread().interrupt();
                throw new AssertionError(stopped);
            }
        }while(SystemClock.uptimeMillis()<end);
        ui(()->state(name));
    }
    private void setup(){
        stage.home();view=stage.originalView;view.freezeComparison(1748868000000L,0);
        // The LCD clock and animations are frozen. Avoid uploading the identical
        // frame 20 times/sec while the software codec is running. Every state
        // change still invalidates the view and all frame assertions still draw.
        if(!continuous)view.stop();
        fake.timings.append("continuous=").append(continuous).append(" ");
        fixture=new Fixture(stage);
        SonyUi ui=new SonyUi(fixture,view.artwork,view.chrome,()->{view.invalidate();redraws.release();},()->exits++,
            (id,b)->{throw new AssertionError("unexpected route "+id);});
        ui.motion=view.motion;
        app=fake.create(ui);panel=field(app,"trackId");
        try{
            Field f=NativeLauncherActivity.class.getDeclaredField("activeApp");
            f.setAccessible(true);f.set(stage,app);
        }catch(Exception e){throw new AssertionError(e);}
        check(app.open("MusicRecognition",null),"original entry");
        app.resume();state("HOME");frame("home");
        check(fake.loads==0&&fake.starts==0&&fixture.plays==0,"passive home");
        keys(MORE);state("INFO");frame("help");keys(BACK,DOWN);frame("options");
        keys(DOWN,DOWN,DOWN,OK);state("BUSY");
    }
    private void build(){
        await("RESULT");
        ui(()->{
            frame("example");check("Example".equals(field(panel,"caption")),"example");
            keys(BACK,BACK);state("HOME");frame("start");keys(OK);
        });
        await("SETUP");
        ui(()->{frame("setup");keys(YES);});
        await("TRACKS");
        ui(()->{
            frame("tracks");keys(KEYCODE_9,KEYCODE_6,KEYCODE_6);frame("filter");
            check("966".equals(field(panel,"query")),"keypad query");
            check(((String[])field(panel,"labels")).length==1,"one result");
            keys(OK);frame("marked");keys(MORE,YES);state("REVIEW");
            check(fake.loads==1,"unseen review cannot start scan");
            frame("review");keys(YES);state("BUSY");frame("working");
        });
        await("INFO");
        ui(()->{
            check(((String)field(panel,"message")).startsWith("Indexed 1 of 1"),"one track indexed");
            frame("indexed");keys(OK);frame("launch");keys(OK);
        });
    }
    private void capture(){
        await("READY");
        ui(()->{
            app.interruptTrackId();keys(OK);state("READY");check(fake.starts==0,"no hidden start");
            frame("ready");keys(OK);state("LISTEN");frame("listening");
            app.interruptTrackId();state("HOME");fake.finish(false);
            check(fake.wiped()&&fake.cancels>0,"focus loss discards sample");
            frame("restart");keys(OK);
        });
        await("READY");
        ui(()->{frame("ready2");keys(YES);fake.finish(true);});
        await("INFO");
        ui(()->{
            check(fake.wiped(),"discard silence");frame("silence");keys(OK);state("HOME");
            frame("again");keys(OK);
        });
        await("READY");
        ui(()->{frame("prompt");keys(OK);state("LISTEN");fake.finish(false);frame("matching");});
        await("RESULT");
        ui(()->{
            check(fake.wiped()&&fake.starts==3,"capture cleanup");
            check("Wonderful alarm".equals(((MediaItem)field(panel,"result")).title),"offset match");
            check(!app.save().toString().contains("Wonderful"),"no metadata in bundle");
            frame("result");keys(BACK);state("OPTIONS");
            keys(DOWN,DOWN,OK);
        });
        await("HISTORY");
        ui(()->{frame("history");keys(OK);});
        await("RESULT");
        ui(()->{
            frame("saved");fixture.access=false;keys(OK);state("INFO");
            check(fixture.plays==0&&field(panel,"result")==null,"access revoked");
            fixture.access=true;keys(OK,DOWN,DOWN,OK);
        });
    }
    private void sampleFile(){
        await("PICK");
        ui(()->{
            check(Intent.ACTION_OPEN_DOCUMENT.equals(fixture.picker.getAction())&&
                    fixture.picker.getBooleanExtra(Intent.EXTRA_LOCAL_ONLY,false),"local picker");
            Intent reply=new Intent().setData(android.net.Uri.parse("content://fixture/sample"));
            app.pause();app.activityResult(fixture.request+1,-1,reply);state("PICK");
            app.activityResult(fixture.request,-1,reply);app.activityResult(fixture.request,-1,reply);
            app.resume();
        });
        await("RESULT");
        ui(()->{
            check(fake.loads==3&&fake.starts==3,"one file sample");frame("file");
            fake.changed=true;keys(OK);
        });
        await("INFO");
        ui(()->{
            check(fixture.plays==0,"stale identity blocked");fake.changed=false;
            keys(OK,DOWN,OK);
        });
        await("HISTORY");
        ui(()->{
            check(((String[])field(panel,"labels")).length==1,"duplicate collapsed");
            keys(BACK,DOWN,DOWN,OK);
        });
        await("ERASE");
        ui(()->{frame("clear");keys(YES);});
        await("INFO");
        ui(()->{keys(OK,UP,UP,OK);});
        await("INFO");
        ui(()->{check(((String)field(panel,"message")).toLowerCase().contains("empty"),"empty history");
            keys(OK,DOWN,DOWN,DOWN,OK);});
        await("ERASE");
        ui(()->{frame("erase");keys(YES);});
        await("INFO");
        ui(()->{keys(OK,BACK);state("HOME");frame("cleared");keys(OK);});
        await("SETUP");
        ui(()->{keys(BACK,DOWN,DOWN,DOWN,DOWN,OK);});
        await("RESULT");
        ui(()->{
            frame("play");keys(OK);
            check(fixture.plays==1,"explicit play requested with intercepted binding");
            check(!SonyPlaybackService.running(),"no playback");
            check(app.open("TrackID",null),"alias");state("HOME");
            keys(BACK);
        });
    }
    private void run()throws Exception{
        check(!SonyPlaybackService.running(),"isolated emulator required");
        checks+=TrackIdCodecChecks.run(getTargetContext());
        fake.prepare(getTargetContext());
        stage=(NativeLauncherActivity)startActivitySync(new Intent(getTargetContext(),NativeLauncherActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try{
            long end=SystemClock.uptimeMillis()+30000;
            while(stage.originalView==null&&SystemClock.uptimeMillis()<end)SystemClock.sleep(80);
            ui(this::setup);build();capture();sampleFile();waitForIdleSync();
            ui(()->check(exits==1,"Back closes"));
        }finally{
            ui(()->{
                try{stage.home();if(app!=null)app.destroy();}
                finally{try{if(fixture!=null)fixture.clean();}finally{stage.finish();}}
            });
        }
    }
    @Override public void onCreate(Bundle b){super.onCreate(b);
        continuous=b!=null&&"yes".equals(b.getString("continuous"));
        start();}
    @Override public void onStart(){
        Bundle result=new Bundle();int code=0;
        try{run();result.putString("stream","PASS "+checks+" local TrackID checks\n");}
        catch(Throwable e){code=1;result.putString("stream","FAIL "+android.util.Log.getStackTraceString(e));}
        result.putString("stream",result.getString("stream")+"TrackID "+fake.timings+"\n");
        finish(code,result);
    }
}
