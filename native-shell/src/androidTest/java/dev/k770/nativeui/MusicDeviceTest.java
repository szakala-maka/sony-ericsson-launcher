package dev.k770.nativeui;

import android.app.Instrumentation;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.KeyEvent;
import dev.k770.nativeui.media.*;
import android.media.MediaExtractor;
import android.media.MediaCodec;
import android.media.MediaFormat;
import java.util.concurrent.TimeUnit;
import android.content.Context;
import android.content.SharedPreferences;
import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import static android.view.KeyEvent.*;

/** Isolated emulator. Use private settings and allow-listed bundled music. No playback or recording. */
public final class MusicDeviceTest extends Instrumentation {
    private static final int UP=KEYCODE_DPAD_UP,DOWN=KEYCODE_DPAD_DOWN,LEFT=KEYCODE_DPAD_LEFT,
            RIGHT=KEYCODE_DPAD_RIGHT,OK=KEYCODE_DPAD_CENTER,YES=KEYCODE_SOFT_LEFT,
            MORE=KEYCODE_SOFT_RIGHT,BACK=KEYCODE_BACK;
    private NativeLauncherActivity stage;
    private NativeLauncherView view;
    private Fixture fixture;
    private SonyMediaApp app;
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
        try(FileOutputStream out=new FileOutputStream(new File(dir,"music27-"+name+".png"))){
            check(view.renderError()==null,name+" "+view.renderError());
            check(b.compress(Bitmap.CompressFormat.PNG,100,out),"encode "+name);
        }catch(Exception e){throw new AssertionError(e);}
        finally{b.recycle();}
    }
    private static final class Fixture extends android.app.Activity {
        final String prefix="music-"+java.util.UUID.randomUUID()+"-";
        final java.util.Set<String> names=new java.util.HashSet<>();
        int creates;
        Fixture(Context base){attachBaseContext(base);}
        @Override public Context getApplicationContext(){return this;}
        @Override public SharedPreferences getSharedPreferences(String name,int mode){
            names.add(prefix+name);return getBaseContext().getSharedPreferences(prefix+name,mode);
        }
        @Override public SharedPreferences getPreferences(int mode){return getSharedPreferences("activity",mode);}
        @Override public int checkSelfPermission(String perm){
            return -1;
        }
        @Override public boolean bindService(Intent intent,android.content.ServiceConnection connection,int flags){
            if((flags&Context.BIND_AUTO_CREATE)!=0)creates++;
            return false;
        }
        void clean(){for(String name:names)getBaseContext().deleteSharedPreferences(name);}
    }
    private static Object field(Object owner,String name){
        try{
            Field f=owner.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(owner);
        }catch(Exception e){throw new AssertionError(e);}
    }
    private void state(String name){
        String value=app.save().getString("page");
        check(name.equals(value),"expected "+name+" got "+value);
    }
    private int position(){return app.save().getInt("selected");}
    private void setup(){
        stage.home();view=stage.originalView;view.freezeComparison(1748868000000L,0);
        if(fixture==null)fixture=new Fixture(stage);
        SonyUi ui=new SonyUi(fixture,view.artwork,view.chrome,view::invalidate,()->exits++,
            (id,b)->{throw new AssertionError("Unexpected route "+id);});
        ui.motion=view.motion;
        app=new SonyMediaApp(ui);
        try{
            Field f=NativeLauncherActivity.class.getDeclaredField("activeApp");
            f.setAccessible(true);f.set(stage,app);
        }catch(Exception e){throw new AssertionError(e);}
        check(app.open("MediaPlayer",null),"Music route");
        app.resume();
    }
    private void awaitReady(){
        long end=SystemClock.uptimeMillis()+10000;
        boolean[] ready={false};
        do{
            ui(()->ready[0]=(boolean)field(app,"stateLoaded")&&!(boolean)field(app,"loading")
                    &&!(boolean)field(app,"playlistBusy")&&!(boolean)field(app,"queueBusy"));
            if(ready[0])return;
            SystemClock.sleep(30);
        }while(SystemClock.uptimeMillis()<end);
        throw new AssertionError("Music IO timeout");
    }
    private void step(Runnable action){awaitReady();ui(action);}
    private void library(){
        state("MUSIC");check(position()==1,"starts on Now playing");frame("root");
        keys(DOWN,OK);state("ARTISTS");check(position()==1,"skip All");frame("artists");
        keys(MORE);frame("artist-more");keys(BACK,OK);state("ALBUMS");frame("albums");
        keys(OK);state("GROUP");frame("album-tracks");keys(MORE);frame("track-more");
        keys(DOWN,YES);state("DETAILS");frame("info");
        keys(BACK,BACK,BACK,BACK);state("MUSIC");check(position()==2,"artist focus retained");
        keys(DOWN,OK);state("TRACKS");frame("tracks");keys(BACK,UP,UP,OK);state("NOW");frame("stopped");
        app.key(SonyApp.SELECT,0,1);check(fixture.creates==0,"repeat cannot start playback");
        keys(MORE);frame("more");keys(OK);frame("settings");keys(YES);state("PLAY_MODE");frame("mode");
        keys(YES);
    }
    private void settings(int choice){
        keys(MORE,OK);for(int i=0;i<choice;i++)keys(DOWN);keys(YES);
    }
    private void effects(){
        state("PLAY_MODE");frame("both");keys(BACK);state("NOW");frame("shuffle");
        settings(1);state("EQUALIZER");frame("normal");keys(DOWN);frame("bass");keys(YES);frame("bass-now");
        settings(1);check((int)field(app,"preset")==1,"saved preset");keys(DOWN);frame("voice");keys(DOWN);frame("treble");
        keys(MORE);frame("manual");keys(UP,RIGHT,DOWN);frame("adjusted");
        check(java.util.Arrays.equals((int[])field(app,"draft"),new int[]{9,7,8,8,8}),"adjusted two bands");
        keys(YES);state("NOW");frame("manual-now");
        settings(2);state("STEREO");frame("stereo-off");keys(YES);frame("stereo-on");
        keys(BACK);check(fixture.creates==0,"settings do not instantiate service");
        app.destroy();setup();
    }
    private void restored(){
        check(fixture.creates==0&&!SonyPlaybackService.running(),"cold restart silent");
        keys(OK);state("NOW");PlaybackSnapshot q=(PlaybackSnapshot)field(app,"savedQueue");
        check(q.shuffle&&q.repeat==1&&q.index==-1,"modes persist without queue");
        settings(0);keys(DOWN,YES);
        check(((PlaybackSnapshot)field(app,"savedQueue")).repeat==0,"Loop switches off without passing through repeat one");
        keys(BACK);settings(1);frame("reopened");check((int)field(app,"band")==0,"manual persisted");
        check(java.util.Arrays.equals((int[])field(app,"draft"),new int[]{9,7,8,8,8}),"saved bands");
        keys(DOWN,BACK);settings(1);check(((int[])field(app,"draft"))[0]==9,"Back cancels draft");
        keys(MORE,OK);settings(2);check((boolean)field(field(app,"sound"),"stereo"),"stereo persisted");
        keys(YES,BACK,BACK);state("MUSIC");
        keys(UP,OK);state("STOCK");frame("stock");keys(BACK,UP,OK);state("PLAYLISTS");frame("lists");
        keys(OK);state("PLAYLIST_NAME");frame("name");keys(KEYCODE_2);
        check(((SonyEditor)field(app,"playlistName")).text.equals("a"),"typing replaces suggested name");
        keys(BACK,OK,YES);
    }
    private PlaylistModel.Playlist list(){return ((PlaylistModel)field(app,"playlists")).playlists().get(0);}
    private void mark(){
        state("PLAYLIST_ADD");frame("picker");keys(MORE);
        check(((java.util.Map<?,?>)field(app,"marked")).size()==2,"mark Ringtones folder");
        keys(BACK,YES,DOWN,YES);frame("marked");
        keys(UP,OK,OK);frame("tones");keys(MORE);state("PLAYLIST");
        check(list().tracks.size()==2&&list().tracks.get(0).title.equals("Wonderful alarm"),"two marked sources");
    }
    private void sort(){
        frame("playlist");keys(MORE);frame("playlist-more");keys(DOWN,DOWN,DOWN,OK);state("PLAYLIST_SORT");frame("sort");
        keys(DOWN,YES);check(list().tracks.get(0).title.equals("Climb message"),"title sort");
    }
    private void remove(){
        frame("sorted");keys(KEYCODE_DEL);state("PLAYLIST_REMOVE");frame("delete-track");keys(MORE);
        check(list().tracks.size()==2,"No keeps reference");keys(KEYCODE_DEL,YES);
        check(list().tracks.size()==1,"one reference removed");
    }
    private void addCurrent(){
        keys(BACK);state("PLAYLISTS");frame("saved");keys(MORE);frame("list-more");keys(BACK,BACK,UP,OK);
        state("TRACKS");keys(MORE,DOWN,DOWN,OK);state("APPEND");keys(DOWN,OK);state("TRACKS");
        check(list().tracks.size()==1,"duplicate rejected");
        keys(BACK,DOWN,OK,DOWN,MORE,DOWN,DOWN,OK);state("PLAYLIST_DELETE");frame("delete-list");
        keys(YES);check(((PlaylistModel)field(app,"playlists")).playlists().isEmpty(),"delete local playlist");
    }
    /** Decode an AAC buffer in memory. There is no AudioTrack and no focus request. */
    private void decode(String suffix,long size) throws Exception{
        String raw="android.resource://dev.k770.launcher/raw/alarm_"+suffix;
        check(TrackRef.supported(raw),"bundled identity "+suffix);
        MediaExtractor source=new MediaExtractor();
        MediaCodec decoder=null;
        try(android.content.res.AssetFileDescriptor fd=getTargetContext().getContentResolver()
                .openAssetFileDescriptor(android.net.Uri.parse(raw),"r")){
            check(fd!=null&&fd.getLength()==size,"packaged bytes "+suffix);
            source.setDataSource(fd.getFileDescriptor(),fd.getStartOffset(),fd.getLength());
            MediaFormat format=source.getTrackFormat(0);
            check(format.getLong(MediaFormat.KEY_DURATION)>0,"AAC duration");source.selectTrack(0);
            decoder=MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME));
            decoder.configure(format,null,null,0);decoder.start();
            MediaCodec.BufferInfo buffer=new MediaCodec.BufferInfo();
            boolean pcm=false,eos=false;
            for(int i=0;i<100&&!pcm;i++){
                int input=eos?-1:decoder.dequeueInputBuffer(10000);
                if(input>=0){
                    int bytes=source.readSampleData(decoder.getInputBuffer(input),0);
                    eos=bytes<0;
                    decoder.queueInputBuffer(input,0,Math.max(0,bytes),eos?0:source.getSampleTime(),
                            eos?MediaCodec.BUFFER_FLAG_END_OF_STREAM:0);
                    if(!eos)source.advance();
                }
                int output=decoder.dequeueOutputBuffer(buffer,10000);
                if(output>=0){
                    pcm=buffer.size>0&&(buffer.flags&MediaCodec.BUFFER_FLAG_CODEC_CONFIG)==0;
                    decoder.releaseOutputBuffer(output,false);
                }
            }
            check(pcm,"decoded "+suffix);
        }finally{if(decoder!=null)decoder.release();source.release();}
    }
    private void run() throws Exception{
        check(!SonyPlaybackService.running(),"isolated player required");
        decode("wonderful",67392);decode("climb_message",17779);decode("drops_message",10434);
        log.append("PASS three original AAC resources decoded to PCM without output\n");
        stage=(NativeLauncherActivity)startActivitySync(new Intent(getTargetContext(),NativeLauncherActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try{
            long end=SystemClock.uptimeMillis()+30000;
            while(stage.originalView==null&&SystemClock.uptimeMillis()<end)SystemClock.sleep(80);
            ui(this::setup);step(this::library);step(()->{keys(DOWN,YES);});step(this::effects);
            step(this::restored);step(this::mark);step(this::sort);step(this::remove);step(this::addCurrent);
            step(()->{
                check(exits==0&&fixture.creates==0&&!SonyPlaybackService.running(),"no implicit play or exit");
                keys(BACK,UP,UP,UP,OK);state("NOW");keys(YES);
                check(fixture.creates==1&&!SonyPlaybackService.running(),"Play alone reaches intercepted binding");
            });
        }finally{
            ui(()->{stage.home();if(app!=null)app.destroy();stage.finish();});
            if(app!=null)check(((java.util.concurrent.ExecutorService)field(app,"io")).awaitTermination(12,TimeUnit.SECONDS),"drain fixture IO");
            waitForIdleSync();if(fixture!=null)fixture.clean();
        }
    }
    @Override public void onCreate(Bundle b){super.onCreate(b);start();}
    @Override public void onStart(){
        Bundle result=new Bundle();int code=0;
        try{run();log.append("PASS ").append(checks).append(" music checks\n");}
        catch(Throwable e){code=1;log.append("FAIL ").append(android.util.Log.getStackTraceString(e));}
        result.putString("stream",log.toString());finish(code,result);
    }
}