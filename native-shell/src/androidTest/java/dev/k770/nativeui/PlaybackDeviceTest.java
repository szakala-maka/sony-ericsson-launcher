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
import dev.k770.nativeui.media.PlaybackSnapshot;
import dev.k770.nativeui.media.SonyMediaApp;
import dev.k770.nativeui.media.SonyPlaybackService;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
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
                if(!s.error.isEmpty()&&s.item!=null&&uri.equals(s.item.uri.toString()))throw new AssertionError(s.error);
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
        if(Build.VERSION.SDK_INT>=29)storagePlay();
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
    private static void writeTaggedMp3(Context context,OutputStream out)throws Exception{
        Bitmap image=Bitmap.createBitmap(1024,1024,Bitmap.Config.ARGB_8888);
        image.eraseColor(0xff267caf);
        android.graphics.Paint brush=new android.graphics.Paint();
        brush.setColor(0xffffcc22);
        new android.graphics.Canvas(image).drawCircle(512,512,300,brush);
        java.io.ByteArrayOutputStream body=new java.io.ByteArrayOutputStream();
        body.write(0);body.write("image/jpeg".getBytes("US-ASCII"));body.write(0);body.write(3);body.write(0);
        if(!image.compress(Bitmap.CompressFormat.JPEG,90,body))throw new AssertionError("JPEG");
        image.recycle();
        java.io.DataOutputStream tag=new java.io.DataOutputStream(out);
        tag.writeBytes("ID3");tag.writeByte(3);tag.writeShort(0);
        for(int shift=21;shift>=0;shift-=7)tag.writeByte(((body.size()+10)>>shift)&127);
        tag.writeBytes("APIC");tag.writeInt(body.size());tag.writeShort(0);body.writeTo(out);
        // Keep only the audio frames from the packaged MP3, replacing its ID3v2 tag.
        try(java.io.DataInputStream in=new java.io.DataInputStream(context.getAssets().open("sony/sounds/STARTUP_SOUND_SEMC.mp3"))){
            byte[] header=new byte[10];in.readFully(header);
            if(header[0]!='I'||header[1]!='D'||header[2]!='3')throw new AssertionError("MP3 tag");
            int length=0;
            for(int i=6;i<10;i++)length=length*128+(header[i]&127);
            in.readFully(new byte[length]);
            java.io.ByteArrayOutputStream audioFrames=new java.io.ByteArrayOutputStream();
            byte[] buffer=new byte[8192];
            for(int n;(n=in.read(buffer))!=-1;)audioFrames.write(buffer,0,n);
            for(int i=0;i<5;i++)audioFrames.writeTo(out);
        }
    }
    private void library(List<MediaItem> rows){
        ui(()->{
            try{
                Field audioRows=SonyMediaApp.class.getDeclaredField("audio");
                audioRows.setAccessible(true);audioRows.set(app,rows);
            }catch(Exception e){throw new AssertionError(e);}
        });
    }
    private void awaitMissing(Uri uri){
        long limit=SystemClock.elapsedRealtime()+15000;
        SonyPlaybackService.State s;
        do{
            s=player.state();
            if(s.item!=null&&uri.equals(s.item.uri)&&!s.error.isEmpty()){
                check(s.error.contains("missing")&&!s.playing&&!s.preparing,"missing track fails safely");
                return;
            }
            SystemClock.sleep(60);
        }while(SystemClock.elapsedRealtime()<limit);
        throw new AssertionError("Missing track timeout "+s.error);
    }
    private void searchPlay(Uri own){
        List<MediaItem> rows=new ArrayList<>();
        rows.add(new MediaItem(Uri.parse(STOCK+"wonderful"),"Moon","Blue","Studio",0,0));
        rows.add(new MediaItem(own,"Moon","Amber","Stage",0,0));
        library(Collections.unmodifiableList(rows));
        keys(KEYCODE_6,KEYCODE_6,KEYCODE_6,KEYCODE_6,KEYCODE_DPAD_CENTER);
        long end=SystemClock.elapsedRealtime()+15000;
        boolean[] ready={false};
        do{
            ui(()->ready[0]="RESULTS".equals(app.save().getString("page")));
            if(!ready[0])SystemClock.sleep(50);
        }while(!ready[0]&&SystemClock.elapsedRealtime()<end);
        check(ready[0],"search Moon by keypad");
        keys(KEYCODE_DPAD_DOWN);
        frame("search-second");
        // Hold the service worker until both Play presses have been delivered.
        SonyPlaybackService service;
        try{
            Field active=SonyPlaybackService.class.getDeclaredField("active");
            active.setAccessible(true);
            service=(SonyPlaybackService)active.get(null);
        }catch(ReflectiveOperationException error){throw new AssertionError(error);}
        android.os.Handler worker=(android.os.Handler)field(service,"worker");
        java.util.concurrent.CountDownLatch release=new java.util.concurrent.CountDownLatch(1);
        try{
            check(worker.post(()->{
                try{release.await(10,java.util.concurrent.TimeUnit.SECONDS);}
                catch(InterruptedException interrupted){Thread.currentThread().interrupt();}
            }),"queue delay");
            keys(KEYCODE_DPAD_CENTER,KEYCODE_DPAD_CENTER);
            check(player.queuePending()&&player.state().preparing&&player.index()==1
                    &&player.count()==2&&own.equals(player.state().item.uri),"pending search selection");
        }finally{release.countDown();}
        await(own.toString(),true,500);
        check(player.count()==2&&player.index()==1,"second identically titled hit is the real MP3");
        keys(KEYCODE_DPAD_CENTER);await(own.toString(),false,100);
        keys(KEYCODE_BACK);
        ui(()->{
            Bundle state=app.save();
            check("RESULTS".equals(state.getString("page"))&&state.getInt("selected")==1,
                    "Back retains exact search hit");
        });
        keys(KEYCODE_BACK,KEYCODE_BACK);
        log.append("PASS search > Play second duplicate, MediaStore identity and Back\n");
    }
    private void largeLibraryPlay(Uri own)throws Exception{
        Context c=getTargetContext();
        final int count=10003,selected=count-2,window=2000,first=count-window;
        // Every row has identical hints. Only our pending MP3 can resolve. The other
        // identities name nonexistent private files, never guessed MediaStore IDs.
        File absent=new File(c.getFilesDir(),"missing-"+java.util.UUID.randomUUID());
        String tag=String.join("",Collections.nCopies(256,"音楽🎵"));
        MediaItem playable=new MediaItem(own,tag,tag,tag,0,0);
        List<MediaItem> rows=new ArrayList<>(count);
        for(int i=0;i<count;i++){
            rows.add(i==selected?playable:new MediaItem(Uri.fromFile(new File(absent,i+".m4a")),
                    playable.title,playable.artist,playable.album,0,0));
        }
        library(Collections.unmodifiableList(rows));
        keys(KEYCODE_DPAD_DOWN,KEYCODE_DPAD_DOWN,KEYCODE_DPAD_CENTER,KEYCODE_DPAD_UP,KEYCODE_DPAD_UP);
        ui(()->{
            check("TRACKS".equals(field(app,"page").toString())&&(int)field(app,"selected")==selected,
                    "Tracks selected row 10001");
            stage.originalView.copyNativeFrame().recycle();
            check(stage.originalView.renderError()==null,"large Tracks render");
        });
        // Stall the bookmark writer to prove startup, ticks and pause do not depend on disk.
        Object service=field(player,"this$0");
        android.os.Handler storage=(android.os.Handler)field(service,"storage");
        android.os.Handler audioWorker=(android.os.Handler)field(service,"worker");
        java.util.concurrent.CountDownLatch release=new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.CountDownLatch blocked=new java.util.concurrent.CountDownLatch(1);
        check(storage.post(()->{
            blocked.countDown();
            try{release.await(45,java.util.concurrent.TimeUnit.SECONDS);}
            catch(InterruptedException interrupted){Thread.currentThread().interrupt();}
        }),"delay bookmark storage");
        try{
            check(blocked.await(5,java.util.concurrent.TimeUnit.SECONDS),"storage blocked");
            long started=SystemClock.elapsedRealtime();
            keys(KEYCODE_SOFT_LEFT);
            await(own.toString(),true,500);
            log.append("Large queue Play to 500 ms observed in ").append(SystemClock.elapsedRealtime()-started).append(" ms\n");
            check(player.count()==window&&player.index()==selected-first,"bounded live queue and selected index");
            keys(KEYCODE_DPAD_CENTER);await(own.toString(),false,100);
        }finally{release.countDown();}
        java.util.concurrent.CountDownLatch flushed=new java.util.concurrent.CountDownLatch(1);
        check(audioWorker.post(()->storage.post(flushed::countDown)),"bookmark barrier");
        check(flushed.await(30,java.util.concurrent.TimeUnit.SECONDS),"save paused queue");

        PlaybackSnapshot saved=PlaybackSnapshot.decode(c.getSharedPreferences("sony-native-music-v1",0).getString("queue",""));
        check(!saved.malformed&&saved.tracks.size()==window&&saved.index==selected-first&&saved.position>=100,"saved paused queue window");
        for(int i=0;i<window;i++){
            if(!saved.tracks.get(i).uri.equals(rows.get(first+i).uri.toString()))
                throw new AssertionError("Queue identity mismatch at "+i);
        }
        String hint=saved.tracks.get(0).title;
        check(!hint.isEmpty()&&tag.startsWith(hint)&&!Character.isHighSurrogate(hint.charAt(hint.length()-1)),
                "saved Unicode title preserves whole code points");
        keys(KEYCODE_DPAD_RIGHT);
        awaitMissing(rows.get(selected+1).uri);
        check(player.index()==window-1,"unreadable next row retains its index");
        keys(KEYCODE_DPAD_LEFT);
        await(own.toString(),true,500);
        check(player.count()==window&&player.index()==selected-first,"previous recovers selected identity");
        keys(KEYCODE_DPAD_CENTER);await(own.toString(),false,100);
        keys(KEYCODE_BACK);
        log.append("PASS Tracks > Play, 10003 duplicate Unicode titles, row 10001, 2000 ordered identities, missing next and recovery\n");
    }
    private void storagePlay()throws Exception{
        Context c=getTargetContext();
        ContentValues metadata=new ContentValues();
        metadata.put(MediaStore.Audio.Media.DISPLAY_NAME,"k770-"+java.util.UUID.randomUUID()+".mp3");
        metadata.put(MediaStore.Audio.Media.MIME_TYPE,"audio/mpeg");
        metadata.put(MediaStore.Audio.Media.IS_PENDING,1);
        Uri own=c.getContentResolver().insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,metadata);
        check(own!=null,"pending MP3");
        try{
            try(OutputStream out=c.getContentResolver().openOutputStream(own)){writeTaggedMp3(c,out);}
            String tag=String.join("",Collections.nCopies(3000,"Song"));
            MediaItem row=new MediaItem(own,tag,tag,tag,0,0);
            check(row.title.length()==512&&row.artist.length()==512&&row.album.length()==512,"bounded tags");
            // Insert our own pending row into the UI list without broad library permission.
            // The real service must resolve the MediaStore identity and open it again.
            ui(()->check(field(app,"playback")==null,"cold service"));
            library(Collections.singletonList(row));
            keys(KEYCODE_DPAD_DOWN,KEYCODE_DPAD_DOWN,KEYCODE_DPAD_CENTER);
            frame("storage-tracks");
            keys(KEYCODE_SOFT_LEFT);
            await(own.toString(),true,500);
            long deadline=SystemClock.elapsedRealtime()+8000;
            boolean[] covered={false};
            do{
                ui(()->{
                    Bitmap cover=(Bitmap)field(app,"cover");
                    covered[0]=cover!=null&&cover.getWidth()<=320&&cover.getHeight()<=320
                        &&android.graphics.Color.red(cover.getPixel(cover.getWidth()/2,cover.getHeight()/2))>220;
                });
                if(!covered[0])SystemClock.sleep(80);
            }while(!covered[0]&&SystemClock.elapsedRealtime()<deadline);
            check(covered[0],"embedded MP3 cover");
            frame("storage-playing");
            keys(KEYCODE_DPAD_CENTER);await(own.toString(),false,100);
            keys(KEYCODE_BACK);
            log.append("PASS Tracks > Play, cold service, MediaStore MP3 with 1024px APIC, pause\n");
            searchPlay(own);
            largeLibraryPlay(own);
            library(Collections.singletonList(row));
        }finally{check(c.getContentResolver().delete(own,null,null)==1,"delete pending MP3");}
        keys(KEYCODE_DPAD_DOWN,KEYCODE_DPAD_DOWN,KEYCODE_DPAD_CENTER,KEYCODE_SOFT_LEFT);
        awaitMissing(own);
        frame("storage-deleted");
        keys(KEYCODE_BACK);
        log.append("PASS removed MediaStore file returns a playback error\n");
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
        String readAudio=Build.VERSION.SDK_INT>=33?android.Manifest.permission.READ_MEDIA_AUDIO:android.Manifest.permission.READ_EXTERNAL_STORAGE;
        check(c.checkSelfPermission(readAudio)!=android.content.pm.PackageManager.PERMISSION_GRANTED,"requires no audio library grant");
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
