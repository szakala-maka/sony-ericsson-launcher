package dev.k770.nativeui.media;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.media.*;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.*;
import android.view.KeyEvent;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Local audio engine. MediaPlayer and all source IO live on one HandlerThread. */
public final class SonyPlaybackService extends Service {
    public static final String PLAY="dev.k770.media.PLAY",PAUSE="dev.k770.media.PAUSE",TOGGLE="dev.k770.media.TOGGLE",
        NEXT="dev.k770.media.NEXT",PREVIOUS="dev.k770.media.PREVIOUS",STOP="dev.k770.media.STOP";
    private static final String CHANNEL="sony_music";
    private static final String QUEUE="dev.k770.media.QUEUE";
    private static final int NOTICE=770;
    private static volatile SonyPlaybackService active;
    public static final class State {
        public final MediaItem item;
        public final boolean playing,preparing,shuffle;
        public final int repeat,position,duration;
        public final String error;
        State(MediaItem item,boolean playing,boolean preparing,boolean shuffle,int repeat,int position,int duration,String error){
            this.item=item;this.playing=playing;this.preparing=preparing;this.shuffle=shuffle;this.repeat=repeat;this.position=position;this.duration=duration;this.error=error;
        }
    }
    private volatile State state=new State(null,false,false,false,0,0,0,"");
    private HandlerThread thread;
    private Handler worker;
    private HandlerThread storageThread;
    private Handler storage;
    private final Object bookmarkToken=new Object();
    private long bookmarkGeneration;
    private boolean closing;
    private final LocalBinder binder=new LocalBinder();
    private final PlaybackOrder order=new PlaybackOrder();
    private List<MediaItem> queue=Collections.emptyList();
    private MediaPlayer player;
    private final SessionEffects effects=new SessionEffects();
    private volatile String effectNotice="";
    private volatile int queueIndex=-1,queueLength;
    private void updateSound(){
        if(player==null||!ready)return;
        MusicSound sound=MusicSound.read(this);
        try{effectNotice=effects.apply(player.getAudioSessionId(),sound.gains(),sound.stereo);}
        catch(RuntimeException unavailable){effectNotice="Audio effects unavailable on this device.";}
    }
    private MediaSession session;
    private AudioManager audio;
    private AudioFocusRequest focus;
    private boolean hasFocus,preparing,wantPlay,resumeAfterFocus,ducked,ready;
    private volatile boolean foreground;
    // A user-selected queue supersedes cold bookmark resolution. Do not query
    // thousands of obsolete provider rows before opening the selected file.
    private volatile boolean replacementQueued;
    private String error="";
    private int bookmarkPosition;
    private long lastBookmark;
    private boolean restoredStopped=true;
    public static boolean running(){return active!=null;}
    private final AudioAttributes attributes=new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build();
    private final BroadcastReceiver noisy=new BroadcastReceiver(){@Override public void onReceive(Context c,Intent i){worker.post(()->pauseInternal(true));}};
    // Pending selection is immutable and visible to the UI before the worker
    // starts any provider IO. Older requests cannot clear a newer selection.
    private static final class Pending {
        final State state;
        final int index,count;
        Pending(MediaItem item,int index,int count,State previous){
            state=new State(item,false,true,previous.shuffle,previous.repeat,0,0,"");
            this.index=index;
            this.count=count;
        }
    }
    private final java.util.concurrent.atomic.AtomicReference<Pending> pending=
            new java.util.concurrent.atomic.AtomicReference<>();
    public final class LocalBinder extends Binder {
        public boolean queuePending(){return pending.get()!=null;}
        public State state(){Pending p=pending.get();return p==null?state:p.state;}
        public int index(){Pending p=pending.get();return p==null?queueIndex:p.index;}
        public int count(){Pending p=pending.get();return p==null?queueLength:p.count;}
        public String effectNotice(){return effectNotice;}
        public void soundChanged(){worker.post(SonyPlaybackService.this::updateSound);}
        public void queue(List<MediaItem> rows,int index){
            List<MediaItem> copy=Collections.unmodifiableList(new ArrayList<>(rows));
            if(copy.isEmpty())return;
            if(copy.size()>MediaStateCodec.MAX_TRACKS)throw new IllegalArgumentException("Queue limit reached");
            for(MediaItem item:copy)MediaPersistence.ref(item);
            Pending request=new Pending(copy.get(index),index,copy.size(),state);
            startPlaybackService(QUEUE);
            replacementQueued=true;
            pending.set(request);
            if(!worker.post(()->{
                try{
                    queue=copy;
                    order.reset(copy.size(),index);
                    bookmarkPosition=0;
                    restoredStopped=false;
                    loadCurrent();
                }finally{pending.compareAndSet(request,null);}
            })){
                pending.compareAndSet(request,null);
                throw new IllegalStateException("Audio worker stopped");
            }
        }
        public void command(String action){startPlaybackService(action);}
        public void seek(int delta){worker.post(()->seekInternal((long)state.position+delta));}
        public void shuffle(){worker.post(()->{order.toggleShuffle();publish(foreground);persistQueue();});}
        public void loop(){worker.post(()->{order.toggleLoop();publish(foreground);persistQueue();});}
        public void repeat(){worker.post(()->{order.cycleRepeat();publish(foreground);persistQueue();});}
    }
    private void startPlaybackService(String action){
        Intent intent=new Intent(this,SonyPlaybackService.class).setAction(action);
        // All UI and notification requests are explicit user actions. No cold auto-play.
        if(QUEUE.equals(action)||PLAY.equals(action)||TOGGLE.equals(action)||NEXT.equals(action)||PREVIOUS.equals(action))startForegroundService(intent);
        else startService(intent);
    }
    @Override public void onCreate(){
        super.onCreate();thread=new HandlerThread("Sony audio");thread.start();worker=new Handler(thread.getLooper());
        storageThread=new HandlerThread("Sony queue storage",android.os.Process.THREAD_PRIORITY_BACKGROUND);
        storageThread.start();
        storage=new Handler(storageThread.getLooper());
        audio=(AudioManager)getSystemService(AUDIO_SERVICE);
        focus=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(attributes)
            .setOnAudioFocusChangeListener(this::focusChanged,worker).setWillPauseWhenDucked(false).build();
        session=new MediaSession(this,"Sony music");
        session.setFlags(MediaSession.FLAG_HANDLES_MEDIA_BUTTONS|MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS);
        session.setMediaButtonReceiver(PendingIntent.getBroadcast(this,0,new Intent(Intent.ACTION_MEDIA_BUTTON).setComponent(new ComponentName(this,SonyMediaButtonReceiver.class)),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT));
        session.setCallback(new MediaSession.Callback(){
            @Override public void onPlay(){startPlaybackService(PLAY);}
            @Override public void onPause(){pauseInternal(true);}
            @Override public void onStop(){stopInternal();}
            @Override public void onSkipToNext(){startPlaybackService(NEXT);}
            @Override public void onSkipToPrevious(){startPlaybackService(PREVIOUS);}
            @Override public void onSeekTo(long position){seekInternal(position);}
            @Override public boolean onMediaButtonEvent(Intent intent){KeyEvent key=intent.getParcelableExtra(Intent.EXTRA_KEY_EVENT);return handleButton(key);}
        },worker);
        session.setActive(true);active=this;
        NotificationManager manager=getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel(CHANNEL,"Sony music playback",NotificationManager.IMPORTANCE_LOW));
        IntentFilter filter=new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY);
        if(Build.VERSION.SDK_INT>=33)registerReceiver(noisy,filter,Context.RECEIVER_NOT_EXPORTED);else registerReceiver(noisy,filter);
        // A bound service may restore a bookmark, but never constructs/prepares a player here.
        worker.post(this::restoreQueue);
    }
    @Override public IBinder onBind(Intent intent){return binder;}
    @Override public int onStartCommand(Intent intent,int flags,int id){
        String action=intent==null?null:intent.getAction();
        if(action==null){stopSelf();return START_NOT_STICKY;}
        if(QUEUE.equals(action)||PLAY.equals(action)||TOGGLE.equals(action)||NEXT.equals(action)||PREVIOUS.equals(action)){
            try{promote();}catch(RuntimeException failure){worker.post(()->{error="Playback service unavailable: "+failure.getClass().getSimpleName();pauseInternal(true);});stopSelf();return START_NOT_STICKY;}
        }
        worker.post(()->commandInternal(action));return START_NOT_STICKY;
    }
    private void promote(){
        if(Build.VERSION.SDK_INT>=29)startForeground(NOTICE,notification(),ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
        else startForeground(NOTICE,notification());foreground=true;
    }
    private PendingIntent action(String action,int request){
        Intent intent=new Intent(this,SonyPlaybackService.class).setAction(action);
        return PendingIntent.getForegroundService(this,request,intent,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
    }
    private Notification notification(){
        State snapshot=state;
        Notification.Builder builder=new Notification.Builder(this,CHANNEL).setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(snapshot.item==null?"Music player":snapshot.item.title)
            .setContentText(!snapshot.error.isEmpty()?snapshot.error:snapshot.item==null?"Preparing playback":snapshot.item.artist)
            .setOnlyAlertOnce(true).setVisibility(Notification.VISIBILITY_PUBLIC).setOngoing(snapshot.playing||snapshot.preparing)
            .addAction(new Notification.Action.Builder(android.R.drawable.ic_media_previous,"Previous",action(PREVIOUS,1)).build())
            .addAction(new Notification.Action.Builder(snapshot.playing?android.R.drawable.ic_media_pause:android.R.drawable.ic_media_play,snapshot.playing?"Pause":"Play",action(TOGGLE,2)).build())
            .addAction(new Notification.Action.Builder(android.R.drawable.ic_media_next,"Next",action(NEXT,3)).build())
            .setStyle(new Notification.MediaStyle().setMediaSession(session.getSessionToken()).setShowActionsInCompactView(0,1,2));
        Intent open=getPackageManager().getLaunchIntentForPackage(getPackageName());
        if(open!=null)builder.setContentIntent(PendingIntent.getActivity(this,4,open,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT));
        return builder.build();
    }
    private MediaItem current(){return order.current()<0||order.current()>=queue.size()?null:queue.get(order.current());}
    private void restoreQueue(){
        PlaybackSnapshot saved=MediaPersistence.queue(this);
        PlaybackSnapshot restored=saved.resolve(ref->{
            if(replacementQueued)return null;
            try{return MediaPersistence.ref(MediaLibrary.audio(this,ref));}
            catch(java.io.IOException unavailable){return null;}
        });
        if(replacementQueued){
            order.restore(0,-1,saved.shuffle,saved.repeat);
            return;
        }
        List<MediaItem> rows=new ArrayList<>();for(TrackRef ref:restored.tracks)rows.add(MediaPersistence.item(ref));queue=rows;
        order.restore(rows.size(),restored.index,restored.shuffle,restored.repeat);bookmarkPosition=restored.position;
        error=saved.malformed?"Saved queue unavailable":restored.missing>0?restored.missing+" missing or unreadable track(s)":"";
        wantPlay=false;resumeAfterFocus=false;publish(false);
    }
    private void persistQueue(){
        if(closing)return;
        // The audio thread replaces queue lists, never mutates a published one.
        // Capture every scalar here. The storage thread must never read order or player.
        List<MediaItem> rows=queue;
        int index=order.current(),position=bookmarkPosition,repeat=order.repeat();
        boolean shuffle=order.shuffle();
        long token=++bookmarkGeneration;
        lastBookmark=SystemClock.elapsedRealtime();
        // Keep only the newest waiting bookmark behind any write already in progress.
        storage.removeCallbacksAndMessages(bookmarkToken);
        storage.postAtTime(()->{
            try{
                List<TrackRef> refs=new ArrayList<>(rows.size());
                for(MediaItem item:rows)refs.add(MediaPersistence.ref(item));
                if(MediaPersistence.queue(this,new PlaybackSnapshot(refs,index,position,shuffle,repeat)))return;
            }catch(RuntimeException unavailable){/* Report only a still-current failure. */}
            worker.post(()->{
                if(!closing&&token==bookmarkGeneration){
                    error="Cannot save playback queue";
                    publish(false);
                }
            });
        },bookmarkToken,SystemClock.uptimeMillis());
    }
    private void commandInternal(String action){
        if(PAUSE.equals(action))pauseInternal(true);
        else if(STOP.equals(action))stopInternal();
        else if(TOGGLE.equals(action)){if(wantPlay)pauseInternal(true);else playInternal();}
        else if(PLAY.equals(action))playInternal();
        else if(NEXT.equals(action)){bookmarkPosition=0;if(order.next(false)>=0)selectCurrent();else idle();}
        else if(PREVIOUS.equals(action)){if(ready&&state.position>3000)seekInternal(0);else{bookmarkPosition=0;if(order.previous()>=0)selectCurrent();else idle();}}
    }
    private void selectCurrent(){if(restoredStopped){publish(false);persistQueue();idle();}else loadCurrent();}
    private void releasePlayer(){
        worker.removeCallbacks(tick);effects.release();effectNotice="";if(player!=null){player.release();player=null;}preparing=false;ready=false;
    }
    private void loadCurrent(){
        worker.removeCallbacks(expire);releasePlayer();error="";MediaItem item=current();if(item==null){idle();return;}
        try{item=MediaLibrary.audio(this,MediaPersistence.ref(item));List<MediaItem> updated=new ArrayList<>(queue);updated.set(order.current(),item);queue=updated;}
        catch(java.io.IOException|IllegalArgumentException unavailable){failed("Track missing or unreadable. Refresh library or remove it from the playlist.");return;}
        wantPlay=true;resumeAfterFocus=false;lastBookmark=SystemClock.elapsedRealtime();
        try{
            player=new MediaPlayer();
            player.setAudioAttributes(attributes);
            player.setWakeMode(this,PowerManager.PARTIAL_WAKE_LOCK);
            player.setOnPreparedListener(this::prepared);
            player.setOnCompletionListener(value->{
                if(value!=player)return;
                bookmarkPosition=0;
                if(order.next(true)>=0)loadCurrent();
                else{wantPlay=false;seekInternal(0);pauseInternal(true);}
            });
            player.setOnErrorListener((value,what,extra)->{
                if(value==player)failed("Cannot play this recording ("+what+"/"+extra+")");
                return true;
            });
            player.setOnSeekCompleteListener(value->{if(value==player){publish(false);persistQueue();}});
            preparing=true;
            publish(true);
            player.setDataSource(this,item.uri);
            player.prepareAsync();
            persistQueue();
        }catch(java.io.IOException|RuntimeException unavailable){
            failed("Cannot open audio: "+unavailable.getClass().getSimpleName());
        }
    }
    private void prepared(MediaPlayer value){
        if(value!=player)return;
        preparing=false;
        ready=true;
        // Android 9-11 can throw NO_INIT if routing is enabled before the
        // native player has a source. Effects can still work without route events.
        if(Build.VERSION.SDK_INT>=28){
            try{
                value.addOnRoutingChangedListener(route->{
                    if(route==player&&ready)updateSound();
                },worker);
            }catch(RuntimeException unsupported){
                // Optional on vendor media stacks. Apply effects on start as usual.
            }
        }
        if(ducked)value.setVolume(.2f,.2f);
        if(bookmarkPosition>0)seekInternal(bookmarkPosition);
        if(wantPlay)playInternal();else publish(true);
    }
    private void abandonFocus(){
        hasFocus=false;
        try{if(audio!=null)audio.abandonAudioFocusRequest(focus);}
        catch(RuntimeException ignored){/* Audio service is no longer available. */}
    }
    private boolean acquireFocus(){
        if(hasFocus)return true;
        hasFocus=audio!=null&&audio.requestAudioFocus(focus)==AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
        return hasFocus;
    }
    private void playInternal(){
        worker.removeCallbacks(expire);
        if(current()==null){idle();return;}
        restoredStopped=false;
        wantPlay=true;resumeAfterFocus=false;
        if(player==null){loadCurrent();return;}
        if(preparing){publish(true);return;}
        if(!ready)return;
        if(!foreground){try{promote();}catch(RuntimeException failure){failed("Playback service unavailable");return;}}
        try{
            if(!acquireFocus()){error="Audio is in use by another app";pauseInternal(true);return;}
        }catch(RuntimeException unavailable){failed("Cannot obtain audio focus");return;}
        try{error="";player.start();updateSound();worker.removeCallbacks(tick);worker.post(tick);publish(true);}catch(RuntimeException failure){failed("Audio playback failed");}
    }
    private void pauseInternal(boolean abandon){
        if(current()==null&&error.isEmpty()){wantPlay=false;idle();return;}
        wantPlay=false;if(abandon)resumeAfterFocus=false;
        if(player!=null&&ready)try{if(player.isPlaying())player.pause();}catch(RuntimeException ignored){}
        worker.removeCallbacks(tick);
        if(abandon){abandonFocus();}
        if(ducked&&player!=null){try{player.setVolume(1f,1f);}catch(RuntimeException ignored){}ducked=false;}
        publish(true);
        persistQueue();
        if(abandon){worker.removeCallbacks(expire);worker.postDelayed(expire,10*60*1000);}
    }
    private void focusChanged(int change){
        if(change==AudioManager.AUDIOFOCUS_GAIN){hasFocus=true;if(ducked&&player!=null){player.setVolume(1f,1f);ducked=false;}if(resumeAfterFocus)playInternal();}
        else if(change==AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK){if(player!=null&&ready){player.setVolume(.2f,.2f);ducked=true;}}
        else if(change==AudioManager.AUDIOFOCUS_LOSS_TRANSIENT){boolean resume=wantPlay;hasFocus=false;pauseInternal(false);resumeAfterFocus=resume;}
        else if(change==AudioManager.AUDIOFOCUS_LOSS){hasFocus=false;pauseInternal(true);}
    }
    private void seekInternal(long position){
        if(player!=null&&ready)try{player.seekTo(Math.max(0,Math.min(position,player.getDuration())),MediaPlayer.SEEK_CLOSEST);}catch(RuntimeException ignored){}
        publish(false);
    }
    private void failed(String reason){error=reason;releasePlayer();pauseInternal(true);}
    private void stopInternal(){worker.removeCallbacks(expire);releasePlayer();restoredStopped=true;bookmarkPosition=0;wantPlay=false;pauseInternal(true);worker.removeCallbacks(expire);idle();}
    private void idle(){if(foreground){stopForeground(STOP_FOREGROUND_REMOVE);foreground=false;}getSystemService(NotificationManager.class).cancel(NOTICE);stopSelf();}
    private final Runnable expire=()->{if(!wantPlay&&!preparing){releasePlayer();restoredStopped=true;idle();}};
    private final Runnable tick=new Runnable(){@Override public void run(){publish(false);if(wantPlay&&ready)worker.postDelayed(this,1000);}};
    private void publish(boolean notify){
        int position=bookmarkPosition,duration=0;boolean playing=false;
        if(player!=null&&ready)try{position=player.getCurrentPosition();duration=player.getDuration();playing=player.isPlaying();}catch(RuntimeException ignored){}
        bookmarkPosition=position;
        queueIndex=order.current();queueLength=queue.size();
        MediaItem item=current();state=new State(item,playing,preparing,order.shuffle(),order.repeat(),position,duration,error);
        int playback=!error.isEmpty()?PlaybackState.STATE_ERROR:preparing?PlaybackState.STATE_BUFFERING:playing?PlaybackState.STATE_PLAYING:item==null?PlaybackState.STATE_NONE:PlaybackState.STATE_PAUSED;
        PlaybackState.Builder builder=new PlaybackState.Builder().setActions(PlaybackState.ACTION_PLAY|PlaybackState.ACTION_PAUSE|PlaybackState.ACTION_PLAY_PAUSE|PlaybackState.ACTION_SKIP_TO_NEXT|PlaybackState.ACTION_SKIP_TO_PREVIOUS|PlaybackState.ACTION_SEEK_TO|PlaybackState.ACTION_STOP)
            .setState(playback,position,playing?1f:0f,SystemClock.elapsedRealtime());
        if(!error.isEmpty())builder.setErrorMessage(error);
        // Keep optional system updates independent of the player and its error
        // handler. Retrying a failed notification via failed() can kill the worker.
        try{session.setPlaybackState(builder.build());}
        catch(RuntimeException unavailable){android.util.Log.w("SonyPlayback","Session state unavailable");}
        if(playing&&SystemClock.elapsedRealtime()-lastBookmark>=5000)persistQueue();
        if(notify){
            if(item!=null)try{
                session.setMetadata(new MediaMetadata.Builder()
                    .putString(MediaMetadata.METADATA_KEY_TITLE,item.title)
                    .putString(MediaMetadata.METADATA_KEY_ARTIST,item.artist)
                    .putString(MediaMetadata.METADATA_KEY_ALBUM,item.album)
                    .putLong(MediaMetadata.METADATA_KEY_DURATION,duration>0?duration:item.duration).build());
            }catch(RuntimeException unavailable){android.util.Log.w("SonyPlayback","Session metadata unavailable");}
            try{getSystemService(NotificationManager.class).notify(NOTICE,notification());}
            catch(RuntimeException unavailable){android.util.Log.w("SonyPlayback","Notification update unavailable");}
        }
    }
    private boolean handleButton(KeyEvent key){
        if(key==null)return false;
        String action;
        switch(key.getKeyCode()){
            case KeyEvent.KEYCODE_HEADSETHOOK:case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:action=TOGGLE;break;
            case KeyEvent.KEYCODE_MEDIA_PLAY:action=PLAY;break;
            case KeyEvent.KEYCODE_MEDIA_PAUSE:action=PAUSE;break;
            case KeyEvent.KEYCODE_MEDIA_NEXT:action=NEXT;break;
            case KeyEvent.KEYCODE_MEDIA_PREVIOUS:action=PREVIOUS;break;
            case KeyEvent.KEYCODE_MEDIA_STOP:action=STOP;break;
            default:return false;
        }
        if(key.getAction()==KeyEvent.ACTION_DOWN&&key.getRepeatCount()==0)startPlaybackService(action);return true;
    }
    static void mediaButton(KeyEvent key){SonyPlaybackService service=active;if(service!=null)service.worker.post(()->service.handleButton(key));}
    @Override public void onDestroy(){
        active=null;try{unregisterReceiver(noisy);}catch(IllegalArgumentException ignored){}
        worker.post(()->{
            publish(false);
            persistQueue();
            closing=true;
            releasePlayer();
            abandonFocus();
            session.setActive(false);
            session.release();
            // The final bookmark is due now. Drain it without blocking the main looper.
            storageThread.quitSafely();
            try{storageThread.join();}catch(InterruptedException stopped){Thread.currentThread().interrupt();}
            thread.quitSafely();
        });
        super.onDestroy();
    }
}
