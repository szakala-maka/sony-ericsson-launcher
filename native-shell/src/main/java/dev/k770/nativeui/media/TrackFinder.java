package dev.k770.nativeui.media;

import android.graphics.Canvas;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import dev.k770.nativeui.SonyEditor;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import java.util.AbstractList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import static dev.k770.nativeui.SonyApp.*;

/** A search session borrows one immutable library snapshot. No provider queries on key presses. */
final class TrackFinder {
    private final SonyUi ui;
    private final ExecutorService worker;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final SonyEditor query=new SonyEditor();
    private Future<?> task;
    private int generation;
    private List<MediaItem> source=Collections.emptyList(),hits=Collections.emptyList();
    private boolean presented;
    private final List<String> captions=new AbstractList<String>(){
        @Override public int size(){return hits.size();}
        @Override public String get(int index){
            MediaItem item=hits.get(index);
            return item.artist.isEmpty()||"Unknown artist".equals(item.artist)
                    ?item.title:item.title+" - "+item.artist;
        }
    };

    TrackFinder(SonyUi ui,ExecutorService worker){
        this.ui=ui;
        this.worker=worker;
        query.maximum=48;
    }

    private String t(String key){return TrackSearchLabels.text(ui,key);}
    boolean busy(){return task!=null;}
    List<MediaItem> hits(){return hits;}
    boolean presented(){return presented;}
    void invalidateSelection(){presented=false;}
    void begin(List<MediaItem> rows){
        close();
        source=rows;
    }
    void cancel(){
        generation++;
        if(task!=null)task.cancel(true);
        task=null;
        query.commit();
        presented=false;
    }
    void edit(){
        cancel();
        hits=Collections.emptyList();
    }
    void close(){
        edit();
        source=Collections.emptyList();
        query.set("");
        query.numeric=true;
    }
    void key(int key,int unicode,int repeat){
        if(busy())return;
        if(unicode=='*'){
            if(repeat==0){query.commit();query.numeric=!query.numeric;}
        }else if(unicode=='#'){
            if(repeat==0)query.insertText(" ");
        }else if(key==CLEAR||key==LEFT||key==RIGHT||key==UP||key==DOWN){
            query.key(key,0,repeat);
        }else if(Character.isLetterOrDigit(unicode)||unicode==' '){
            if(query.numeric){
                if(repeat==0)query.insertText(new String(Character.toChars(unicode)));
            }else query.key(key,unicode,repeat);
        }
    }
    void submit(Runnable done,Runnable failed){
        String text=query.text.trim();
        if(busy()||text.isEmpty())return;
        edit();
        int token=generation;
        List<MediaItem> snapshot=source;
        task=worker.submit(()->{
            try{
                List<MediaItem> matches=TrackSearch.find(snapshot,text);
                main.post(()->{
                    if(token!=generation)return;
                    task=null;
                    hits=matches;
                    done.run();
                });
            }catch(RuntimeException unavailable){
                main.post(()->{
                    if(token!=generation)return;
                    task=null;
                    failed.run();
                });
            }
        });
    }
    void editor(Canvas canvas)throws IOException{
        if(busy()){
            ui.message(canvas,t("Find"),t("Please wait"),0,"",t("Cancel"));
            return;
        }
        ui.smallEditor(canvas,t("Music player"),t("Find"),query,
                query.text.trim().isEmpty()?"":t("Search"),t("Back"));
        int ink=ui.artwork.color("Input_text");
        ui.text(canvas,query.numeric?"2-9 = ABC   * = abc":"abc   * = 123",21,123,18,ink);
        ui.text(canvas,"# = space",21,146,17,ink);
    }
    void results(Canvas canvas,MusicLibraryView library,int selected)throws IOException{
        if(hits.isEmpty())ui.message(canvas,t("Find"),t("No matches"),0,t("Edit"),t("Back"));
        else library.draw(canvas,t("Tracks")+" ("+hits.size()+")",captions,
                new int[]{MusicLibraryView.TRACK},selected,t("Play"),t("More"));
        presented=true;
    }
    void restore(Bundle state){
        String text=state.getString("findQuery","");
        if(text.length()<=query.maximum)query.set(text);
        query.numeric=state.getBoolean("findDigits",true);
    }
    void save(Bundle state){
        state.putBoolean("findDigits",query.numeric);
        state.putString("findQuery",query.text);
        state.putBoolean("findBusy",busy());
        state.putInt("findCount",hits.size());
        if(!hits.isEmpty())state.putString("findFirst",hits.get(0).uri.toString());
    }
}
