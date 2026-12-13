package dev.k770.nativeui;

import android.app.Instrumentation;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.view.KeyEvent;
import dev.k770.nativeui.media.MediaItem;
import dev.k770.nativeui.media.SonyMediaApp;
import dev.k770.nativeui.media.SonyPlaybackService;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Field;
import java.util.Collections;
import static android.view.KeyEvent.*;

/** Dedicated muted emulator only. Real launcher, service, MediaSession, MediaPlayer and notification. */
public final class PlaybackDeviceTest extends Instrumentation {
    private static final String STOCK="android.resource://dev.k770.launcher/raw/alarm_";
    private static final String NOTICES="sony-notification-requested";
    private final StringBuilder log=new StringBuilder();
    private NativeLauncherActivity stage;
    private SonyMediaApp app;
    private SonyPlaybackService.LocalBinder player;
    private AudioManager audio;
    private int checks;

    private void check(boolean value,String what){
        if(!value)throw new AssertionError(what);
        checks++;
    }
    private static Object field(Object owner,String name){
        try{
            Field f=owner.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(owner);
        }catch(Exception e){throw new AssertionError(e);}
    }
    private void ui(Runnable work){
        Throwable[] error={null};
        runOnMainSync(()->{try{work.run();}catch(Throwable e){error[0]=e;}});
        if(error[0]!=null)throw new AssertionError(error[0]);
    }
    private void muted(){
        check(audio.getStreamVolume(AudioManager.STREAM_MUSIC)==0,"mute music on isolated emulator first");
    }
    private void keys(int... codes){
        muted();
        ui(()->{
            for(int code:codes){
                stage.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,code));
                stage.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP,code));
            }
        });
    }
    private void frame(String name){
        ui(()->{
            Bitmap b=stage.originalView.copyNativeFrame();
            File dir=new File(stage.getFilesDir(),"display-checks");
            check(dir.isDirectory()||dir.mkdirs(),"frames directory");
            try(FileOutputStream file=new FileOutputStream(new File(dir,"play37-"+name+".png"))){
                check(stage.originalView.renderError()==null,"render "+name);
                check(b.compress(Bitmap.CompressFormat.PNG,100,file),"export "+name);
            }catch(Exception e){throw new AssertionError(e);}
            finally{b.recycle();}
        });
    }
    private void await(String uri,boolean playing,int minMs){
        long limit=SystemClock.elapsedRealtime()+15000;
        SonyPlaybackService.State s=null;
        do{
            if(player==null)ui(()->player=(SonyPlaybackService.LocalBinder)field(app,"playback"));
            if(player!=null){
                s=player.state();
                if(!s.error.isEmpty())throw new AssertionError(s.error);
                if(s.item!=null&&uri.equals(s.item.uri.toString())&&!s.preparing&&s.playing==playing&&s.position>=minMs){
                    check(s.duration>0,"duration");
                    log.append("PASS ").append(s.item.title).append(playing?" playing ":" paused ").append(s.position).append(" ms\n");
                    return;
                }
            }
            SystemClock.sleep(60);
        }while(SystemClock.elapsedRealtime()<limit);
        throw new AssertionError("Playback timeout "+(s==null?"not connected":s.playing+" "+s.position+" "+s.error));
    }
    private void exercise()throws Exception{
        long wait=SystemClock.elapsedRealtime()+40000;
        while((stage.originalView==null||!stage.hasWindowFocus())&&SystemClock.elapsedRealtime()<wait)SystemClock.sleep(50);
        ui(()->{
            stage.home();stage.openSonyApp("MediaPlayer",new Bundle());
            app=(SonyMediaApp)stage.activeApp();
        });
        boolean[] loaded={false};
        wait=SystemClock.elapsedRealtime()+10000;
        do{
            ui(()->loaded[0]=(boolean)field(app,"stateLoaded")&&!(boolean)field(app,"loading"));
            if(!loaded[0])SystemClock.sleep(35);
        }while(!loaded[0]&&SystemClock.elapsedRealtime()<wait);
        check(loaded[0],"music library");
        keys(KEYCODE_DPAD_UP,KEYCODE_DPAD_CENTER);
        frame("tracks");
        keys(KEYCODE_DPAD_CENTER);
        await(STOCK+"wonderful",true,500);frame("playing");
        keys(KEYCODE_DPAD_CENTER);await(STOCK+"wonderful",false,100);frame("paused");
        int paused=player.state().position;
        keys(KEYCODE_SOFT_LEFT);await(STOCK+"wonderful",true,paused+200);
        keys(KEYCODE_DPAD_RIGHT);await(STOCK+"climb_message",true,0);frame("next");
        keys(KEYCODE_DPAD_RIGHT);await(STOCK+"drops_message",true,0);
        await(STOCK+"drops_message",false,0);
        keys(KEYCODE_DPAD_LEFT);await(STOCK+"climb_message",true,0);
        keys(KEYCODE_DPAD_LEFT);await(STOCK+"wonderful",true,0);
        if(Build.VERSION.SDK_INT>=29)pendingTrack();
        ui(()->player.command(SonyPlaybackService.STOP));
        wait=SystemClock.elapsedRealtime()+5000;
        while(player.state().playing&&SystemClock.elapsedRealtime()<wait)SystemClock.sleep(60);
        check(!player.state().playing,"stop");
    }
    private void pendingTrack()throws Exception{
        Context c=getTargetContext();
        ContentValues metadata=new ContentValues();
        metadata.put(MediaStore.Audio.Media.DISPLAY_NAME,"k770-"+java.util.UUID.randomUUID()+".m4a");
        metadata.put(MediaStore.Audio.Media.MIME_TYPE,"audio/mp4");
        metadata.put(MediaStore.Audio.Media.IS_PENDING,1);
        Uri own=c.getContentResolver().insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,metadata);
        check(own!=null,"private pending audio");
        try{
            try(InputStream in=c.getContentResolver().openInputStream(Uri.parse(STOCK+"wonderful"));
                OutputStream out=c.getContentResolver().openOutputStream(own)){
                byte[] buf=new byte[8192];
                for(int n;(n=in.read(buf))!=-1;)out.write(buf,0,n);
            }
            muted();
            ui(()->player.queue(Collections.singletonList(new MediaItem(own,"Pending test","","",0,0)),0));
            await(own.toString(),true,500);
            log.append("PASS private MediaStore content URI\n");
        }finally{check(c.getContentResolver().delete(own,null,null)==1,"delete own pending row");}
    }
    private void run()throws Exception{
        check(Build.VERSION.SDK_INT>=26&&Build.HARDWARE.startsWith("ranchu"),"dedicated AVD required");
        Context c=getTargetContext();
        audio=c.getSystemService(AudioManager.class);muted();
        check(!SonyPlaybackService.running(),"player already running");
        SharedPreferences music=c.getSharedPreferences("sony-native-music-v1",0);
        check(!music.contains("queue"),"requires fresh test queue");
        stage=(NativeLauncherActivity)startActivitySync(new Intent(c,NativeLauncherActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        SharedPreferences flags=stage.getPreferences(0);
        boolean prior=flags.getBoolean(NOTICES,false),present=flags.contains(NOTICES);
        check(flags.edit().putBoolean(NOTICES,true).commit(),"disable test prompts");
        try{exercise();}
        finally{
            ui(()->{
                if(player!=null)player.command(SonyPlaybackService.STOP);
                stage.home();stage.finish();
            });
            if(present)flags.edit().putBoolean(NOTICES,prior).commit();else flags.edit().remove(NOTICES).commit();
            waitForIdleSync();
            long until=SystemClock.elapsedRealtime()+5000;
            while(SonyPlaybackService.running()&&SystemClock.elapsedRealtime()<until)SystemClock.sleep(80);
            if(player!=null)((Thread)field(field(player,"this$0"),"thread")).join(5000);
            music.edit().remove("queue").commit();
        }
        check(!SonyPlaybackService.running(),"playback still bound");muted();
    }
    @Override public void onCreate(Bundle b){super.onCreate(b);start();}
    @Override public void onStart(){
        Bundle result=new Bundle();int code=0;
        try{run();log.append("PASS ").append(checks).append(" real playback checks\n");}
        catch(Throwable e){code=1;log.append("FAIL ").append(android.util.Log.getStackTraceString(e));}
        result.putString("stream",log.toString());finish(code,result);
    }
}
