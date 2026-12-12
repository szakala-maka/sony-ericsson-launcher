package dev.k770.nativeui.files;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.Handler;
import android.os.Looper;
import android.os.StatFs;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.*;
import static dev.k770.nativeui.SonyApp.*;

/** File manager Memory popup and per-volume folder totals (files-deep-a 214-224). */
final class MemoryStatus {
    private static final int[] ICONS={58929,58941,59955,58939,60019,59907,59970,60021,59951,58937,58937,58937};
    private static final ThreadPoolExecutor WORKER=new ThreadPoolExecutor(0,1,10,TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(1),r->new Thread(r,"K770 memory status"),new ThreadPoolExecutor.DiscardOldestPolicy());
    private static final class Volume {
        final List<Path> paths=new ArrayList<>();
        long total,free;
        boolean partial;
    }
    private final SonyUi ui;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final Paint paint=new Paint();
    private final Map<String,String> labels=new HashMap<>();
    private final Map<Path,Boolean> requested=new LinkedHashMap<>();
    private Volume[] volumes;
    private MemoryStatusScan totals;
    private Future<?> job;
    private int generation,selected,row,option,scroll;
    private boolean categories,more,info;

    MemoryStatus(SonyUi ui){this.ui=ui;}

    void open(List<StorageLocations.Place> places,int storageTab){
        close();
        requested.clear();labels.clear();
        for(StorageLocations.Place place:places)requested.put(place.root.path,place.root.primary);
        // Step 214 focuses the unavailable Memory Stick even from In phone.
        selected=row=0;
        categories=more=info=false;
        refresh();
    }
    void close(){
        generation++;
        if(job!=null)job.cancel(true);
        job=null;
    }
    private void refresh(){
        close();
        volumes=null;
        totals=null;
        int token=generation;
        Map<Path,Boolean> roots=new LinkedHashMap<>(requested);
        job=WORKER.submit(()->{
            Volume[] result={new Volume(),new Volume()};
            try{
                for(LocalFiles.Root root:AndroidFiles.roots(ui.activity)){
                    if(Thread.currentThread().isInterrupted())return;
                    if(!Boolean.valueOf(root.primary).equals(roots.remove(root.path)))continue;
                    Volume v=result[root.primary?1:0];
                    try{
                        StatFs stat=new StatFs(root.path.toString());
                        long total=stat.getTotalBytes(),free=stat.getAvailableBytes();
                        if(total<=0||free<0||free>total||total>Long.MAX_VALUE-v.total){v.partial=true;continue;}
                        v.total+=total;v.free+=free;v.paths.add(root.path);
                    }catch(IllegalArgumentException|SecurityException gone){v.partial=true;}
                }
            }catch(IOException|RuntimeException unavailable){for(Volume v:result)v.partial=true;}
            for(boolean primary:roots.values())result[primary?1:0].partial=true;
            main.post(()->{
                if(token!=generation)return;
                volumes=result;
                if(categories&&available())scan();
                else categories=false;
                ui.invalidate();
            });
        });
        ui.invalidate();
    }
    private boolean available(){return volumes!=null&&!volumes[selected].paths.isEmpty();}
    private void scan(){
        close();
        Volume volume=volumes[selected];
        int token=generation;
        totals=null;
        job=WORKER.submit(()->{
            MemoryStatusScan result=new MemoryStatusScan();
            result.partial=volume.partial;
            try{
                Set<Path> mounted=new HashSet<>();
                for(LocalFiles.Root root:AndroidFiles.roots(ui.activity))mounted.add(root.path);
                for(Path path:volume.paths){
                    if(Thread.currentThread().isInterrupted())return;
                    if(mounted.contains(path))result.add(path);
                    else result.partial=true;
                }
                AndroidFiles.require(ui.activity,false);
            }catch(IOException|RuntimeException unavailable){result.partial=true;}
            main.post(()->{if(token==generation){totals=result;ui.invalidate();}});
        });
    }

    boolean key(int key,int repeat){
        boolean back=key==BACK||key==LEFT||key==RSK;
        boolean enter=repeat==0&&(key==LSK||key==SELECT||key==RIGHT);
        int delta=key==UP?-1:key==DOWN?1:0;
        if(info){
            if(back||enter)info=false;
            else scroll=Math.max(0,Math.min(5,scroll+delta));
        }else if(more){
            if(back)more=false;
            else if(delta!=0)option=1-option;
            else if(enter){more=false;if(option==0){info=true;scroll=0;}else refresh();}
        }else if(categories){
            if(key==BACK||key==LEFT){categories=false;totals=null;if(volumes!=null)close();}
            else if(key==RSK||key==MENU){more=true;option=0;}
            else if(delta!=0)row=Math.floorMod(row+delta,ICONS.length);
            else if(enter){info=true;scroll=0;}
        }else{
            if(back){close();return false;}
            if(delta!=0)selected=1-selected;
            else if(enter&&available()){categories=true;row=0;scan();}
        }
        ui.invalidate();return true;
    }

    private String label(String english){
        String text=labels.get(english);
        if(text==null){
            try{text=ui.text(english);}catch(IOException missing){text=english;}
            labels.put(english,text);
        }
        return text;
    }
    private String capacity(Volume volume,boolean free){
        return label(free?"Free":"Total")+": "+MemoryStatusScan.size(free?volume.free:volume.total);
    }
    private String detail(int i){
        if(totals==null)return label("Scanning...");
        int n=totals.count[i];
        return MemoryStatusScan.size(totals.bytes[i])+(n==0?"":" "+n+" "+label(n==1?"file":"files"));
    }
    private void rect(Canvas canvas,int x,int y,int width,int height,String color)throws IOException{
        paint.setColor(ui.artwork.color(color));canvas.drawRect(x,y,x+width,y+height,paint);
    }
    void draw(Canvas c)throws IOException{
        if(!categories){
            c.drawColor(0x60808080);
            c.drawBitmap(ui.artwork.themeImage("Popup_image"),13,41,null);
            c.drawBitmap(ui.firmwareSized("Popup_title_image",195,36),23,44,null);
            ui.centered(c,label("Memory"),68,22,ui.artwork.color("Popup_title_text"));
            rect(c,15,ui.movingPanelY("memory",81+57*selected),202,58,"Popup_highlight");
            for(int i=0;i<2;i++){
                int y=81+57*i,color=ui.artwork.color(i==selected?"Popup_highlight_text":"Popup_text");
                c.drawBitmap(ui.artwork.icon(i==0?59917:59952),18,y+4,null);
                String value=volumes==null?"...":volumes[i].paths.isEmpty()?label("Not available"):capacity(volumes[i],true);
                int save=c.save();c.clipRect(45,y,220,y+58);
                ui.text(c,label(i==0?"Memory Stick":"Phone"),46,y+24,25,color);
                ui.text(c,value,46,y+49,21,color);
                c.restoreToCount(save);
            }
            rect(c,64,224,104,1,"Popup_text");
            if(available()){
                Volume volume=volumes[selected];
                ui.centered(c,(volume.partial?"Partial  ":"")+capacity(volume,false),251,19,ui.artwork.color("Popup_text"));
            }
            ui.softkeys(c,label("Select"),"");
            if(!available()){
                paint.setColor(0x80604466);c.drawRect(0,290,80,320,paint);
            }
            return;
        }
        ui.background(c);
        boolean partial=totals!=null&&totals.partial;
        if(info){
            String body=detail(row)+"\n"+(available()?capacity(volumes[selected],true)+"\n"+capacity(volumes[selected],false):"...");
            if(partial)body+="\nPartial scan. Some files could not be counted.";
            ui.message(c,label(MemoryStatusScan.NAMES[row]),body,scroll,label("OK"),"");return;
        }
        ui.artwork.overlay(c,"Title_small_image",0,28);
        String heading=available()?capacity(volumes[selected],true):"...";
        c.drawBitmap(ui.artwork.icon(selected==0?59917:60014),partial?2:49,35,null);
        ui.text(c,(partial?"Partial  ":"")+heading,partial?31:79,58,partial?18:21,ui.artwork.color("Title_text"));
        int first=Math.max(0,Math.min(row-1,ICONS.length-3));
        for(int i=first;i<first+3;i++){
            int y=64+64*(i-first);
            if(i==row)c.drawBitmap(ui.firmwareSized("Highlight_image",195,58),18,y,null);
            c.drawBitmap(ui.artwork.icon(ICONS[i]),4,y+7,null);
            int color=ui.artwork.color(i==row?"Highlight_text":"Text");
            int save=c.save();c.clipRect(65,y,231,y+58);
            ui.text(c,label(MemoryStatusScan.NAMES[i]),66,y+24,25,color);
            String value=detail(i);
            ui.text(c,value,66,y+46,value.length()>15?16:21,color);
            c.restoreToCount(save);
        }
        rect(c,231,64,9,226,"Scrollbar_background");
        rect(c,232,65+174*row/(ICONS.length-1),7,50,"Scrollbar_slider");
        ui.softkeys(c,label("Open"),label("More"));
        if(more){
            c.drawColor(0x60808080);
            ui.messageMore(c,Arrays.asList(label("Information"),label("Refresh")),option,label("Select"),"");
        }
    }
}
