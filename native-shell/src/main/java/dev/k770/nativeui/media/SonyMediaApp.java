package dev.k770.nativeui.media;

import android.Manifest;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import dev.k770.nativeui.SonyApp;
import dev.k770.nativeui.SonyUi;
import dev.k770.nativeui.SonyEditor;
import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Original-resource Canvas media surfaces with local Android media engines. */
public final class SonyMediaApp implements SonyApp {
    public static final int PERMISSION_AUDIO=7730,PERMISSION_IMAGES=7731,PERMISSION_VIDEO=7732,PERMISSION_RECORD=7733,PERMISSION_NOTICES=7734;
    private enum Page{MUSIC,FIND,RESULTS,TRACKS,ARTISTS,ALBUMS,GROUP,STOCK,NOW,DETAILS,PLAY_MODE,STEREO,EQUALIZER,APPEND,PLAYLISTS,PLAYLIST,PLAYLIST_ADD,PLAYLIST_NAME,PLAYLIST_DELETE,PLAYLIST_REMOVE,PLAYLIST_SORT,RECORDER,RECORDINGS,IMAGES,IMAGE,VIDEOS,RADIO,TRACK_ID}
    private final SonyUi ui;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService io=Executors.newSingleThreadExecutor(r->new Thread(r,"Sony media IO"));
    private final NativeRecorder recorder;
    private final TrackIdPanel trackId;
    private RadioPanel radio;
    private final TrackFinder finder;
    private Page searchOrigin;
    private Bundle restoreAfterLoad;
    private int searchRow,resultRow;
    private Page page=Page.MUSIC;
    private List<MediaItem> audio=Collections.emptyList(),images=Collections.emptyList(),videos=Collections.emptyList(),shown=Collections.emptyList(),recordings=Collections.emptyList();
    private List<String> groups=Collections.emptyList();
    private boolean loading,bound,destroyed,visible,recording,recordBusy;
    private int selected,generation,bitmapGeneration,scroll;
    private long recordStarted;
    private String entry="MediaPlayer",status="",groupName="",artKey="";
    private Bitmap picture,cover;
    private SonyPlaybackService.LocalBinder playback;
    private PlaylistModel playlists=new PlaylistModel();
    private PlaybackSnapshot savedQueue=PlaybackSnapshot.empty();
    private final SonyEditor playlistName=new SonyEditor();
    private String playlistId="",pendingAction,lastSavedPlaylists="";
    private int playlistTrack,pendingIndex;
    private boolean renamePlaylist,stateLoaded,playlistBusy,queueBusy;
    private List<MediaItem> pendingRows;
    private final Paint pixels=new Paint();
    private final Map<String,String> labels=new HashMap<>();
    private static final String[] MUSIC={"Sony Ericsson","Now playing","Artists","Tracks","Playlists"};
    private final MusicLibraryView library;
    private final NowPlayingView playerView;
    private final MusicLabels musicLabels;
    private final MusicOptions options;
    private final EqualizerView equalizer;
    private MusicSound sound;
    private int preset,band,artistIndex,albumIndex,priorRow,playlistRow;
    private int[] draft;
    private List<MediaItem> artistRows=Collections.emptyList();
    private List<String> artists=Collections.emptyList();
    private MediaItem details,append;
    private Page prior;
    private final LinkedHashMap<String,TrackRef> marked=new LinkedHashMap<>();
    private boolean ringtones,suggestedName;
    private int previewIndex;
    private static List<MediaItem> builtins(){
        return Arrays.asList(MediaLibrary.stock(0),MediaLibrary.stock(1),MediaLibrary.stock(2));
    }
    private String t(String key){return musicLabels.t(key);}
    private static List<String> titles(List<MediaItem> items){
        // The LCD reads at most seven rows. Do not copy a phone's entire library per frame.
        return new AbstractList<String>(){
            @Override public int size(){return items.size();}
            @Override public String get(int index){return items.get(index).title;}
        };
    }
    private List<String> categories(List<MediaItem> items,boolean artist){
        TreeSet<String> unique=new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for(MediaItem item:items)unique.add(artist?item.artist:item.album);
        List<String> rows=new ArrayList<>();rows.add(t("All"));rows.addAll(unique);
        return rows;
    }
    private static List<MediaItem> filter(List<MediaItem> sources,List<String> categories,int index,boolean artist){
        if(index==0)return sources;
        List<MediaItem> matches=new ArrayList<>();
        for(MediaItem item:sources)if(categories.get(index).equalsIgnoreCase(artist?item.artist:item.album))matches.add(item);
        return matches;
    }
    private final ServiceConnection connection=new ServiceConnection(){
        @Override public void onServiceConnected(ComponentName name,IBinder service){
            playback=(SonyPlaybackService.LocalBinder)service;
            if(pendingRows!=null){List<MediaItem> rows=pendingRows;int index=pendingIndex;pendingRows=null;start(rows,index);}
            else if(pendingAction!=null){String action=pendingAction;pendingAction=null;command(action);}
            ui.invalidate();
        }
        @Override public void onServiceDisconnected(ComponentName name){
            playback=null;pendingRows=null;pendingAction=null;
            if(bound){try{ui.activity.unbindService(this);}catch(IllegalArgumentException ignored){}bound=false;}
            status="Audio service disconnected. Press Play to reconnect.";ui.invalidate();
        }
    };
    public SonyMediaApp(SonyUi ui){this(ui,new SongLibrary(ui.activity),new SongMic(ui.activity));}
    SonyMediaApp(SonyUi ui,SongLibrary songs,SongMic mic){
        trackId=new TrackIdPanel(ui,new TrackIdPanel.Host(){
            public void play(MediaItem item){
                entry="MediaPlayer";page=Page.TRACKS;selected=0;
                shown=Collections.singletonList(item);status="";
                start(shown,0);ui.invalidate();
            }
            public void exit(){leave();}
        },songs,mic);
        this.ui=ui;recorder=new NativeRecorder(ui.activity);pixels.setFilterBitmap(false);
        finder=new TrackFinder(ui,io);
        library=new MusicLibraryView(ui);playerView=new NowPlayingView(ui);musicLabels=new MusicLabels(ui);
        options=new MusicOptions(ui);equalizer=new EqualizerView(ui);sound=MusicSound.read(ui.activity);
        playlistName.maximum=80;loadSavedMusic();
    }
    @Override public String appId(){return "media";}
    @Override public boolean requiresSoftkeyTap(){return page==Page.RADIO&&radio.requiresSoftkeyTap();}
    @Override public boolean needsContinuousRedraw(){return page==Page.NOW||page==Page.RECORDER;}
    private void connect(){connect(true);}
    private void connect(boolean create){if(!bound){try{bound=ui.activity.bindService(new Intent(ui.activity,SonyPlaybackService.class),connection,create?Context.BIND_AUTO_CREATE:0);if(!bound&&create)status="Audio service unavailable";}catch(RuntimeException failure){status="Audio service unavailable";}}}
    private void loadSavedMusic(){io.execute(()->{PlaylistModel model=MediaPersistence.playlists(ui.activity);PlaybackSnapshot queue=MediaPersistence.queue(ui.activity);main.post(()->{if(destroyed)return;playlists=model;lastSavedPlaylists=model.encode();savedQueue=queue;playlistId=model.selected();stateLoaded=true;if(model.malformed||queue.malformed)status="Saved music data unavailable";else if("Loading playlists…".equals(status))status="";ui.invalidate();});});}
    @Override public boolean open(String originalEntryId,Bundle arguments){
        switch(originalEntryId){
            case "MusicRecognition":case "TrackID":page=Page.TRACK_ID;break;
            case "MediaPlayer":page=arguments!=null&&arguments.getBoolean("nowPlaying")&&SonyPlaybackService.running()?Page.NOW:Page.MUSIC;break;
            case "MediaPlayer_Video":page=Page.VIDEOS;break;
            case "SoundRecorder":page=Page.RECORDER;break;
            case "FMRadio":page=Page.RADIO;break;
            case "PictureEditor":case "LatestPicture":page=Page.IMAGES;break;
            default:return false;
        }
        clearSearch();
        if(page==Page.TRACK_ID)trackId.open();else trackId.close();
        if(page==Page.RADIO){
            if(radio==null)radio=new RadioPanel(ui,io);
            radio.open();
        }else if(radio!=null)radio.pause();
        if(recording)stopRecording();
        generation++;bitmapGeneration++;entry=originalEntryId;previewIndex=0;selected=page==Page.MUSIC?1:0;scroll=0;
        pendingRows=null;pendingAction=null;options.close();append=details=null;marked.clear();
        audio=Collections.singletonList(MediaLibrary.stock(0));shown=artistRows=Collections.emptyList();
        artists=groups=Collections.emptyList();status="";loading=false;visible=true;
        if(SonyPlaybackService.running())connect(false);
        if(page==Page.MUSIC)load(MediaLibrary.AUDIO);
        else if(page==Page.VIDEOS)load(MediaLibrary.VIDEO);
        else if(page==Page.IMAGES)load(MediaLibrary.IMAGES);
        else if(page==Page.RECORDER)loadRecordings();
        main.removeCallbacks(refresh);main.post(refresh);ui.invalidate();return true;
    }
    private String label(String english){
        String cached=labels.get(english);if(cached!=null)return cached;
        try{cached=ui.text(english);}catch(IOException missing){cached=english;}labels.put(english,cached);return cached;
    }
    private String titleSymbol(String symbol,String fallback){try{return ui.label(symbol);}catch(IOException unavailable){return label(fallback);}}
    private String permission(int kind){
        if(Build.VERSION.SDK_INT<33)return Manifest.permission.READ_EXTERNAL_STORAGE;
        return kind==MediaLibrary.AUDIO?Manifest.permission.READ_MEDIA_AUDIO:kind==MediaLibrary.IMAGES?Manifest.permission.READ_MEDIA_IMAGES:Manifest.permission.READ_MEDIA_VIDEO;
    }
    private boolean allowed(String permission){return ui.activity.checkSelfPermission(permission)==PackageManager.PERMISSION_GRANTED;}
    private void requestLibrary(int kind){
        String permission=permission(kind);if(allowed(permission)){load(kind);return;}
        ui.activity.requestPermissions(new String[]{permission},kind==MediaLibrary.AUDIO?PERMISSION_AUDIO:kind==MediaLibrary.IMAGES?PERMISSION_IMAGES:PERMISSION_VIDEO);
    }
    private void load(int kind){
        if(!allowed(permission(kind))){
            if(kind==MediaLibrary.AUDIO)audio=Collections.singletonList(MediaLibrary.stock(0));
            status="Allow access to device media. Press Allow to continue.";loading=false;ui.invalidate();return;}
        int token=++generation;loading=true;status="Loading…";ui.invalidate();
        io.execute(()->{
            try{List<MediaItem> result=Collections.unmodifiableList(MediaLibrary.query(ui.activity.getContentResolver(),kind));
                main.post(()->{if(destroyed||token!=generation)return;
                    loading=false;
                    if(!allowed(permission(kind))){status="Media permission denied";ui.invalidate();return;}
                    if(kind!=MediaLibrary.AUDIO)selected=0;status=result.isEmpty()?"No media found":"";
                    if(kind==MediaLibrary.AUDIO){
                        List<MediaItem> rows=new ArrayList<>(result);
                        rows.add(MediaLibrary.stock(0));audio=Collections.unmodifiableList(rows);status="";
                        if(page==Page.TRACKS)shown=audio;
                        if(restoreAfterLoad!=null&&visible)restoreFind(restoreAfterLoad);
                    }
                    else if(kind==MediaLibrary.IMAGES){images=result;if("LatestPicture".equals(entry)&&!images.isEmpty()){page=Page.IMAGE;decodePicture();}}
                    else videos=result;ui.invalidate();});
            }catch(RuntimeException unavailable){main.post(()->{if(destroyed||token!=generation)return;loading=false;status="Media unavailable. Use Allow to grant access, or refresh.";ui.invalidate();});}
        });
    }
    public void interruptTrackId(){if(page==Page.TRACK_ID)trackId.interrupt();else if(page==Page.RADIO)radio.interrupt();}
    @Override public void activityResult(int request,int result,Intent data){
        if(page==Page.TRACK_ID)trackId.picked(request,result,data);
    }
    @Override public void permissionResult(int request,String[] permissions,int[] grants){
        if(page==Page.TRACK_ID){trackId.permission(request);return;}
        if(request==PERMISSION_AUDIO||request==PERMISSION_IMAGES||request==PERMISSION_VIDEO){
            int kind=request==PERMISSION_AUDIO?MediaLibrary.AUDIO:request==PERMISSION_IMAGES?MediaLibrary.IMAGES:MediaLibrary.VIDEO;
            if(kind==MediaLibrary.AUDIO&&page!=Page.MUSIC)return;
            if(allowed(permission(kind)))load(kind);else{status="Media permission denied. Press Allow to retry.";ui.invalidate();}
        }else if(request==PERMISSION_RECORD){status=allowed(Manifest.permission.RECORD_AUDIO)?"Microphone allowed. Press Record to start.":"Microphone permission denied.";ui.invalidate();}
        else if(request==PERMISSION_NOTICES){status="Use Play to start playback.";ui.invalidate();}
    }
    private final Runnable refresh=new Runnable(){@Override public void run(){
        if(destroyed||!visible)return;
        if(page==Page.NOW&&playback!=null){SonyPlaybackService.State s=playback.state();String key=s.item==null?"":s.item.uri.toString();
            if(!key.equals(artKey)){artKey=key;cover=null;if(s.item!=null){MediaItem item=s.item;io.execute(()->{Bitmap value=MediaLibrary.art(ui.activity,item);main.post(()->{if(!destroyed&&key.equals(artKey)){cover=value;ui.invalidate();}else if(value!=null)value.recycle();});});}}
        }
        // Library loads and TrackID progress already invalidate on delivery.
        // Preserve the artwork poll when a TrackID result opens Now playing.
        if(page==Page.NOW||recording)ui.invalidate();
        main.postDelayed(this,500);
    }};
    @Override public void draw(Canvas canvas)throws IOException{
        ui.background(canvas);
        if(page==Page.TRACK_ID){trackId.draw(canvas);return;}
        switch(page){
            case MUSIC:
                library.draw(canvas,t("Music player"),translated(MUSIC),MusicLibraryView.ROOT_ICONS,selected,t("Open"),
                        allowed(permission(MediaLibrary.AUDIO))?"Refresh":t("Allow"));break;
            case FIND:finder.editor(canvas);break;
            case RESULTS:finder.results(canvas,library,selected);break;
            case TRACKS:case STOCK:case GROUP:
                library.draw(canvas,page==Page.TRACKS?t("Tracks"):page==Page.STOCK?"Sony Ericsson":groupName,
                    titles(shown),new int[]{MusicLibraryView.TRACK},selected,t("Play"),t("More"));break;
            case ARTISTS:
                library.draw(canvas,t("Artists"),artists,new int[]{MusicLibraryView.ARTIST},selected,t("Open"),t("More"));break;
            case ALBUMS:
                library.draw(canvas,artists.get(artistIndex),groups,new int[]{MusicLibraryView.ALBUM},selected,t("Open"),t("More"));break;
            case NOW:drawNow(canvas);break;
            case PLAY_MODE:
                SonyPlaybackService.State s=playbackState();
                equalizer.mode(canvas,s.shuffle,s.repeat,selected);break;
            case STEREO:equalizer.stereo(canvas,sound.stereo);break;
            case EQUALIZER:equalizer.draw(canvas,preset,draft,band);break;
            case DETAILS:scroll=library.info(canvas,details,scroll);break;
            case PLAYLISTS:case APPEND:
                library.draw(canvas,t("Playlists"),playlistNames(),new int[]{MusicLibraryView.PLAYLIST},selected,
                    t(selected==0?"Add":page==Page.APPEND?"Select":"Open"),page==Page.APPEND?"":t("More"));break;
            case PLAYLIST:drawPlaylist(canvas,selected);break;
            case PLAYLIST_ADD:drawPlaylistAdd(canvas);break;
            case PLAYLIST_NAME:ui.playlistEditor(canvas,playlistName,t("OK"),t("Cancel"));break;
            case PLAYLIST_DELETE:case PLAYLIST_REMOVE:case PLAYLIST_SORT:drawPlaylistPopup(canvas);break;
            case VIDEOS:drawItems(canvas,titleSymbol("MENU_VIDEO_PLAYER_TXT","Video player"),videos);break;
            case IMAGES:drawItems(canvas,titleSymbol("MENU_PICTURE_EDITOR_TXT","Pictures"),images);break;
            case IMAGE:
                ui.title(canvas,label("Pictures"));if(picture!=null)fit(canvas,picture,new RectF(0,63,240,265));else ui.centered(canvas,status.isEmpty()?"Loading…":status,150,18,ui.artwork.color("Text"));
                if(selected<images.size())line(canvas,images.get(selected).title,283,18);ui.softkeys(canvas,label("Open"),label("Back"));break;
            case RECORDER:drawRecorder(canvas);break;
            case RECORDINGS:drawItems(canvas,label("Recordings"),recordings);break;
            case RADIO:radio.draw(canvas);return;
        }
        if(options.visible()){options.draw(canvas);return;}
        if("MediaPlayer".equals(entry)){
            if(!status.isEmpty()&&page!=Page.NOW&&!status.startsWith("Allow access")){
                Paint bar=new Paint();bar.setColor(0xe0202030);canvas.drawRect(0,262,240,290,bar);
                ui.centered(canvas,status,282,14,Color.WHITE);
            }
            return;
        }
        if(!playlistPage()&&!status.isEmpty()&&page!=Page.NOW&&page!=Page.RECORDER&&page!=Page.IMAGE&&page!=Page.RADIO){
            // A provider state is shown in the original theme, never an Android dialog.
            int save=canvas.save();canvas.clipRect(0,65,240,289);
            if(loading||currentCount()==0||status.startsWith("Playback")||status.startsWith("Audio service"))ui.message(canvas,label("Info"),status,scroll,loading?"":label("Allow"),label("Back"));canvas.restoreToCount(save);
            if(!loading&&currentCount()==0)ui.softkeys(canvas,label("Allow"),label("Back"));

        }
    }
    private void drawItems(Canvas c,String title,List<MediaItem> rows)throws IOException{List<String> names=new ArrayList<>(rows.size());for(MediaItem item:rows)names.add(item.title);ui.list(c,title,names,selected,label("Open"),label("Back"));}
    private boolean playlistPage(){return page==Page.PLAYLISTS||page==Page.PLAYLIST||page==Page.APPEND||page==Page.PLAYLIST_ADD||page==Page.PLAYLIST_NAME||page==Page.PLAYLIST_DELETE||page==Page.PLAYLIST_REMOVE||page==Page.PLAYLIST_SORT;}
    private String playlistTitle(){PlaylistModel.Playlist p=playlists.get(playlistId);return p==null?label("Playlists"):p.name;}
    private List<String> playlistNames(){List<String> rows=new ArrayList<>();rows.add(t("New playlist"));for(PlaylistModel.Playlist p:playlists.playlists())rows.add(p.name);return rows;}
    private void drawPlaylist(Canvas c,int row)throws IOException{
        PlaylistModel.Playlist p=playlists.get(playlistId);
        List<String> names=new ArrayList<>();
        if(p!=null)for(TrackRef track:p.tracks)names.add(track.title);
        library.draw(c,playlistTitle(),names,null,row,t(names.isEmpty()?"Add":"Play"),t("More"));
    }
    private MediaItem addItem(int row){
        return ringtones?MediaLibrary.stock(row+1):row==0?null:audio.get(row-1);
    }
    private void drawPlaylistPopup(Canvas c)throws IOException{
        int save=c.save();c.clipRect(0,28,240,290);
        if(prior==Page.PLAYLISTS)library.draw(c,t("Playlists"),playlistNames(),new int[]{MusicLibraryView.PLAYLIST},priorRow,"","");
        else drawPlaylist(c,priorRow);
        c.restoreToCount(save);
        int dim=ui.artwork.color("Popup_dim");
        pixels.setColor(dim==Color.WHITE?0x68d8e8d8:0x68000000|(dim&0xffffff));
        c.drawRect(0,28,240,290,pixels);
        pixels.setColor(Color.WHITE);
        if(page==Page.PLAYLIST_SORT){
            // files-recovery-a 090 crops the body in screen coordinates, one row higher.
            save=c.save();c.clipRect(13,44,228,80);
            c.drawBitmap(ui.artwork.icon(60669),13,44,null);
            ui.centered(c,t("Sort by"),68,22,0xff181818);
            c.restoreToCount(save);
            save=c.save();c.clipRect(13,81,226,271);
            c.drawBitmap(ui.artwork.icon(60635),0,63,null);
            c.clipRect(13,81,217,271);
            c.drawBitmap(ui.artwork.icon(60636),13,86+31*selected,null);
            for(int i=0;i<2;i++)ui.text(c,t(i==0?"Artist":"Title"),17,110+31*i,25,i==selected?Color.WHITE:0xff292929);
            Paint line=new Paint();line.setColor(0xff292929);c.drawRect(64,164,168,165,line);
            c.restoreToCount(save);ui.softkeys(c,t("Select"),"");
        }else{
            c.drawBitmap(ui.artwork.themeImage("Popup_image"),13,41,null);
            String question=t(page==Page.PLAYLIST_DELETE?"Delete playlist?":"Delete from playlist?");
            List<String> lines=ui.wrap(question,25,194);
            int y=166-15*(lines.size()-1);
            for(String line:lines){ui.centered(c,line,y,25,ui.artwork.color("Popup_text"));y+=29;}
            ui.softkeys(c,t("Yes"),t("No"));
        }
    }
    private boolean checked(MediaItem item){
        if(item!=null)return marked.containsKey(item.uri.toString());
        return checked(MediaLibrary.stock(1))&&checked(MediaLibrary.stock(2));
    }
    private void drawPlaylistAdd(Canvas c)throws IOException{
        ui.title(c,"");
        String title=t(ringtones?"Ringtones":"Add media");
        Paint ink=new Paint();ink.setTypeface(ui.artwork.regular);ink.setTextSize(22);
        int start=Math.max(4,Math.round((209-ink.measureText(title))/2));
        c.drawBitmap(ui.artwork.icon(60012),start,35,null);
        ui.text(c,title,start+31,58,22,ui.artwork.color("Title_text"));
        int first=Math.max(0,selected-6),count=currentCount();
        for(int i=first;i<count&&i<first+7;i++){
            int y=64+31*(i-first);
            MediaItem item=addItem(i);
            if(i==selected)c.drawBitmap(ui.artwork.themeImage("Highlight_small_image"),null,new Rect(15,y,215,y+32),null);
            c.drawBitmap(ui.artwork.icon(item==null?59954:59930),4,y+4,null);
            boolean bundled=item!=null&&"android.resource".equals(item.uri.getScheme());
            if(bundled)c.drawBitmap(ui.artwork.icon(59952),31,y+4,null);
            String name=item==null?t("Ringtones"):item.title;
            c.drawBitmap(ui.artwork.icon(checked(item)?58916:58912),202,y+4,null);
            int x=bundled?57:31,pan=i==selected?ui.rowPan(i,name,25,201-x):0;
            int saved=c.save();c.clipRect(x,y,201,y+31);
            ui.text(c,name,x-pan,y+24,25,ui.artwork.color(i==selected?"Highlight_text":"Text"));c.restoreToCount(saved);
        }
        if(count<7){
            int y=80+31*count;ink.setColor(ui.artwork.color("Text"));c.drawRect(57,y,175,y+1,ink);
        }else if(count>7){
            int height=Math.max(9,224*7/count),top=65+first*(224-height)/(count-7);
            ink.setColor(ui.artwork.color("Scrollbar_slider"));c.drawRect(232,top,239,top+height,ink);
        }
        MediaItem focus=addItem(selected);
        ui.softkeys(c,t(focus==null?"Open":checked(focus)?"Unmark":"Mark"),
                marked.isEmpty()?(focus==null?t("Mark"):""):t("Add"));
    }
    private SonyPlaybackService.State playbackState(){
        if(playback!=null)return playback.state();
        MediaItem item=savedQueue.index<0?null:MediaPersistence.item(savedQueue.tracks.get(savedQueue.index));
        return new SonyPlaybackService.State(item,false,false,savedQueue.shuffle,savedQueue.repeat,savedQueue.position,
                item==null?0:(int)Math.min(Integer.MAX_VALUE,item.duration),savedQueue.malformed?"Saved queue unavailable":"");
    }
    private List<String> translated(String[] values){
        List<String> out=new ArrayList<>();
        for(String value:values)out.add(t(value));
        return out;
    }
    private int preview(){return Math.min(previewIndex,Math.max(0,audio.size()-1));}
    private MediaItem currentItem(){
        if(page==Page.RESULTS)return selected<finder.hits().size()?finder.hits().get(selected):null;
        if(page==Page.PLAYLIST){
            PlaylistModel.Playlist p=playlists.get(playlistId);
            if(p==null||p.tracks.isEmpty())return null;
            TrackRef ref=p.tracks.get(selected);
            for(MediaItem item:audio)if(item.uri.toString().equals(ref.uri))return item;
            return MediaPersistence.item(ref);
        }
        if(page==Page.NOW){
            MediaItem item=playbackState().item;
            return item!=null?item:audio.isEmpty()?null:audio.get(preview());
        }
        return selected<shown.size()?shown.get(selected):null;
    }
    private void drawNow(Canvas c)throws IOException{
        SonyPlaybackService.State s=playbackState();
        MediaItem item=s.item==null?currentItem():s.item;
        int index=playback==null?savedQueue.index:playback.index();
        int count=playback==null?savedQueue.tracks.size():playback.count();
        if(s.item==null){count=audio.size();index=preview();}
        String notice=!s.error.isEmpty()?s.error:status;
        if(notice.isEmpty()&&playback!=null)notice=playback.effectNotice();
        int icon=sound.manual?60689:new int[]{60691,60688,60693,60692}[sound.preset];
        playerView.draw(c,item==null?"":item.title,item==null?"":item.artist,item==null?"":item.album,
                item!=null&&item.uri.toString().equals(artKey)?cover:null,index,count,s.position,
                s.duration>0?s.duration:item==null?0:item.duration,s.playing,s.preparing,s.shuffle,s.repeat,icon,notice);
    }
    private void drawRecorder(Canvas c)throws IOException{
        String title=titleSymbol("MENU_VOICE_MEMO_TXT","Record sound");ui.title(c,title);
        Bitmap icon=ui.artwork.icon("ENTERTAINMENT_MENU_SOUNDRECORDER_ICN");c.drawBitmap(icon,(240-icon.getWidth())/2f,80,pixels);
        ui.centered(c,recording?label("Recording"):label("Record sound"),150,22,ui.artwork.color("Text"));
        ui.centered(c,recording?time(SystemClock.elapsedRealtime()-recordStarted):"Press Record to start",180,20,ui.artwork.color("Text"));
        List<String> lines=ui.wrap(status,16,230);for(int i=0;i<Math.min(3,lines.size());i++)ui.text(c,lines.get(i),5,215+i*19,16,ui.artwork.color("Text"));
        ui.text(c,"Down: saved recordings",5,280,16,ui.artwork.color("Text"));ui.softkeys(c,recordBusy?"…":label(recording?"Stop":"Record"),label("Back"));
    }
    private void line(Canvas canvas,String text,int y,int size)throws IOException{int saved=canvas.save();canvas.clipRect(3,y-size,237,y+5);ui.centered(canvas,text,y,size,ui.artwork.color("Text"));canvas.restoreToCount(saved);}
    private void fit(Canvas c,Bitmap bitmap,RectF box){float scale=Math.min(box.width()/bitmap.getWidth(),box.height()/bitmap.getHeight());float w=bitmap.getWidth()*scale,h=bitmap.getHeight()*scale;RectF target=new RectF(box.centerX()-w/2,box.centerY()-h/2,box.centerX()+w/2,box.centerY()+h/2);c.drawBitmap(bitmap,null,target,pixels);}
    private static String time(long millis){long seconds=Math.max(0,millis)/1000;return String.format(Locale.ROOT,"%d:%02d",seconds/60,seconds%60);}
    private int currentCount(){
        switch(page){
            case MUSIC:return MUSIC.length;
            case PLAYLISTS:case APPEND:return playlists.playlists().size()+1;
            case PLAYLIST_SORT:case PLAY_MODE:return 2;
            case PLAYLIST:return playlists.get(playlistId)==null?0:playlists.get(playlistId).tracks.size();
            case PLAYLIST_ADD:return ringtones?2:audio.size()+1;
            case RESULTS:return finder.hits().size();
            case STOCK:case TRACKS:case GROUP:return shown.size();
            case ARTISTS:return artists.size();
            case ALBUMS:return groups.size();
            case VIDEOS:return videos.size();
            case IMAGES:case IMAGE:return images.size();
            case RECORDINGS:return recordings.size();
            default:return 0;
        }
    }
    private void root(int index){
        clearSearch();
        shown=artistRows=Collections.emptyList();
        artists=groups=Collections.emptyList();
        page=Page.MUSIC;selected=index;status="";append=details=null;marked.clear();
    }
    private void now(){page=Page.NOW;selected=0;status="";}
    private void push(Page target){prior=page;priorRow=selected;selected=scroll=0;page=target;status="";}
    private void pop(){page=prior;selected=priorRow;scroll=0;append=null;}
    private void more(){
        switch(page){
            case MUSIC:requestLibrary(MediaLibrary.AUDIO);break;
            case NOW:options.open("Settings","File","Minimize");break;
            case ARTISTS:case ALBUMS:options.open("Now playing","Refresh library");break;
            case TRACKS:
                options.open("Now playing","Information","Add to playlist","Send","Find");break;
            case RESULTS:
                if(finder.hits().isEmpty())editFind();
                else options.open("Information","Add to playlist","Send","Find");
                break;
            case STOCK:case GROUP:
                options.open("Now playing","Information","Add to playlist","Send");break;
            case PLAYLISTS:
                if(selected>0){playlistId=playlists.playlists().get(selected-1).id;options.open("Now playing","Rename","Delete playlist");}
                else options.open("Now playing");
                break;
            case PLAYLIST:
                if(currentCount()==0)options.open("Now playing","Add media","Rename","Delete playlist");
                else options.open("Now playing","Add media","Information","Sort by","Send","Delete","Move up","Move down");
                break;
            default:back();
        }
    }
    private void choose(String command){
        if(command.isEmpty())return;
        status="";
        switch(command){
            case "Find":
                if(page==Page.RESULTS)editFind();else beginFind();
                break;
            case "Now playing":now();break;
            case "Information":
                details=currentItem();if(details!=null)push(Page.DETAILS);break;
            case "Play mode":page=Page.PLAY_MODE;selected=0;break;
            case "Equalizer":
                page=Page.EQUALIZER;preset=sound.preset;draft=sound.levels.clone();band=sound.manual?0:-1;break;
            case "Stereo widening":page=Page.STEREO;break;
            case "Minimize":leave();break;
            case "Stop":command(SonyPlaybackService.STOP);break;
            case "Refresh library":root(2);requestLibrary(MediaLibrary.AUDIO);break;
            case "Send":
                MediaItem item=currentItem();
                if(item==null||!"content".equals(item.uri.getScheme())){status="Only Android library tracks can be shared.";break;}
                Intent share=new Intent(Intent.ACTION_SEND).setType("audio/*").putExtra(Intent.EXTRA_STREAM,item.uri)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                share.setClipData(ClipData.newRawUri("Track",item.uri));
                try{ui.activity.startActivity(Intent.createChooser(share,t("Send")));}
                catch(RuntimeException denied){status="Sharing unavailable";}
                break;
            case "Add to playlist":
                if(!stateLoaded||playlistBusy)return;
                append=currentItem();if(append!=null)push(Page.APPEND);break;
            default:playlistAction(command);
        }
    }
    private void playlistAction(String action){
        if(playlistBusy||!stateLoaded)return;
        PlaylistModel.Playlist list=playlists.get(playlistId);
        if(list==null)return;
        playlistTrack=selected;
        switch(action){
            case "Add media":beginAdd();break;
            case "Rename":suggestedName=false;renamePlaylist=true;playlistName.set(list.name);push(Page.PLAYLIST_NAME);break;
            case "Delete playlist":push(Page.PLAYLIST_DELETE);break;
            case "Delete":case "Delete from playlist":push(Page.PLAYLIST_REMOVE);break;
            case "Move up":case "Move down":
                int target=selected+("Move up".equals(action)?-1:1);
                if(target>=0&&target<list.tracks.size()){
                    playlists.move(playlistId,selected,target);selected=target;persistPlaylists();
                }
                break;
            case "Sort by":push(Page.PLAYLIST_SORT);break;
        }
    }
    private void beginAdd(){marked.clear();ringtones=false;page=Page.PLAYLIST_ADD;selected=0;}
    private void addMarked(){
        if(playlistBusy||marked.isEmpty())return;
        PlaylistModel.Playlist p=playlists.get(playlistId);
        if(p==null)return;
        try{
            int total=p.tracks.size();
            Set<String> existing=new HashSet<>();
            for(TrackRef track:p.tracks)existing.add(track.uri);
            for(String uri:marked.keySet())if(!existing.contains(uri))total++;
            if(total>MediaStateCodec.MAX_TRACKS){status="Playlist limit reached";return;}
            for(TrackRef track:marked.values())playlists.add(playlistId,track);
            marked.clear();page=Page.PLAYLIST;selected=p.tracks.size()<total?p.tracks.size():0;
            if(total==p.tracks.size())status="Already in playlist";
            else persistPlaylists();
        }catch(IllegalArgumentException error){status=error.getMessage();}
    }
    private void sound(MusicSound next){
        sound=next;sound.save(ui.activity);
        if(playback!=null)playback.soundChanged();
    }
    private void adjust(int key){
        if(key==BACK){now();return;}
        if(key==RSK){
            if(band<0){band=0;draft=sound.manual?sound.levels.clone():EqualizerView.preset(0);}
            else{band=-1;draft=EqualizerView.preset(preset);}
        }else if(key==LSK||key==SELECT){
            sound(new MusicSound(band<0?preset:0,draft,band>=0,sound.stereo));now();
        }else if(band>=0){
            if(key==LEFT||key==RIGHT)band=Math.floorMod(band+(key==RIGHT?1:-1),5);
            else if(key==UP||key==DOWN)draft[band]=Math.max(0,Math.min(EqualizerView.MAX,draft[band]+(key==UP?1:-1)));
        }else if(key==UP||key==DOWN){
            preset=Math.floorMod(preset+(key==UP?-1:1),4);draft=EqualizerView.preset(preset);
        }
    }
    private boolean canFind(){
        return page==Page.MUSIC||page==Page.TRACKS||page==Page.GROUP||page==Page.STOCK
                ||page==Page.ARTISTS||page==Page.ALBUMS;
    }
    private void clearSearch(){
        finder.close();
        restoreAfterLoad=null;
        searchOrigin=null;
    }
    private void beginFind(){
        if(!canFind()||loading)return;
        pendingRows=null;
        pendingAction=null;
        searchOrigin=page;
        searchRow=selected;
        finder.begin(page==Page.TRACKS||page==Page.GROUP||page==Page.STOCK?shown:audio);
        editFind();
    }
    private void editFind(){
        pendingRows=null;
        finder.edit();
        selected=0;
        page=Page.FIND;
        status="";
    }
    private void findKey(int key,int unicode,int repeat){
        if(key==BACK||key==RSK)back();
        else if(key==SELECT||key==LSK){
            status="";
            search(null);
        }else finder.key(key,unicode,repeat);
    }
    private static int locate(List<MediaItem> rows,String uri){
        for(int i=0;i<rows.size();i++)if(rows.get(i).uri.toString().equals(uri))return i;
        return -1;
    }
    private void search(String restoreUri){
        finder.submit(()->{
            int target=restoreUri==null?0:locate(finder.hits(),restoreUri);
            if(target<0){
                editFind();
                status="Track unavailable";
            }else{
                selected=target;
                page=Page.RESULTS;
            }
            ui.invalidate();
        },()->{status="Search unavailable";ui.invalidate();});
    }
    private void saveFind(Bundle state){
        finder.save(state);
        state.putString("findScope",searchOrigin.name());
        state.putInt("findRow",searchRow);
        if(searchOrigin==Page.ARTISTS||searchOrigin==Page.ALBUMS||searchOrigin==Page.GROUP){
            int artist=searchOrigin==Page.ARTISTS?searchRow:artistIndex;
            if(artist>0)state.putString("findArtist",artists.get(artist));
            int album=searchOrigin==Page.ARTISTS?0:searchOrigin==Page.ALBUMS?searchRow:albumIndex;
            if(album>0)state.putString("findAlbum",groups.get(album));
        }
        if((searchOrigin==Page.GROUP||searchOrigin==Page.STOCK||searchOrigin==Page.TRACKS)
                &&searchRow<shown.size())state.putString("findParent",shown.get(searchRow).uri.toString());
        if(page==Page.RESULTS&&selected<finder.hits().size())
            state.putString("findSelected",finder.hits().get(selected).uri.toString());
    }
    private void restoreFind(Bundle state){
        restoreAfterLoad=null;
        if(!visible||page!=Page.MUSIC)return;
        Page scope;
        try{scope=Page.valueOf(state.getString("findScope",""));}
        catch(IllegalArgumentException invalid){return;}
        int row=0;
        switch(scope){
            case MUSIC:row=Math.max(0,Math.min(MUSIC.length-1,state.getInt("findRow")));break;
            case TRACKS:shown=audio;break;
            case STOCK:shown=builtins();break;
            case ARTISTS:case ALBUMS:case GROUP:
                artists=categories(audio,true);
                artistIndex=state.containsKey("findArtist")?artists.indexOf(state.getString("findArtist")):0;
                if(artistIndex<0)return;
                row=artistIndex;
                if(scope==Page.ARTISTS)break;
                artistRows=filter(audio,artists,artistIndex,true);
                groups=categories(artistRows,false);
                albumIndex=state.containsKey("findAlbum")?groups.indexOf(state.getString("findAlbum")):0;
                if(albumIndex<0)return;
                row=albumIndex;
                if(scope==Page.ALBUMS)break;
                groupName=groups.get(albumIndex);
                shown=filter(artistRows,groups,albumIndex,false);
                break;
            default:return;
        }
        if(state.containsKey("findParent"))row=Math.max(0,locate(shown,state.getString("findParent")));
        page=scope;
        selected=row;
        beginFind();
        finder.restore(state);
        if("RESULTS".equals(state.getString("page")))search(state.getString("findSelected"));
        ui.invalidate();
    }
    @Override public boolean key(int key,int unicode,int repeat){
        restoreAfterLoad=null;
        if(page==Page.RADIO){
            if(key==END||key==BACK&&radio.homeVisible())return false;
            radio.key(key,unicode,repeat);return true;
        }
        if(page==Page.TRACK_ID){trackId.key(key,unicode,repeat);return true;}
        if(repeat!=0&&key!=UP&&key!=DOWN&&key!=LEFT&&key!=RIGHT&&page!=Page.PLAYLIST_NAME)return true;
        if(key==END){leave();return true;}
        if(options.visible()){
            if(repeat==0||key==UP||key==DOWN)choose(options.key(key));
            ui.invalidate();return true;
        }
        if(page==Page.FIND){
            findKey(key,unicode,repeat);
            ui.invalidate();return true;
        }
        if((canFind()||page==Page.RESULTS)&&!loading&&repeat==0
                &&(Character.isLetterOrDigit(unicode)||unicode=='*')){
            if(page==Page.RESULTS)editFind();else beginFind();
            finder.key(key,unicode,0);
            ui.invalidate();return true;
        }
        if(page==Page.RESULTS){
            if(key==CLEAR){
                editFind();finder.key(key,0,repeat);ui.invalidate();return true;
            }
            if(key==UP||key==DOWN||key==RSK){
                if(pendingRows!=null){pendingRows=null;status="";}
                if(key!=RSK)finder.invalidateSelection();
            }
            if((key==SELECT||key==LSK||key==RSK)&&!finder.presented())return true;
        }
        if(page==Page.EQUALIZER){adjust(key);ui.invalidate();return true;}
        if(page==Page.DETAILS){
            if(key==UP||key==DOWN)scroll=Math.max(0,scroll+(key==UP?-1:1));
            else if(key==BACK||key==LSK||key==SELECT||key==RSK)pop();
            ui.invalidate();return true;
        }
        if(key==BACK){back();return true;}
        if(key==RSK){
            if(repeat==0){
                if(page==Page.PLAYLIST_ADD){
                    if(!marked.isEmpty())addMarked();
                    else if(addItem(selected)==null){
                        for(int i=1;i<=2;i++){
                            MediaItem track=MediaLibrary.stock(i);
                            marked.put(track.uri.toString(),MediaPersistence.ref(track));
                        }
                    }
                }
                else more();
            }
            ui.invalidate();return true;
        }
        if(page==Page.PLAYLIST_NAME){
            if((key==SELECT||key==LSK)&&repeat==0)savePlaylistName();
            else{
                if(suggestedName&&unicode>=32&&key!=CLEAR)playlistName.set("");
                suggestedName=false;
                playlistName.key(key,unicode,repeat);
            }
            ui.invalidate();return true;
        }
        if(page==Page.PLAYLIST_DELETE||page==Page.PLAYLIST_REMOVE){
            if((key==SELECT||key==LSK)&&repeat==0&&!playlistBusy){
                if(page==Page.PLAYLIST_DELETE){
                    playlists.delete(playlistId,true);playlistId="";page=Page.PLAYLISTS;selected=0;
                }else{
                    playlists.remove(playlistId,playlistTrack);page=Page.PLAYLIST;
                    selected=Math.min(playlistTrack,Math.max(0,currentCount()-1));
                }
                status="";persistPlaylists();
            }
            ui.invalidate();return true;
        }
        if(key==CLEAR&&page==Page.PLAYLIST&&currentCount()>0){playlistAction("Delete from playlist");ui.invalidate();return true;}
        if(page==Page.NOW){
            // A second Play must not replace a queue that is still resolving.
            if(playback!=null&&playback.queuePending())return true;
            if(key==LSK||key==SELECT){
                if(playbackState().item==null&&!audio.isEmpty())start(audio,preview());
                else command(SonyPlaybackService.TOGGLE);
            }else if(key==LEFT||key==RIGHT){
                if(playbackState().item==null&&!audio.isEmpty())previewIndex=(preview()+(key==LEFT?audio.size()-1:1))%audio.size();
                else if(repeat==0)command(key==LEFT?SonyPlaybackService.PREVIOUS:SonyPlaybackService.NEXT);
            }else if(key==UP||key==DOWN){if(playback!=null)playback.seek(key==UP?5000:-5000);}
            else if(unicode=='#'||unicode=='*')changePlaybackMode(unicode=='#');
            ui.invalidate();return true;
        }
        if(page==Page.RECORDER){
            if((key==SELECT||key==LSK)&&repeat==0)record();
            else if(key==DOWN&&!recording&&!recordBusy){page=Page.RECORDINGS;selected=0;loadRecordings();}
            ui.invalidate();return true;
        }
        if(page==Page.IMAGE){
            if(key==LEFT||key==RIGHT){int count=images.size();if(count>0){selected=(selected+(key==RIGHT?1:count-1))%count;decodePicture();}}
            ui.invalidate();return true;
        }
        if((key==LEFT||key==RIGHT)&&(page==Page.TRACKS||page==Page.GROUP||page==Page.RESULTS
                ||page==Page.ARTISTS||page==Page.ALBUMS)){
            if(pendingRows!=null){pendingRows=null;status="";}
            int last=Math.max(0,currentCount()-1);
            selected=Math.max(0,Math.min(last,selected+(key==RIGHT?7:-7)));
            if(page==Page.RESULTS)finder.invalidateSelection();
        }else if(key==UP||key==DOWN){int count=currentCount();if(count>0)selected=(selected+(key==DOWN?1:count-1))%count;else scroll=Math.max(0,scroll+(key==DOWN?1:-1));}
        else if((key==SELECT||key==LSK)&&repeat==0)activate();
        else return false;
        ui.invalidate();return true;
    }
    private void activate(){
        if(loading&&page!=Page.MUSIC)return;
        if(page==Page.MUSIC){
            if(!stateLoaded||loading)return;
            status="";
            switch(selected){
                case 0:page=Page.STOCK;shown=builtins();selected=0;break;
                case 1:now();break;
                case 2:page=Page.ARTISTS;artists=categories(audio,true);selected=artists.size()>1?1:0;break;
                case 3:page=Page.TRACKS;shown=audio;selected=0;break;
                case 4:page=Page.PLAYLISTS;selected=0;break;
            }
            return;
        }
        if(page==Page.PLAY_MODE){changePlaybackMode(selected==0);return;}
        if(page==Page.STEREO){sound(new MusicSound(sound.preset,sound.levels,sound.manual,!sound.stereo));return;}
        if(page==Page.PLAYLISTS||page==Page.APPEND){
            if(!stateLoaded||playlistBusy)return;
            if(selected==0){
                renamePlaylist=false;suggestedName=true;playlistName.set(nextPlaylistName());
                if(page==Page.APPEND)page=Page.PLAYLIST_NAME;
                else push(Page.PLAYLIST_NAME);
            }else if(page==Page.APPEND){
                String target=playlists.playlists().get(selected-1).id;
                try{
                    boolean added=playlists.add(target,MediaPersistence.ref(append));
                    pop();if(added)persistPlaylists();else status="Already in playlist";
                }catch(IllegalArgumentException ex){status=ex.getMessage();}
            }else{
                playlistRow=selected;playlistId=playlists.playlists().get(selected-1).id;
                playlists.select(playlistId);page=Page.PLAYLIST;selected=0;status="";persistPlaylists();
            }
            return;
        }
        if(page==Page.PLAYLIST){
            if(currentCount()==0)beginAdd();else playPlaylist(selected);
            return;
        }
        if(page==Page.PLAYLIST_SORT){
            if(!playlistBusy){
                if(selected==0)playlists.sortByArtist(playlistId);else playlists.sortByTitle(playlistId);
                page=Page.PLAYLIST;selected=0;status="";persistPlaylists();
            }
            return;
        }
        if(page==Page.PLAYLIST_ADD){
            MediaItem item=addItem(selected);
            if(item==null){ringtones=true;selected=0;return;}
            String key=item.uri.toString();
            if(marked.remove(key)==null)marked.put(key,MediaPersistence.ref(item));
            return;
        }
        if(page==Page.ARTISTS){
            artistIndex=selected;artistRows=filter(audio,artists,selected,true);groups=categories(artistRows,false);
            page=Page.ALBUMS;selected=groups.size()>1?1:0;return;
        }
        if(page==Page.ALBUMS){
            albumIndex=selected;shown=filter(artistRows,groups,selected,false);groupName=groups.get(selected);
            page=Page.GROUP;selected=0;return;
        }
        if(page==Page.RESULTS){
            if(finder.hits().isEmpty())editFind();
            else{resultRow=selected;start(finder.hits(),selected);}
            return;
        }
        if(page==Page.TRACKS||page==Page.GROUP||page==Page.STOCK||page==Page.RECORDINGS){
            List<MediaItem> rows=page==Page.RECORDINGS?recordings:shown;
            if(selected<rows.size())start(rows,selected);
            return;
        }
        if(page==Page.IMAGES){if(images.isEmpty()){requestLibrary(MediaLibrary.IMAGES);return;}page=Page.IMAGE;decodePicture();return;}
        if(page==Page.VIDEOS){
            if(videos.isEmpty()){requestLibrary(MediaLibrary.VIDEO);return;}
            MediaItem item=videos.get(selected);command(SonyPlaybackService.PAUSE);
            ui.activity.startActivity(new Intent(ui.activity,SonyVideoActivity.class).setData(item.uri).putExtra("title",item.title));return;
        }
    }
    private String nextPlaylistName(){
        String base=t("My playlist"),name=base;
        Set<String> names=new HashSet<>();
        for(PlaylistModel.Playlist p:playlists.playlists())names.add(p.name.toLowerCase(Locale.ROOT));
        for(int i=2;names.contains(name.toLowerCase(Locale.ROOT));i++)name=base+" "+i;
        return name;
    }
    private void savePlaylistName(){
        if(!stateLoaded||playlistBusy)return;
        try{
            if(renamePlaylist){playlists.rename(playlistId,playlistName.text);pop();}
            else{
                String id=playlists.create(playlistName.text);
                if(append!=null){playlists.add(id,MediaPersistence.ref(append));pop();}
                else{
                    playlistId=id;playlistRow=playlists.playlists().size();
                    if(allowed(permission(MediaLibrary.AUDIO))||!audio.isEmpty())beginAdd();
                    else{page=Page.PLAYLIST;selected=0;}
                }
            }
            playlistName.commit();status="";persistPlaylists();
        }catch(IllegalArgumentException invalid){status=invalid.getMessage();}
    }
    private void persistPlaylists(){
        playlistBusy=true;String encoded;
        try{encoded=playlists.encode();}catch(RuntimeException failure){playlistBusy=false;playlistSaveFailed();return;}
        // Snapshot before crossing threads; subsequent UI mutations cannot change the pending write.
        io.execute(()->{boolean saved;try{saved=MediaPersistence.playlists(ui.activity,PlaylistModel.decode(encoded));}catch(RuntimeException failure){saved=false;}final boolean success=saved;main.post(()->{playlistBusy=false;if(!destroyed){if(success)lastSavedPlaylists=encoded;else playlistSaveFailed();ui.invalidate();}});});
    }
    private void playlistSaveFailed(){options.close();append=null;marked.clear();playlists=PlaylistModel.decode(lastSavedPlaylists);playlistId=playlists.selected();if(playlistPage()){page=Page.PLAYLISTS;selected=0;}status="Cannot save playlists. Changes were not saved.";}
    private void playPlaylist(int index){PlaylistModel.Playlist p=playlists.get(playlistId);if(p==null||p.tracks.isEmpty())return;List<MediaItem> rows=new ArrayList<>();for(TrackRef ref:p.tracks)rows.add(MediaPersistence.item(ref));start(rows,Math.max(0,Math.min(index,rows.size()-1)));}
    private void start(List<MediaItem> rows,int index){
        if(queueBusy){status="Saving playback settings. Press Play again.";return;}
        if(rows.size()>MediaStateCodec.MAX_TRACKS){
            int first=PlaybackOrder.queueStart(rows.size(),index);
            rows=rows.subList(first,first+MediaStateCodec.MAX_TRACKS);
            index-=first;
        }
        if(playback==null){
            pendingRows=new ArrayList<>(rows);pendingIndex=index;pendingAction=null;status="Connecting...";connect();
            if(!bound)pendingRows=null;
            return;
        }
        if(Build.VERSION.SDK_INT>=33&&!allowed(Manifest.permission.POST_NOTIFICATIONS)&&!ui.activity.getPreferences(Context.MODE_PRIVATE).getBoolean("sony-notification-requested",false)){
            ui.activity.getPreferences(Context.MODE_PRIVATE).edit().putBoolean("sony-notification-requested",true).apply();
            ui.activity.requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},PERMISSION_NOTICES);return;
        }
        try{playback.queue(rows,index);page=Page.NOW;status="";}catch(RuntimeException failure){status="Playback unavailable: "+failure.getClass().getSimpleName();}
    }
    private void command(String action){
        if(queueBusy){status="Saving playback settings. Press Play again.";return;}
        if(playback==null){
            if(savedQueue.index<0)return;
            if(SonyPlaybackService.PLAY.equals(action)||SonyPlaybackService.TOGGLE.equals(action)||SonyPlaybackService.NEXT.equals(action)||SonyPlaybackService.PREVIOUS.equals(action)){pendingAction=action;connect();}return;
        }
        try{playback.command(action);}catch(RuntimeException failure){status="Playback service unavailable";}
    }
    private void changePlaybackMode(boolean shuffle){
        if(playback!=null){if(shuffle)playback.shuffle();else if(page==Page.PLAY_MODE)playback.loop();else playback.repeat();return;}
        if(bound){status="Audio service connecting. Try again.";return;}
        if(!stateLoaded||queueBusy)return;PlaybackSnapshot previous=savedQueue;
        savedQueue=new PlaybackSnapshot(previous.tracks,previous.index,previous.position,shuffle?!previous.shuffle:previous.shuffle,shuffle?previous.repeat:page==Page.PLAY_MODE?PlaybackOrder.toggleLoop(previous.repeat):(previous.repeat+1)%3);
        PlaybackSnapshot updated=savedQueue;queueBusy=true;
        io.execute(()->{boolean saved;try{saved=MediaPersistence.queue(ui.activity,updated);}catch(RuntimeException failure){saved=false;}final boolean success=saved;
            main.post(()->{queueBusy=false;if(!destroyed){if(!success){savedQueue=previous;status="Cannot save playback settings";}ui.invalidate();}});});
    }
    private void decodePicture(){
        int token=++bitmapGeneration;picture=null;status="";if(images.isEmpty())return;MediaItem item=images.get(selected);
        io.execute(()->{try{Bitmap value=MediaLibrary.image(ui.activity.getContentResolver(),item,480);main.post(()->{if(destroyed||token!=bitmapGeneration){value.recycle();return;}picture=value;ui.invalidate();});}
            catch(IOException|RuntimeException failure){main.post(()->{if(!destroyed&&token==bitmapGeneration){status="Cannot open this image";ui.invalidate();}});}});
    }
    private void record(){
        if(recordBusy)return;
        if(!recording&&!allowed(Manifest.permission.RECORD_AUDIO)){ui.activity.requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},PERMISSION_RECORD);return;}
        if(recording){stopRecording();return;}
        command(SonyPlaybackService.PAUSE);recordBusy=true;status="Starting microphone…";
        io.execute(()->{try{recorder.start(()->main.post(this::stopRecording));long started=recorder.started;
                main.post(()->{recordBusy=false;if(destroyed)return;recording=true;recordStarted=started;status="";if(!visible||page!=Page.RECORDER)stopRecording();ui.invalidate();});
            }catch(IOException|RuntimeException failure){main.post(()->{recordBusy=false;recording=false;status="Cannot record: "+failure.getClass().getSimpleName();ui.invalidate();});}});
    }
    private void stopRecording(){
        if(destroyed)return;
        if(recordBusy&&!recording)return;
        recordBusy=true;recording=false;
        io.execute(()->{String message;try{File saved=recorder.stop();message=saved==null?"":"Saved in app: "+saved.getName();}catch(IOException failure){message=failure.getMessage();}
            String result=message;main.post(()->{recordBusy=false;status=result;if(!destroyed){loadRecordings();ui.invalidate();}});});
    }
    private void loadRecordings(){io.execute(()->{File[] files=recorder.files();List<MediaItem> result=new ArrayList<>();for(File file:files)result.add(new MediaItem(Uri.fromFile(file),file.getName(),"Sound recorder","Recordings",0,0));main.post(()->{if(!destroyed){recordings=result;selected=Math.min(selected,Math.max(0,result.size()-1));ui.invalidate();}});});}
    private void back(){
        pendingRows=null;pendingAction=null;
        switch(page){
            case FIND:
                if(finder.busy())finder.cancel();
                else{page=searchOrigin;selected=searchRow;clearSearch();}
                break;
            case RESULTS:editFind();break;
            case MUSIC:case RECORDER:case RADIO:case VIDEOS:case IMAGES:leave();return;
            case APPEND:case DETAILS:case PLAYLIST_NAME:case PLAYLIST_DELETE:case PLAYLIST_REMOVE:case PLAYLIST_SORT:pop();break;
            case PLAYLIST_ADD:
                if(ringtones){ringtones=false;selected=0;}
                else{marked.clear();page=Page.PLAYLIST;selected=0;}
                break;
            case PLAYLIST:page=Page.PLAYLISTS;selected=Math.min(playlistRow,playlists.playlists().size());break;
            case PLAYLISTS:root(4);break;
            case PLAY_MODE:case STEREO:now();break;
            case NOW:
                if(searchOrigin!=null&&!finder.hits().isEmpty()){
                    page=Page.RESULTS;selected=resultRow;finder.invalidateSelection();
                }else if("SoundRecorder".equals(entry)){page=Page.RECORDINGS;selected=0;}
                else{root(1);if(audio.size()==1&&allowed(permission(MediaLibrary.AUDIO)))load(MediaLibrary.AUDIO);}
                break;
            case STOCK:root(0);break;
            case ARTISTS:root(2);break;
            case ALBUMS:page=Page.ARTISTS;selected=artistIndex;break;
            case GROUP:page=Page.ALBUMS;selected=albumIndex;break;
            case TRACKS:root(3);if(audio.size()==1&&allowed(permission(MediaLibrary.AUDIO)))load(MediaLibrary.AUDIO);break;
            case IMAGE:bitmapGeneration++;picture=null;page=Page.IMAGES;if("LatestPicture".equals(entry)){leave();return;}break;
            case RECORDINGS:page=Page.RECORDER;selected=0;break;
            default:root(1);break;
        }
        status="";ui.invalidate();
    }
    private void leave(){clearSearch();visible=false;pendingRows=null;pendingAction=null;generation++;bitmapGeneration++;if(recording)stopRecording();main.removeCallbacks(refresh);ui.exit();}
    @Override public void resume(){
        visible=true;
        if(restoreAfterLoad!=null&&!loading)restoreFind(restoreAfterLoad);
        if(page==Page.TRACK_ID)trackId.resume();
        if(page==Page.RADIO)radio.resume();
        if("MediaPlayer".equals(entry)&&!allowed(permission(MediaLibrary.AUDIO))&&audio.size()>1){
            options.close();root(1);audio=Collections.singletonList(MediaLibrary.stock(0));
            shown=artistRows=Collections.emptyList();artists=groups=Collections.emptyList();
        }
        if(SonyPlaybackService.running())connect(false);main.removeCallbacks(refresh);main.post(refresh);}
    @Override public void pause(){finder.cancel();if(page==Page.RADIO)radio.pause();if(page==Page.TRACK_ID)trackId.pause();visible=false;pendingRows=null;pendingAction=null;main.removeCallbacks(refresh);if(recording)stopRecording();}
    @Override public Bundle save(){
        if(restoreAfterLoad!=null)return new Bundle(restoreAfterLoad);
        Bundle b=new Bundle();
        b.putString("entry",entry);b.putString("page",page.name());b.putInt("selected",selected);
        if(page==Page.RADIO)radio.save(b);
        if((page==Page.FIND||page==Page.RESULTS)&&searchOrigin!=null)saveFind(b);
        return b;
    }
    /** Passive restore never starts playback or resumes recording. */
    @Override public void restore(Bundle state){
        if(state==null)return;
        open(state.getString("entry","MediaPlayer"),null);
        if(page==Page.RADIO)radio.restore(state);
        if(!"MediaPlayer".equals(entry))return;
        String saved=state.getString("page","");
        if("FIND".equals(saved)||"RESULTS".equals(saved)){
            if(loading)restoreAfterLoad=new Bundle(state);
            else restoreFind(state);
        }else if("NOW".equals(saved))page=Page.NOW;
        else if(saved.startsWith("PLAYLIST")){page=Page.PLAYLISTS;selected=0;}
    }
    @Override public void destroy(){
        if(radio!=null)radio.pause();
        clearSearch();trackId.destroy();destroyed=true;visible=false;generation++;bitmapGeneration++;main.removeCallbacks(refresh);
        // Serial cleanup also handles a start operation that is still in flight.
        io.execute(()->{try{recorder.stop();}catch(IOException ignored){}});io.shutdown();
        if(bound){ui.activity.unbindService(connection);bound=false;}playback=null;
    }
}
