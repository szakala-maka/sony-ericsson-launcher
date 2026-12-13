package dev.k770.nativeui.media;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.graphics.Canvas;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import static dev.k770.nativeui.SonyApp.*;
import static dev.k770.nativeui.media.SongIndex.*;
import static dev.k770.nativeui.media.SongLibrary.Track;

/** Offline TrackID. Only an explicit Start on the recording prompt can open the microphone. */
final class TrackIdPanel {
    interface Host { void play(MediaItem item); void exit(); }
    private enum Page { HOME, OPTIONS, SETUP, TRACKS, REVIEW, READY, LISTEN, PICK, BUSY, HISTORY, RESULT, ERASE, INFO }
    private static final String[] OPTIONS={"Music library","Identify file","History","Try example","Clear history","Clear library"};
    private static final String AUDIO=Build.VERSION.SDK_INT>=33?Manifest.permission.READ_MEDIA_AUDIO:Manifest.permission.READ_EXTERNAL_STORAGE;
    private static final String MIC=Manifest.permission.RECORD_AUDIO;
    private static final int ACCESS=7842;
    private static final AtomicInteger REQUESTS=new AtomicInteger(28000);
    private final SonyUi ui;
    private final Host host;
    private final SongLibrary library;
    private final SongMic mic;
    private final TrackIdView view;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor(r->new Thread(r,"Local TrackID"));
    private AtomicReference<short[]> pending=new AtomicReference<>();
    private Future<?> job;
    private Page page=Page.HOME,back=Page.HOME;
    private int epoch,option,row,scroll,elapsed,peak,completed,total,picker;
    private boolean presented,personal;
    private String message="",detail="",query="",caption="";
    private Snapshot index;
    private List<Track> songs=Collections.emptyList(),shown=Collections.emptyList();
    private final Set<String> marked=new HashSet<>();
    private final Map<String,Entry> entries=new HashMap<>();
    private String[] labels=new String[0];
    private int[] icons;
    private MediaItem result;

    TrackIdPanel(SonyUi ui,Host host,SongLibrary library,SongMic mic){
        this.ui=ui;this.host=host;this.library=library;this.mic=mic;
        view=new TrackIdView(ui);
    }
    private String t(String key){
        if("Save".equals(key)||"Mark".equals(key)||"Unmark".equals(key)){
            try{return ui.text(key);}catch(IOException missing){return key;}
        }
        return TrackIdLabels.text(ui,key);
    }
    private SongIndex store(){return new SongIndex(ui.activity);}
    private boolean allowed(String permission){return ui.activity.checkSelfPermission(permission)==android.content.pm.PackageManager.PERMISSION_GRANTED;}
    private void stop(){
        epoch++;mic.cancel();
        if(job!=null){job.cancel(true);job=null;}
        short[] abandoned=pending.getAndSet(null);
        if(abandoned!=null)Arrays.fill(abandoned,(short)0);
    }
    private void show(Page next){
        page=next;scroll=0;presented=false;ui.invalidate();
    }
    private void reset(Page next){
        stop();if(option<0)option=0;index=null;result=null;entries.clear();marked.clear();picker=0;
        personal=false;query=message=detail=caption="";row=0;
        songs=shown=Collections.emptyList();labels=new String[0];icons=null;
        show(next);
    }
    void open(){option=0;reset(Page.HOME);}
    void close(){reset(Page.HOME);}
    void destroy(){stop();worker.shutdownNow();}
    void interrupt(){
        presented=false;
        if(page==Page.LISTEN||page==Page.BUSY)reset(Page.HOME);
    }
    void pause(){if(page!=Page.PICK)close();}
    void resume(){if(page==Page.PICK&&picker==0)reset(Page.OPTIONS);access();}
    private void info(String text,Page returnTo){
        message=text;back=returnTo;show(Page.INFO);
    }
    private boolean access(){
        if(personal&&!allowed(AUDIO)){
            reset(Page.HOME);info("Music access was removed. Select the library to allow access again.",Page.HOME);return false;
        }
        if(page==Page.LISTEN&&!allowed(MIC)){
            reset(Page.HOME);info("Microphone access was removed.",Page.HOME);return false;
        }
        return true;
    }
    private boolean allow(String permission){
        if(allowed(permission))return true;
        try{ui.activity.requestPermissions(new String[]{permission},ACCESS);}
        catch(RuntimeException denied){info("Allow access in Android app settings.",Page.HOME);}
        return false;
    }
    void permission(int request){
        if(request==ACCESS){
            reset(Page.HOME);
            info("Check access, then press Start or choose a local option again.",Page.HOME);
        }
    }

    private <T> void work(String title,Callable<T> task,Consumer<T> success){
        int token=++epoch;
        message=title;detail="";completed=total=0;show(Page.BUSY);
        job=worker.submit(()->{
            try{
                T value=task.call();
                main.post(()->{
                    if(token!=epoch||!access())return;
                    job=null;success.accept(value);
                });
            }catch(Exception failure){
                main.post(()->{
                    if(token!=epoch)return;
                    Page retry=option<0?Page.HOME:Page.OPTIONS;
                    reset(retry);
                    info(failure instanceof IllegalArgumentException?
                            "No usable music. Try a clearer sample.":"Music unavailable or changed. Check access and update the library.",retry);
                });
            }
        });
    }
    private void load(int action){
        // Erasing private data does not require access to Android's music library.
        if(action<4&&!allow(AUDIO)){if(option<0)option=0;return;}
        personal=action<4;
        work("Opening library...",()->store().read(),snapshot->{
            index=snapshot;
            if(index.corrupt()&&action!=5){info("Index damaged. Choose Clear library to reset it.",Page.OPTIONS);return;}
            for(Entry item:index.tracks())entries.put(item.uri,item);
            if(action==0){
                work("Reading music...",library::songs,tracks->{
                    if(tracks.isEmpty()){info("No music found. Tracks need at least three seconds.",Page.OPTIONS);return;}
                    songs=tracks;
                    for(Track song:songs)if(entries.containsKey(song.id()))marked.add(song.id());
                    filter("");
                });
            }else if(action==4||action==5)show(Page.ERASE);
            else if(action==2){
                if(index.history().isEmpty()){info(t("History list empty"),Page.OPTIONS);return;}
                labels=new String[index.history().size()];
                for(int i=0;i<labels.length;i++){
                    Entry item=entries.get(index.history().get(i));
                    labels[i]=item.title+" - "+item.artist;
                }
                show(Page.HISTORY);
            }else if(index.tracks().isEmpty())show(Page.SETUP);
            else if(action==1)pick();
            else show(Page.READY);
        });
    }
    private void filter(String text){
        List<Track> found=new ArrayList<>();
        for(Track song:songs)if(song.search.rank(text)>=0)found.add(song);
        if(found.isEmpty())return;
        query=text;row=0;shown=found;labels=new String[shown.size()];icons=new int[shown.size()];
        for(int i=0;i<shown.size();i++)labels[i]=shown.get(i).label();
        checks();show(Page.TRACKS);
    }
    private void checks(){
        for(int i=0;i<shown.size();i++)icons[i]=marked.contains(shown.get(i).id())?58916:58912;
        ui.invalidate();
    }
    private void mark(boolean many){
        if(many){
            boolean all=true;
            for(Track song:shown)if(!marked.contains(song.id())){all=false;break;}
            if(all||marked.size()>=128){
                for(Track song:shown)marked.remove(song.id());
            }else for(Track song:shown){
                if(marked.size()==128)break;
                marked.add(song.id());
            }
        }else{
            String id=shown.get(row).id();
            if(!marked.remove(id)){
                if(marked.size()>=128){info("128 songs maximum. Unmark one first.",Page.TRACKS);return;}
                marked.add(id);
            }
        }
        checks();
    }
    private void build(){
        Snapshot before=index;
        List<Track> selection=new ArrayList<>();
        for(Track song:songs)if(marked.contains(song.id()))selection.add(song);
        Map<String,Entry> prior=new HashMap<>(entries);
        int token=epoch+1;
        work("Indexing music...",()->{
            List<Entry> next=new ArrayList<>();
            Set<String> kept=new HashSet<>();
            for(int i=0;i<selection.size();i++){
                SongLibrary.check();
                if(!allowed(AUDIO))throw new IOException();
                Track song=selection.get(i);int position=i;
                main.post(()->{
                    if(token!=epoch)return;
                    completed=position;total=selection.size();detail=song.item.title;ui.invalidate();
                });
                try{
                    Entry old=prior.get(song.id()),item=library.index(song,old);
                    next.add(item);if(item==old)kept.add(item.uri);
                }catch(IOException|IllegalArgumentException skipped){SongLibrary.check();}
            }
            if(next.isEmpty())throw new IOException();
            List<String> history=new ArrayList<>(before.history());history.retainAll(kept);
            SongLibrary.check();
            if(!allowed(AUDIO))throw new IOException();
            return store().save(before,next,history);
        },saved->{
            reset(Page.HOME);
            info("Indexed "+saved.tracks().size()+" of "+selection.size()+(selection.size()==1?" track.\n":" tracks.\n")+
                    (saved.tracks().size()<selection.size()?"Skipped unavailable or unsuitable audio.\n":"")+
                    "Press Start to identify music.",Page.HOME);
        });
    }
    private void erase(){
        Snapshot before=index;boolean all=option==5;
        work("Clearing...",()->all?store().clear(before):store().save(before,before.tracks(),Collections.emptyList()),
                saved->{reset(Page.OPTIONS);info(t("Done"),Page.OPTIONS);});
    }
    private void listen(){
        if(!allow(MIC))return;
        elapsed=peak=0;show(Page.LISTEN);int token=++epoch;
        mic.start(new SongMic.Listener(){
            public void level(int ms,int value){
                if(token!=epoch||!access())return;
                elapsed=ms;peak=value;ui.invalidate();
            }
            public void done(short[] pcm){
                if(token!=epoch||!access()){Arrays.fill(pcm,(short)0);return;}
                pending=new AtomicReference<>(pcm);identify(null);
            }
            public void failed(String reason){
                if(token!=epoch)return;
                reset(Page.HOME);info("Cannot sample music. Check the microphone and try again.",Page.HOME);
            }
        });
    }
    private void pick(){
        Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("audio/*").putExtra(Intent.EXTRA_LOCAL_ONLY,true);
        picker=REQUESTS.getAndUpdate(n->n==31999?28000:n+1);
        show(Page.PICK);
        try{ui.activity.startActivityForResult(intent,picker);}
        catch(RuntimeException unavailable){reset(Page.OPTIONS);info("No audio picker available.",Page.OPTIONS);}
    }
    void picked(int request,int code,Intent data){
        if(page!=Page.PICK||picker==0||request!=picker)return;
        picker=0;
        Uri uri=code==Activity.RESULT_OK&&data!=null?data.getData():null;
        if(uri==null||!"content".equals(uri.getScheme())||!allowed(AUDIO)){reset(Page.OPTIONS);return;}
        identify(uri);
    }
    private void identify(Uri file){
        Snapshot before=index;
        AtomicReference<short[]> sample=pending;
        work(t("Searching"),()->{
            short[] pcm=file==null?sample.getAndSet(null):library.decode(file,6);
            if(pcm==null)throw new IOException();
            byte[] fingerprint;
            try{fingerprint=SongPrint.encode(pcm);}
            finally{Arrays.fill(pcm,(short)0);}
            List<byte[]> prints=new ArrayList<>(before.tracks().size());
            for(Entry song:before.tracks())prints.add(song.print());
            int hit=SongPrint.match(fingerprint,prints);
            SongLibrary.check();
            if(hit<0)return null;
            Entry entry=before.tracks().get(hit);
            Track song=library.current(entry.uri);
            if(!song.matches(entry)||!allowed(AUDIO))throw new IOException();
            List<String> history=new ArrayList<>(before.history());
            history.remove(entry.uri);history.add(0,entry.uri);
            if(history.size()>20)history.remove(20);
            SongLibrary.check();
            store().save(before,before.tracks(),history);
            return song.item;
        },item->{
            if(item==null)info(t("No matches")+"\nOnly marked music can be recognized. Try another part of the song.",Page.HOME);
            else result(item,"Local match");
        });
    }
    private void result(MediaItem item,String source){
        result=item;caption=source;show(Page.RESULT);
    }
    private void play(){
        MediaItem item=result;
        if(!personal){close();host.play(item);return;}
        Entry identity=entries.get(item.uri.toString());
        work(t("Play"),()->{
            Track song=library.current(identity.uri);
            if(!song.matches(identity))throw new IOException();
            return song.item;
        },current->{close();host.play(current);});
    }
    private void history(){
        Entry identity=entries.get(index.history().get(row));
        work(t("History"),()->{
            Track song=library.current(identity.uri);
            if(!song.matches(identity))throw new IOException();
            return song.item;
        },current->result(current,t("History")));
    }
    private void dismiss(){
        switch(page){
            case HOME:close();host.exit();return;
            case REVIEW:show(Page.TRACKS);return;
            case INFO:
                if(back==Page.TRACKS)show(back);else reset(back);
                return;
            case RESULT:
                if(option==2&&personal){show(Page.HISTORY);return;}
                break;
            case OPTIONS:case READY:case LISTEN:case SETUP:reset(Page.HOME);return;
            default:break;
        }
        reset(Page.OPTIONS);
    }
    private String body(){
        switch(page){
            case SETUP:return "Choose music to recognize on this phone. Mark songs with Centre. Use digits to find titles or artists. * marks a group. Save to build your local library.";
            case REVIEW:return "Index "+marked.size()+(marked.size()==1?" song":" songs")+" on this phone? Up to 3 minutes each. Unmarked and unreadable tracks leave the index. Music files stay unchanged.";
            case READY:return "Listen for 6 seconds?\nCompare with "+index.tracks().size()+(index.tracks().size()==1?" local track.":" local tracks.")+" The sample is discarded. Matches stay in History.";
            case ERASE:return option==5?"Clear fingerprints and match history? Your songs stay on the phone.":"Delete all match history?";
            default:return message;
        }
    }
    void key(int key,int unicode,int repeat){
        if(!access())return;
        if(key==END){close();host.exit();return;}
        boolean move=key==UP||key==DOWN,ok=key==LSK||key==SELECT;
        if(!move&&repeat!=0)return;
        if(key==BACK||key==LEFT){dismiss();return;}
        if(key==RSK&&page!=Page.HOME&&page!=Page.TRACKS&&page!=Page.OPTIONS){dismiss();return;}
        if(page==Page.HOME){
            if(ok&&presented){option=-1;load(-1);}
            else if(key==RSK)info("Identify music from your phone. Down opens local options. Choose Music library to mark up to 128 tracks. Type digits to search. Press * to mark a group. Only the first 3 minutes are indexed. Use Start for the microphone or Identify file for the first 6 seconds of a local clip. No uploads. History keeps the last 20 distinct matches.",Page.HOME);
            else if(move||key==RIGHT||key==MENU){option=0;show(Page.OPTIONS);}
            return;
        }
        if(move){
            int d=key==DOWN?1:-1;
            if(page==Page.OPTIONS)option=Math.floorMod(option+d,OPTIONS.length);
            else if(page==Page.HISTORY||page==Page.TRACKS)row=Math.floorMod(row+d,labels.length);
            else if(page==Page.RESULT)scroll=Math.max(0,Math.min(scroll+d,
                    view.maxScroll(result.title,result.artist,result.album,caption)));
            else scroll=Math.max(0,Math.min(scroll+d,ui.wrap(body(),20,230).size()-9));
            presented=false;ui.invalidate();return;
        }
        switch(page){
            case OPTIONS:
                if(key==RSK)dismiss();
                else if(ok||key==RIGHT){
                    if(option==3)work("Testing local match...",library::example,item->result(item,"Example"));
                    else load(option);
                }
                break;
            case HISTORY:if(ok&&presented)history();break;
            case INFO:if(ok)dismiss();break;
            case SETUP:if(ok&&presented){reset(Page.OPTIONS);option=0;load(0);}break;
            case READY:if(ok&&presented)listen();break;
            case RESULT:if(ok&&presented)play();break;
            case REVIEW:if(presented&&key==LSK)build();break;
            case ERASE:if(presented&&key==LSK)erase();break;
            case TRACKS:
                if(ok&&presented)mark(false);
                else if(unicode=='*'&&presented)mark(true);
                else if(unicode>='0'&&unicode<='9'&&query.length()<20)filter(query+(char)unicode);
                else if(key==CLEAR&&!query.isEmpty())filter(query.substring(0,query.length()-1));
                else if(key==RSK||key==RIGHT){
                    if(marked.isEmpty())info("Mark at least one track. * marks up to 128. Use Clear library to remove them all.",Page.TRACKS);
                    else show(Page.REVIEW);
                }
                break;
            default:break;
        }
    }
    void draw(Canvas c)throws IOException{
        access();
        String title=t("TrackID™");
        switch(page){
            case HOME:view.home(c);break;
            case OPTIONS:
                String[] menu=OPTIONS.clone();
                for(int i=0;i<menu.length;i++)menu[i]=t(menu[i]);
                ui.securityRows(c,title,menu,new int[]{60653,62207,60649,60644,0,0},option,t("Select"),t("Back"));break;
            case BUSY:view.working(c,message,completed,total,detail);break;
            case LISTEN:view.sampling(c,elapsed,peak);break;
            case RESULT:view.result(c,result.title,result.artist,result.album,caption,scroll);break;
            case HISTORY:ui.securityRows(c,t("History"),labels,null,row,t("Open"),t("Back"));break;
            case TRACKS:
                ui.securityRows(c,(query.isEmpty()?t("Tracks"):query)+" ("+marked.size()+"/128)",labels,icons,row,
                        t(marked.contains(shown.get(row).id())?"Unmark":"Mark"),t("Save"));break;
            case REVIEW:case ERASE:ui.message(c,title,body(),scroll,t("Yes"),t("No"));break;
            case READY:ui.message(c,title,body(),scroll,t("Start"),t("Cancel"));break;
            case SETUP:ui.message(c,title,body(),scroll,t("Open"),t("Back"));break;
            case PICK:ui.message(c,title,"Select an audio clip.",0,"",t("Cancel"));break;
            default:ui.message(c,title,body(),scroll,t("OK"),"");
        }
        presented=true;
    }
}
