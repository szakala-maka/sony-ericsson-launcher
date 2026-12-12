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
    private enum Page{MUSIC,TRACKS,ARTISTS,ALBUMS,GROUP,NOW,OPTIONS,PLAYLISTS,PLAYLIST,PLAYLIST_OPTIONS,PLAYLIST_ADD,PLAYLIST_NAME,PLAYLIST_DELETE,PLAYLIST_REMOVE,PLAYLIST_SORT,RECORDER,RECORDINGS,IMAGES,IMAGE,VIDEOS,RADIO}
    private final SonyUi ui;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService io=Executors.newSingleThreadExecutor(r->new Thread(r,"Sony media IO"));
    private final NativeRecorder recorder;
    private Page page=Page.MUSIC,optionsReturn=Page.NOW;
    private List<MediaItem> audio=Collections.emptyList(),images=Collections.emptyList(),videos=Collections.emptyList(),shown=Collections.emptyList(),recordings=Collections.emptyList();
    private List<String> groups=Collections.emptyList();
    private boolean artistGroup,loading,bound,destroyed,visible,recording,recordBusy;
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
    private static final String[] MUSIC={"Tracks","Artists","Albums","Playlists","Now playing"};
    private static final String[] PLAYLIST_OPTIONS={"Play","Add media","Rename playlist","Delete playlist","Delete from playlist","Move up","Move down","Sort by"};
    private static final String[] OPTIONS={"Play / Pause","Previous track","Next track","Seek back 5 sec","Seek forward 5 sec","Shuffle","Repeat","Refresh library","Stop"};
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
    public SonyMediaApp(SonyUi ui){this.ui=ui;recorder=new NativeRecorder(ui.activity);pixels.setFilterBitmap(false);playlistName.maximum=80;loadSavedMusic();}
    @Override public String appId(){return "media";}
    private void connect(){connect(true);}
    private void connect(boolean create){if(!bound){try{bound=ui.activity.bindService(new Intent(ui.activity,SonyPlaybackService.class),connection,create?Context.BIND_AUTO_CREATE:0);if(!bound&&create)status="Audio service unavailable";}catch(RuntimeException failure){status="Audio service unavailable";}}}
    private void loadSavedMusic(){io.execute(()->{PlaylistModel model=MediaPersistence.playlists(ui.activity);PlaybackSnapshot queue=MediaPersistence.queue(ui.activity);main.post(()->{if(destroyed)return;playlists=model;lastSavedPlaylists=model.encode();savedQueue=queue;playlistId=model.selected();stateLoaded=true;if(model.malformed||queue.malformed)status="Saved music data unavailable";else if("Loading playlists…".equals(status))status="";ui.invalidate();});});}
    @Override public boolean open(String originalEntryId,Bundle arguments){
        switch(originalEntryId){
            case "MediaPlayer":page=arguments!=null&&arguments.getBoolean("nowPlaying")&&SonyPlaybackService.running()?Page.NOW:Page.MUSIC;break;
            case "MediaPlayer_Video":page=Page.VIDEOS;break;
            case "SoundRecorder":page=Page.RECORDER;break;
            case "FMRadio":page=Page.RADIO;break;
            case "PictureEditor":case "LatestPicture":page=Page.IMAGES;break;
            default:return false;
        }
        if(recording)stopRecording();
        generation++;bitmapGeneration++;entry=originalEntryId;selected=0;scroll=0;status="";loading=false;visible=true;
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
        if(!allowed(permission(kind))){status="Allow access to device media. Press Allow to continue.";loading=false;ui.invalidate();return;}
        int token=++generation;loading=true;status="Loading…";ui.invalidate();
        io.execute(()->{
            try{List<MediaItem> result=Collections.unmodifiableList(MediaLibrary.query(ui.activity.getContentResolver(),kind));
                main.post(()->{if(destroyed||token!=generation)return;loading=false;selected=0;status=result.isEmpty()?"No media found":"";
                    if(kind==MediaLibrary.AUDIO){audio=result;if(page==Page.TRACKS)shown=audio;}
                    else if(kind==MediaLibrary.IMAGES){images=result;if("LatestPicture".equals(entry)&&!images.isEmpty()){page=Page.IMAGE;decodePicture();}}
                    else videos=result;ui.invalidate();});
            }catch(RuntimeException unavailable){main.post(()->{if(destroyed||token!=generation)return;loading=false;status="Media unavailable. Use Allow to grant access, or refresh.";ui.invalidate();});}
        });
    }
    @Override public void permissionResult(int request,String[] permissions,int[] grants){
        if(request==PERMISSION_AUDIO||request==PERMISSION_IMAGES||request==PERMISSION_VIDEO){
            int kind=request==PERMISSION_AUDIO?MediaLibrary.AUDIO:request==PERMISSION_IMAGES?MediaLibrary.IMAGES:MediaLibrary.VIDEO;
            if(allowed(permission(kind)))load(kind);else{status="Media permission denied. Press Allow to retry.";ui.invalidate();}
        }else if(request==PERMISSION_RECORD){status=allowed(Manifest.permission.RECORD_AUDIO)?"Microphone allowed. Press Record to start.":"Microphone permission denied.";ui.invalidate();}
        else if(request==PERMISSION_NOTICES){status="Use Play to start playback.";ui.invalidate();}
    }
    private final Runnable refresh=new Runnable(){@Override public void run(){
        if(destroyed||!visible)return;
        if(page==Page.NOW&&playback!=null){SonyPlaybackService.State s=playback.state();String key=s.item==null?"":s.item.uri.toString();
            if(!key.equals(artKey)){artKey=key;cover=null;if(s.item!=null){MediaItem item=s.item;io.execute(()->{Bitmap value=MediaLibrary.art(ui.activity,item);main.post(()->{if(!destroyed&&key.equals(artKey)){cover=value;ui.invalidate();}else if(value!=null)value.recycle();});});}}
        }
        ui.invalidate();main.postDelayed(this,500);
    }};
    @Override public void draw(Canvas canvas)throws IOException{
        ui.background(canvas);
        switch(page){
            case MUSIC:ui.list(canvas,titleSymbol("MENU_MEDIAPLAYER_TXT","Music player"),translated(MUSIC),selected,label("Select"),label("Back"));break;
            case TRACKS:case GROUP:drawItems(canvas,page==Page.GROUP?groupName:label("Tracks"),shown);break;
            case ARTISTS:case ALBUMS:ui.list(canvas,label(page==Page.ARTISTS?"Artists":"Albums"),groups,selected,label("Select"),label("Back"));break;
            case NOW:drawNow(canvas);break;
            case OPTIONS:ui.list(canvas,label("More"),optionLabels(),selected,label("Select"),label("Back"));break;
            case PLAYLISTS:ui.list(canvas,label("Playlists"),playlistNames(),selected,label("Select"),label("Back"));playlistStatus(canvas);break;
            case PLAYLIST:drawPlaylist(canvas);break;
            case PLAYLIST_OPTIONS:ui.list(canvas,label("More"),translated(PLAYLIST_OPTIONS),selected,label("Select"),label("Back"));playlistStatus(canvas);break;
            case PLAYLIST_ADD:drawPlaylistAdd(canvas);break;
            case PLAYLIST_NAME:ui.editor(canvas,label(renamePlaylist?"Rename playlist":"New playlist"),playlistName,label("OK"),label("Cancel"));playlistStatus(canvas);break;
            case PLAYLIST_DELETE:ui.message(canvas,label("Delete playlist"),label("Delete playlist")+" \""+playlistTitle()+"\"?",scroll,label("Yes"),label("No"));break;
            case PLAYLIST_REMOVE:ui.message(canvas,label("Delete from playlist"),label("Delete from playlist")+" \""+playlistTrackTitle()+"\"?",scroll,label("Yes"),label("No"));break;
            case PLAYLIST_SORT:ui.list(canvas,label("Sort by"),translated(new String[]{"Artist","Title"}),selected,label("Select"),label("Back"));break;
            case VIDEOS:drawItems(canvas,titleSymbol("MENU_VIDEO_PLAYER_TXT","Video player"),videos);break;
            case IMAGES:drawItems(canvas,titleSymbol("MENU_PICTURE_EDITOR_TXT","Pictures"),images);break;
            case IMAGE:
                ui.title(canvas,label("Pictures"));if(picture!=null)fit(canvas,picture,new RectF(0,63,240,265));else ui.centered(canvas,status.isEmpty()?"Loading…":status,150,18,ui.artwork.color("Text"));
                if(selected<images.size())line(canvas,images.get(selected).title,283,18);ui.softkeys(canvas,label("Open"),label("Back"));break;
            case RECORDER:drawRecorder(canvas);break;
            case RECORDINGS:drawItems(canvas,label("Recordings"),recordings);break;
            case RADIO:ui.message(canvas,titleSymbol("FMR_FM_RADIO_TXT","FM radio"),"FM tuner unavailable. Android exposes no public FM tuner API and this device has no verified radio integration. No stations or reception are simulated.",scroll,"",label("Back"));break;
        }
        if(!playlistPage()&&!status.isEmpty()&&page!=Page.NOW&&page!=Page.RECORDER&&page!=Page.IMAGE&&page!=Page.RADIO){
            // A provider state is shown in the original theme, never an Android dialog.
            int save=canvas.save();canvas.clipRect(0,65,240,289);
            if(loading||currentCount()==0||status.startsWith("Playback")||status.startsWith("Audio service"))ui.message(canvas,label("Info"),status,scroll,loading?"":label("Allow"),label("Back"));canvas.restoreToCount(save);
            if(!loading&&currentCount()==0)ui.softkeys(canvas,label("Allow"),label("Back"));
            if(page==Page.MUSIC&&!loading){List<String> lines=ui.wrap(status,16,230);for(int i=0;i<Math.min(3,lines.size());i++)ui.text(canvas,lines.get(i),5,235+i*19,16,ui.artwork.color("Text"));}
        }
    }
    private void drawItems(Canvas c,String title,List<MediaItem> rows)throws IOException{List<String> names=new ArrayList<>(rows.size());for(MediaItem item:rows)names.add(item.title);ui.list(c,title,names,selected,label("Open"),label("Back"));}
    private boolean playlistPage(){return page==Page.PLAYLISTS||page==Page.PLAYLIST||page==Page.PLAYLIST_OPTIONS||page==Page.PLAYLIST_ADD||page==Page.PLAYLIST_NAME||page==Page.PLAYLIST_DELETE||page==Page.PLAYLIST_REMOVE||page==Page.PLAYLIST_SORT;}
    private String playlistTitle(){PlaylistModel.Playlist p=playlists.get(playlistId);return p==null?label("Playlists"):p.name;}
    private String playlistTrackTitle(){PlaylistModel.Playlist p=playlists.get(playlistId);return p==null||playlistTrack<0||playlistTrack>=p.tracks.size()?"":p.tracks.get(playlistTrack).title;}
    private List<String> playlistNames(){List<String> rows=new ArrayList<>();rows.add(label("New playlist"));for(PlaylistModel.Playlist p:playlists.playlists())rows.add(p.name);return rows;}
    private void playlistStatus(Canvas c)throws IOException{if(!status.isEmpty())line(c,status,286,13);}
    private void drawPlaylist(Canvas c)throws IOException{
        PlaylistModel.Playlist p=playlists.get(playlistId);List<String> names=new ArrayList<>();if(p!=null)for(TrackRef t:p.tracks)names.add(t.title);
        if(names.isEmpty())ui.message(c,playlistTitle(),label("Add media"),0,label("More"),label("Back"));
        else ui.list(c,playlistTitle(),names,selected,label("More"),label("Back"));playlistStatus(c);
    }
    private void drawPlaylistAdd(Canvas c)throws IOException{
        if(audio.isEmpty())ui.message(c,label("Add media"),status.isEmpty()?"No media found":status,scroll,label("Allow"),label("Back"));
        else{PlaylistModel.Playlist p=playlists.get(playlistId);Set<String> added=new HashSet<>();if(p!=null)for(TrackRef t:p.tracks)added.add(t.uri);List<String> rows=new ArrayList<>();for(MediaItem item:audio)rows.add((added.contains(item.uri.toString())?"✓ ":"")+item.title);ui.list(c,label("Add media"),rows,selected,label("Add"),label("Back"));playlistStatus(c);}
    }
    private SonyPlaybackService.State playbackState(){
        if(playback!=null)return playback.state();
        MediaItem item=savedQueue.index<0?null:MediaPersistence.item(savedQueue.tracks.get(savedQueue.index));
        return new SonyPlaybackService.State(item,false,false,savedQueue.shuffle,savedQueue.repeat,savedQueue.position,item==null?0:(int)Math.min(Integer.MAX_VALUE,item.duration),savedQueue.malformed?"Saved queue unavailable":"");
    }
    private List<String> translated(String[] values){List<String> out=new ArrayList<>();for(String value:values)out.add(label(value));return out;}
    private List<String> optionLabels(){List<String> result=translated(OPTIONS);SonyPlaybackService.State s=playbackState();result.set(5,label("Shuffle")+": "+label(s.shuffle?"On":"Off"));result.set(6,label("Repeat")+": "+label(repeatName(s.repeat)));return result;}
    private static String repeatName(int repeat){return repeat==PlaybackOrder.REPEAT_ALL?"All":repeat==PlaybackOrder.REPEAT_ONE?"One":"Off";}
    private void drawNow(Canvas c)throws IOException{
        ui.title(c,label("Now playing"));SonyPlaybackService.State s=playbackState();
        if(!s.error.isEmpty()){ui.message(c,label("Now playing"),s.error,scroll,label("More"),label("Back"));return;}
        if(s==null||s.item==null){ui.message(c,label("Now playing"),"Select a track from the library to play.",0,label("More"),label("Back"));return;}
        if(cover!=null)fit(c,cover,new RectF(65,65,175,166));
        else{Bitmap original=ui.artwork.icon("MEDIAPLAYER_DESKTOP_ICN");c.drawBitmap(original,(240-original.getWidth())/2f,79,pixels);}
        line(c,s.item.title,189,22);line(c,s.item.artist,212,18);line(c,s.item.album,232,16);
        int color=ui.artwork.color("Text");
        ui.centered(c,s.preparing?"Loading…":s.playing?label("Pause"):label("Play"),253,20,color);
        ui.centered(c,time(s.position)+" / "+time(s.duration>0?s.duration:s.item.duration),274,17,color);
        if(!s.error.isEmpty())line(c,s.error,285,13);else if(!status.isEmpty())line(c,status,285,13);else if(s.shuffle||s.repeat!=0)line(c,(s.shuffle?"Shuffle  ":"")+"Repeat: "+repeatName(s.repeat),287,12);
        ui.softkeys(c,label("More"),label("Back"));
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
    private int currentCount(){switch(page){case MUSIC:return MUSIC.length;case OPTIONS:return OPTIONS.length;case PLAYLISTS:return playlists.playlists().size()+1;case PLAYLIST_OPTIONS:return PLAYLIST_OPTIONS.length;case PLAYLIST_SORT:return 2;case PLAYLIST:return playlists.get(playlistId)==null?0:playlists.get(playlistId).tracks.size();case PLAYLIST_ADD:return audio.size();case TRACKS:case GROUP:return shown.size();case ARTISTS:case ALBUMS:return groups.size();case VIDEOS:return videos.size();case IMAGES:case IMAGE:return images.size();case RECORDINGS:return recordings.size();default:return 0;}}
    @Override public boolean key(int key,int unicode,int repeat){
        if(key==END){leave();return true;}
        if(key==BACK||key==RSK){back();return true;}
        if(page==Page.PLAYLIST_NAME){
            if((key==SELECT||key==LSK)&&repeat==0)savePlaylistName();else playlistName.key(key,unicode,repeat);ui.invalidate();return true;
        }
        if(page==Page.PLAYLIST_DELETE||page==Page.PLAYLIST_REMOVE){
            if((key==SELECT||key==LSK)&&repeat==0&&!playlistBusy){
                if(page==Page.PLAYLIST_DELETE){playlists.delete(playlistId,true);playlistId="";page=Page.PLAYLISTS;selected=0;}
                else{PlaylistModel.Playlist p=playlists.get(playlistId);if(p!=null&&playlistTrack>=0&&playlistTrack<p.tracks.size())playlists.remove(playlistId,playlistTrack);page=Page.PLAYLIST;selected=Math.min(playlistTrack,Math.max(0,currentCount()-1));}
                status="";persistPlaylists();
            }else if(key==UP||key==DOWN)scroll=Math.max(0,scroll+(key==DOWN?1:-1));ui.invalidate();return true;
        }
        if(page==Page.PLAYLIST&&key==LSK){playlistTrack=selected;page=Page.PLAYLIST_OPTIONS;selected=0;status="";ui.invalidate();return true;}
        if(page==Page.NOW){
            if(key==LSK){optionsReturn=page;page=Page.OPTIONS;selected=0;}
            else if(key==SELECT)command(SonyPlaybackService.TOGGLE);
            else if(key==LEFT)command(SonyPlaybackService.PREVIOUS);
            else if(key==RIGHT)command(SonyPlaybackService.NEXT);
            else if(key==UP||key==DOWN){if(playback!=null)playback.seek(key==UP?5000:-5000);}
            else if(unicode=='#'){changePlaybackMode(true);}
            else if(unicode=='*'){changePlaybackMode(false);}
            ui.invalidate();return true;
        }
        if(page==Page.RECORDER){
            if((key==SELECT||key==LSK)&&repeat==0)record();
            else if(key==DOWN&&!recording&&!recordBusy){page=Page.RECORDINGS;selected=0;loadRecordings();}
            ui.invalidate();return true;
        }
        if(page==Page.RADIO){if(key==UP)scroll=Math.max(0,scroll-1);if(key==DOWN)scroll++;ui.invalidate();return true;}
        if(page==Page.IMAGE){
            if(key==LEFT||key==RIGHT){int count=images.size();if(count>0){selected=(selected+(key==RIGHT?1:count-1))%count;decodePicture();}}
            ui.invalidate();return true;
        }
        if(key==UP||key==DOWN){int count=currentCount();if(count>0)selected=(selected+(key==DOWN?1:count-1))%count;else scroll=Math.max(0,scroll+(key==DOWN?1:-1));}
        else if((key==SELECT||key==LSK)&&repeat==0)activate();
        else return false;
        ui.invalidate();return true;
    }
    private void activate(){
        if(loading)return;
        if(page==Page.MUSIC){
            if(selected==4){page=Page.NOW;status="";return;}
            if(selected==3){page=Page.PLAYLISTS;selected=0;status=stateLoaded?"":"Loading playlists…";return;}
            if(!allowed(permission(MediaLibrary.AUDIO))){requestLibrary(MediaLibrary.AUDIO);return;}
            if(audio.isEmpty()){load(MediaLibrary.AUDIO);return;}
            if(selected==0){page=Page.TRACKS;shown=audio;}
            else{artistGroup=selected==1;page=artistGroup?Page.ARTISTS:Page.ALBUMS;TreeSet<String> values=new TreeSet<>(String.CASE_INSENSITIVE_ORDER);for(MediaItem row:audio)values.add(artistGroup?row.artist:row.album);groups=new ArrayList<>(values);}
            selected=0;status="";return;
        }
        if(page==Page.PLAYLISTS){
            if(!stateLoaded||playlistBusy)return;
            if(selected==0){renamePlaylist=false;playlistName.set("");page=Page.PLAYLIST_NAME;status="";}
            else{playlistId=playlists.playlists().get(selected-1).id;playlists.select(playlistId);page=Page.PLAYLIST;selected=0;status="";persistPlaylists();}return;
        }
        if(page==Page.PLAYLIST){playPlaylist(selected);return;}
        if(page==Page.PLAYLIST_OPTIONS){playlistOption();return;}
        if(page==Page.PLAYLIST_SORT){if(!playlistBusy){if(selected==0)playlists.sortByArtist(playlistId);else playlists.sortByTitle(playlistId);page=Page.PLAYLIST;selected=0;status="";persistPlaylists();}return;}
        if(page==Page.PLAYLIST_ADD){
            if(playlistBusy)return;if(audio.isEmpty()){requestLibrary(MediaLibrary.AUDIO);return;}
            try{status=playlists.add(playlistId,MediaPersistence.ref(audio.get(selected)))?"Added":"Already in playlist";persistPlaylists();}catch(IllegalArgumentException failure){status=failure.getMessage();}return;
        }
        if(page==Page.ARTISTS||page==Page.ALBUMS){if(groups.isEmpty())return;groupName=groups.get(selected);List<MediaItem> rows=new ArrayList<>();for(MediaItem item:audio)if(groupName.equalsIgnoreCase(artistGroup?item.artist:item.album))rows.add(item);shown=rows;page=Page.GROUP;selected=0;return;}
        if(page==Page.TRACKS||page==Page.GROUP||page==Page.RECORDINGS){List<MediaItem> rows=page==Page.RECORDINGS?recordings:shown;if(rows.isEmpty())return;start(rows,selected);return;}
        if(page==Page.IMAGES){if(images.isEmpty()){requestLibrary(MediaLibrary.IMAGES);return;}page=Page.IMAGE;decodePicture();return;}
        if(page==Page.VIDEOS){
            if(videos.isEmpty()){requestLibrary(MediaLibrary.VIDEO);return;}
            MediaItem item=videos.get(selected);command(SonyPlaybackService.PAUSE);
            ui.activity.startActivity(new Intent(ui.activity,SonyVideoActivity.class).setData(item.uri).putExtra("title",item.title));return;
        }
        if(page==Page.OPTIONS){int choice=selected;page=optionsReturn;selected=0;
            switch(choice){case 0:command(SonyPlaybackService.TOGGLE);break;case 1:command(SonyPlaybackService.PREVIOUS);break;case 2:command(SonyPlaybackService.NEXT);break;
                case 3:if(playback!=null)playback.seek(-5000);break;case 4:if(playback!=null)playback.seek(5000);break;case 5:changePlaybackMode(true);break;
                case 6:changePlaybackMode(false);break;case 7:page=Page.MUSIC;requestLibrary(MediaLibrary.AUDIO);break;case 8:command(SonyPlaybackService.STOP);break;}return;}
    }
    private void savePlaylistName(){
        if(!stateLoaded||playlistBusy)return;
        try{if(renamePlaylist)playlists.rename(playlistId,playlistName.text);else playlistId=playlists.create(playlistName.text);playlistName.commit();page=Page.PLAYLIST;selected=0;status="";persistPlaylists();}
        catch(IllegalArgumentException invalid){status=invalid.getMessage();}
    }
    private void persistPlaylists(){
        playlistBusy=true;String encoded;
        try{encoded=playlists.encode();}catch(RuntimeException failure){playlistBusy=false;playlistSaveFailed();return;}
        // Snapshot before crossing threads; subsequent UI mutations cannot change the pending write.
        io.execute(()->{boolean saved;try{saved=MediaPersistence.playlists(ui.activity,PlaylistModel.decode(encoded));}catch(RuntimeException failure){saved=false;}final boolean success=saved;main.post(()->{playlistBusy=false;if(!destroyed){if(success)lastSavedPlaylists=encoded;else playlistSaveFailed();ui.invalidate();}});});
    }
    private void playlistSaveFailed(){playlists=PlaylistModel.decode(lastSavedPlaylists);playlistId=playlists.selected();if(playlistPage()){page=Page.PLAYLISTS;selected=0;}status="Cannot save playlists. Changes were not saved.";}
    private void playPlaylist(int index){PlaylistModel.Playlist p=playlists.get(playlistId);if(p==null||p.tracks.isEmpty())return;List<MediaItem> rows=new ArrayList<>();for(TrackRef ref:p.tracks)rows.add(MediaPersistence.item(ref));start(rows,Math.max(0,Math.min(index,rows.size()-1)));}
    private void playlistOption(){
        if(playlistBusy)return;int choice=selected;PlaylistModel.Playlist p=playlists.get(playlistId);if(p==null){page=Page.PLAYLISTS;selected=0;return;}
        page=Page.PLAYLIST;selected=Math.min(playlistTrack,Math.max(0,p.tracks.size()-1));status="";
        switch(choice){
            case 0:playPlaylist(selected);break;
            case 1:page=Page.PLAYLIST_ADD;selected=0;if(!allowed(permission(MediaLibrary.AUDIO)))requestLibrary(MediaLibrary.AUDIO);else load(MediaLibrary.AUDIO);break;
            case 2:renamePlaylist=true;playlistName.set(p.name);page=Page.PLAYLIST_NAME;break;
            case 3:page=Page.PLAYLIST_DELETE;scroll=0;break;
            case 4:if(!p.tracks.isEmpty()){page=Page.PLAYLIST_REMOVE;scroll=0;}break;
            case 5:if(selected>0){playlists.move(playlistId,selected,selected-1);selected--;persistPlaylists();}break;
            case 6:if(selected+1<p.tracks.size()){playlists.move(playlistId,selected,selected+1);selected++;persistPlaylists();}break;
            case 7:page=Page.PLAYLIST_SORT;selected=0;break;
        }
    }
    private void start(List<MediaItem> rows,int index){
        if(queueBusy){status="Saving playback settings. Press Play again.";return;}
        if(playback==null){pendingRows=new ArrayList<>(rows);pendingIndex=index;pendingAction=null;status="Audio service connecting…";connect();return;}
        if(Build.VERSION.SDK_INT>=33&&!allowed(Manifest.permission.POST_NOTIFICATIONS)&&!ui.activity.getPreferences(Context.MODE_PRIVATE).getBoolean("sony-notification-requested",false)){
            ui.activity.getPreferences(Context.MODE_PRIVATE).edit().putBoolean("sony-notification-requested",true).apply();
            ui.activity.requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},PERMISSION_NOTICES);return;
        }
        try{playback.queue(rows,index);page=Page.NOW;status="";}catch(RuntimeException failure){status="Playback unavailable: "+failure.getClass().getSimpleName();}
    }
    private void command(String action){
        if(queueBusy){status="Saving playback settings. Press Play again.";return;}
        if(playback==null){
            if(SonyPlaybackService.PLAY.equals(action)||SonyPlaybackService.TOGGLE.equals(action)||SonyPlaybackService.NEXT.equals(action)||SonyPlaybackService.PREVIOUS.equals(action)){pendingAction=action;connect();}return;
        }
        try{playback.command(action);}catch(RuntimeException failure){status="Playback service unavailable";}
    }
    private void changePlaybackMode(boolean shuffle){
        if(playback!=null){if(shuffle)playback.shuffle();else playback.repeat();return;}
        if(bound){status="Audio service connecting. Try again.";return;}
        if(!stateLoaded||queueBusy)return;PlaybackSnapshot previous=savedQueue;
        savedQueue=new PlaybackSnapshot(previous.tracks,previous.index,previous.position,shuffle?!previous.shuffle:previous.shuffle,shuffle?previous.repeat:(previous.repeat+1)%3);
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
        switch(page){case MUSIC:case RECORDER:case RADIO:case VIDEOS:case IMAGES:leave();return;
            case PLAYLIST_NAME:page=renamePlaylist?Page.PLAYLIST:Page.PLAYLISTS;break;
            case PLAYLIST_DELETE:case PLAYLIST_REMOVE:case PLAYLIST_SORT:case PLAYLIST_OPTIONS:case PLAYLIST_ADD:page=Page.PLAYLIST;break;
            case PLAYLIST:page=Page.PLAYLISTS;break;
            case PLAYLISTS:page=Page.MUSIC;break;
            case NOW:page="SoundRecorder".equals(entry)?Page.RECORDINGS:Page.MUSIC;break;
            case OPTIONS:page=optionsReturn;break;
            case GROUP:page=artistGroup?Page.ARTISTS:Page.ALBUMS;break;
            case IMAGE:bitmapGeneration++;picture=null;page=Page.IMAGES;if("LatestPicture".equals(entry)){leave();return;}break;
            case RECORDINGS:page=Page.RECORDER;break;
            default:page=Page.MUSIC;break;}
        selected=0;status="";ui.invalidate();
    }
    private void leave(){visible=false;pendingRows=null;pendingAction=null;generation++;bitmapGeneration++;if(recording)stopRecording();main.removeCallbacks(refresh);ui.exit();}
    @Override public void resume(){visible=true;if(SonyPlaybackService.running())connect(false);main.removeCallbacks(refresh);main.post(refresh);}
    @Override public void pause(){visible=false;main.removeCallbacks(refresh);if(recording)stopRecording();}
    @Override public Bundle save(){Bundle b=new Bundle();b.putString("entry",entry);b.putString("page",page.name());b.putInt("selected",selected);return b;}
    @Override public void restore(Bundle state){if(state==null)return;open(state.getString("entry","MediaPlayer"),null);if("MediaPlayer".equals(entry)){String saved=state.getString("page","");if("NOW".equals(saved))page=Page.NOW;else if(saved.startsWith("PLAYLIST")){page=Page.PLAYLISTS;selected=0;}}/* Passive restore never connects a stopped audio service or resumes recording. */}
    @Override public void destroy(){
        destroyed=true;visible=false;generation++;bitmapGeneration++;main.removeCallbacks(refresh);
        // Serial cleanup also handles a start operation that is still in flight.
        io.execute(()->{try{recorder.stop();}catch(IOException ignored){}});io.shutdown();
        if(bound){ui.activity.unbindService(connection);bound=false;}playback=null;
    }
}
