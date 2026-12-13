package dev.k770.nativeui.files;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.os.CancellationSignal;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** One opening of one file. It never writes to the Music player queue. */
final class SoundEngine {
    interface Listener { void changed(SoundEngine source, State state); }
    static final class State {
        final boolean loading,playing,ended;
        final int position,duration;
        final String error;
        State(boolean loading,boolean playing,boolean ended,int position,int duration,String error){
            this.loading=loading;this.playing=playing;this.ended=ended;
            this.position=position;this.duration=duration;this.error=error;
        }
    }
    static final State LOADING=new State(true,false,false,0,0,"");
    // All opens share one worker. A slow provider cannot spawn a thread per key.
    private static final Handler worker;
    private static final ExecutorService cancellations=Executors.newSingleThreadExecutor();
    static {
        HandlerThread thread=new HandlerThread("File sound");
        thread.start();worker=new Handler(thread.getLooper());
    }
    private final Handler main=new Handler(Looper.getMainLooper());
    private final Context context;
    private final FilesTransfer.Info file;
    private final CancellationSignal cancellation=new CancellationSignal();
    private Listener listener;
    private volatile boolean closed,opening;
    private MediaPlayer player;
    private AudioFocusRequest focus;
    private AudioManager manager;
    private AudioAttributes attrs;
    private boolean ready,playing,ended;
    private int duration;
    private final Runnable timeout=this::expired;
    private final Runnable begin=this::open;
    private final Runnable tick=this::progress;

    SoundEngine(Context context,FilesTransfer.Info file,Listener listener){
        this.context=context.getApplicationContext();
        this.file=file;this.listener=listener;
        main.postDelayed(timeout,15000);
        worker.post(begin);
    }

    private void expired(){
        Listener observer=listener;
        if(observer==null)return;
        close();
        observer.changed(this,new State(false,false,false,0,0,"Cannot play this file"));
    }
    void close(){
        listener=null;
        if(closed)return;
        closed=true;
        main.removeCallbacks(timeout);
        worker.removeCallbacks(begin);
        worker.removeCallbacks(tick);
        worker.postAtFrontOfQueue(this::release);
        // A provider can block in the Binder cancellation callback. Keep Back immediate.
        if(opening)cancellations.execute(cancellation::cancel);
    }
    private void send(State state){
        main.post(()->{
            if(closed)return;
            main.removeCallbacks(timeout);
            listener.changed(this,state);
        });
    }
    private void open(){
        opening=true;
        if(closed){opening=false;return;}
        try(AssetFileDescriptor fd=SoundSource.open(context,file,cancellation)){
            if(closed)return;
            manager=context.getSystemService(AudioManager.class);
            attrs=new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build();
            player=new MediaPlayer();
            player.setAudioAttributes(attrs);
            player.setOnErrorListener((p,what,extra)->{
                if(p==player&&!closed)fail("Cannot play this file");
                return true;
            });
            player.setOnPreparedListener(p->{
                if(p!=player||closed)return;
                try{
                    duration=Math.max(0,p.getDuration());
                    ready=true;
                    start();
                }catch(RuntimeException failure){fail("Cannot play this file");}
            });
            player.setOnCompletionListener(p->{
                if(p!=player||closed||!playing)return;
                playing=false;ended=true;
                worker.removeCallbacks(tick);abandon();
                send(new State(false,false,true,duration,duration,""));
            });
            player.setOnSeekCompleteListener(p->{if(p==player&&!closed&&ready)progress();});
            player.setDataSource(fd.getFileDescriptor(),fd.getStartOffset(),fd.getLength());
            if(!closed)player.prepareAsync();
        }catch(IOException|RuntimeException failure){fail("Cannot play this file");}
        finally{opening=false;}
    }
    private void start(){
        if(closed||!ready||playing)return;
        try{
            MediaPlayer current=player;
            focus=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                    .setAudioAttributes(attrs).setWillPauseWhenDucked(true)
                    .setOnAudioFocusChangeListener(change->{
                        if(current==player&&!closed&&change<0)pause();
                    },worker).build();
            if(manager.requestAudioFocus(focus)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED){
                fail("Playback failed");return;
            }
            if(closed){release();return;}
            if(ended)player.seekTo(0);
            player.start();playing=true;ended=false;
            progress();
        }catch(RuntimeException failure){fail("Playback failed");}
    }
    void toggle(){
        worker.post(()->{
            if(closed||!ready)return;
            if(playing)pause();else start();
        });
    }
    private void pause(){
        if(!playing)return;
        try{
            player.pause();playing=false;abandon();progress();
        }catch(RuntimeException failure){fail("Playback failed");}
    }
    void seek(int delta){
        worker.post(()->{
            if(closed||!ready||duration<=0)return;
            try{
                long position=ended?duration:player.getCurrentPosition();
                player.seekTo(Math.max(0L,Math.min(duration-1L,position+delta)),MediaPlayer.SEEK_CLOSEST);
                ended=false;
            }catch(RuntimeException failure){fail("Playback failed");}
        });
    }
    private void progress(){
        worker.removeCallbacks(tick);
        if(closed||!ready||ended)return;
        try{
            int position=Math.max(0,player.getCurrentPosition());
            send(new State(false,playing,false,position,duration,""));
            if(playing)worker.postDelayed(tick,250);
        }catch(RuntimeException failure){fail("Playback failed");}
    }
    private void fail(String error){
        release();
        if(!closed)send(new State(false,false,false,0,0,error));
    }
    private void abandon(){
        if(focus!=null){
            try{manager.abandonAudioFocusRequest(focus);}catch(RuntimeException ignored){}
            focus=null;
        }
    }
    private void release(){
        worker.removeCallbacks(tick);
        MediaPlayer old=player;
        player=null;ready=false;playing=false;
        if(old!=null)try{old.release();}catch(RuntimeException ignored){}
        abandon();
    }
}
