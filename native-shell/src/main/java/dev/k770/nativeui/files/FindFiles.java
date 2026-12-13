package dev.k770.nativeui.files;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.Bundle;
import android.os.CancellationSignal;
import dev.k770.nativeui.SonyEditor;
import dev.k770.nativeui.SonyUi;
import dev.k770.nativeui.files.FilesTransfer.Info;
import dev.k770.nativeui.media.MusicLibraryView;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Locale;
import java.util.Date;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.Future;
import java.util.function.Consumer;
import static dev.k770.nativeui.SonyApp.*;

/** A one-shot search below the open folder. No index, document reads, or automatic launches. */
final class FindFiles {
    private enum Page { EDIT, BUSY, RESULTS, INFO, ERROR }
    private final SonyUi ui;
    private final FilesSession session;
    private final Consumer<String> leave;
    private final SonyEditor query=new SonyEditor("",true);
    // A provider can ignore cancellation. Never queue another search behind a stuck cursor.
    private static final ExecutorService WORKERS=new ThreadPoolExecutor(0,2,20,TimeUnit.SECONDS,
            new SynchronousQueue<>());
    private final Runnable timeout=this::timedOut;
    private final Paint paint=new Paint();
    private final MusicLibraryView sheet;
    private Future<?> job;
    private CancellationSignal signal;
    private FileTreeSearch.Result result;
    private Page page=Page.EDIT;
    private int row,scroll;
    private String details="",error="";
    private boolean presented;

    FindFiles(SonyUi ui,FilesSession session,Consumer<String> leave){
        this.ui=ui;this.session=session;this.leave=leave;
        query.maximum=48;
        sheet=new MusicLibraryView(ui);
    }
    void open(Bundle saved){
        cancel();
        query.set(saved==null?"":saved.getString("findQuery",""));
        query.numeric=saved==null||saved.getBoolean("findDigits",true);
    }
    void save(Bundle state){
        state.putString("findPage",page.name());
        state.putString("findQuery",query.text);
        state.putBoolean("findDigits",query.numeric);
        state.putInt("findCount",count());
        state.putInt("findRow",row);
        if(count()>0)state.putString("findName",hit().item.name);
        state.putBoolean("findPartial",result!=null&&result.partial);
    }
    void cancel(){
        session.main.removeCallbacks(timeout);
        if(signal!=null)signal.cancel();
        if(job!=null)job.cancel(true);
        signal=null;job=null;query.commit();
        result=null;details="";row=scroll=0;presented=false;page=Page.EDIT;
    }
    private void timedOut(){
        cancel();error="Search timed out. Try a smaller folder.";page=Page.ERROR;ui.invalidate();
    }
    private int count(){return result==null?0:result.hits.size();}
    private FileTreeSearch.Hit hit(){return result.hits.get(row);}
    private String t(String key){return FindLabels.text(ui,key);}

    private void run(FileTreeSearch.Hit target){
        if(session.loading||!session.ready)return;
        String tree=session.tree,text=query.text.trim();
        Info root=session.folder;
        int version=session.generation,sort=session.view.sort;
        cancel();
        error="File or folder unavailable. Search again.";
        if(root==null||tree==null||session.busy||session.clipboardItem!=null){
            page=Page.ERROR;return;
        }
        page=Page.BUSY;
        CancellationSignal token=new CancellationSignal();
        signal=token;
        Runnable work=()->{
            Runnable success;
            try(AndroidFiles store=new AndroidFiles(session.context,token)){
                store.limitListings(new FileTreeSearch.Budget());
                session.requireAccess(tree,false);
                if(target==null){
                    FileTreeSearch.Result hits=FileTreeSearch.scan(store,root,text,token::isCanceled);
                    success=()->{result=hits;page=Page.RESULTS;};
                }else{
                    FileTreeSearch.Listing listing=FileTreeSearch.verify(store,root,target,token::isCanceled);
                    listing.rows.sort(FolderView.order(sort));
                    boolean write=session.writableFolder(tree,listing.folder);
                    success=()->{
                        leave.accept(target.item.uri);
                        session.reveal(target,listing,write);
                    };
                }
                session.requireAccess(tree,false);
            }catch(Exception unavailable){
                success=()->{
                    if(FileTreeSearch.tooLarge(unavailable))error="Folder too large to verify. Try a smaller folder.";
                    page=Page.ERROR;
                };
            }
            Runnable apply=success;
            session.main.post(()->{
                if(signal!=token||token.isCanceled()||session.closed)return;
                session.main.removeCallbacks(timeout);
                signal=null;job=null;presented=false;
                if(version!=session.generation||session.folder!=root||
                        !tree.equals(session.tree)||session.loading||session.busy||session.clipboardItem!=null)
                    page=Page.ERROR;
                else apply.run();
                ui.invalidate();
            });
        };
        try{
            job=WORKERS.submit(work);
            session.main.postDelayed(timeout,FileTreeSearch.TIME_MS+1000);
        }catch(RejectedExecutionException occupied){
            timedOut();
        }
    }

    void key(int key,int unicode,int repeat){
        boolean accept=key==SELECT||key==LSK;
        if(repeat>0&&key!=UP&&key!=DOWN&&key!=LEFT&&key!=RIGHT&&key!=CLEAR)return;
        if(page==Page.INFO){
            if(key==UP)scroll=Math.max(0,scroll-1);
            else if(key==DOWN)scroll++;
            else if(accept||key==BACK||key==RSK){page=Page.RESULTS;presented=false;}
        }else if(page==Page.BUSY||page==Page.ERROR){
            if(key==BACK||key==RSK||page==Page.ERROR&&accept)cancel();
        }else if(page==Page.RESULTS){
            if(key==BACK||count()==0&&(accept||key==RSK))cancel();
            else if(count()>0){
                if(key==UP||key==DOWN){
                    // Once the list has appeared, rapid Down then Centre uses the new row.
                    row=Math.floorMod(row+(key==UP?-1:1),count());
                }else if(presented&&(key==RSK||key==MENU)){
                    details=information(hit());scroll=0;page=Page.INFO;
                }else if(presented&&accept)run(hit());
            }
        }else if(key==BACK||key==RSK){
            cancel();leave.accept(null);
        }else if(accept){
            if(!query.text.trim().isEmpty())run(null);
        }else if(unicode=='*'){
            query.commit();query.numeric=!query.numeric;
        }else if(unicode=='#'){
            query.insertText(" ");
        }else if(key==CLEAR||key==LEFT||key==RIGHT||key==UP||key==DOWN){
            query.key(key,0,repeat);
        }else if(Character.isLetterOrDigit(unicode)||unicode==' '||unicode=='.'){
            if(query.numeric)query.insertText(new String(Character.toChars(unicode)));
            else query.key(key,unicode,repeat);
        }
    }

    private String information(FileTreeSearch.Hit hit){
        Info item=hit.item;
        String body=t("Name:")+" "+item.name+"\n"+t("Folder:")+" "+folder(hit);
        if(item.regular)body+="\n"+t("File size:")+" "+(item.size<0?t("Unknown"):MemoryStatusScan.size(item.size))
                +"\n"+t("Type:")+" "+item.mime;
        if(item.modified>0)body+="\n"+t("Date:")+" "+new SimpleDateFormat(
                "dd-MMM-yyyy HH:mm",Locale.ENGLISH).format(new Date(item.modified));
        return body;
    }
    private String folder(FileTreeSearch.Hit hit){
        int end=hit.relative.length()-hit.item.name.length();
        return end==0?session.title:session.title+"/"+hit.relative.substring(0,end-1);
    }
    void draw(Canvas c)throws IOException{
        switch(page){
            case EDIT:
                ui.smallEditor(c,t("Find files"),t("File name"),query,
                        query.text.trim().isEmpty()?"":t("Search"),t("Back"));
                int ink=ui.artwork.color("Input_text");
                ui.text(c,query.numeric?"2-9 = ABC   * = abc":"abc   * = 123",21,123,18,ink);
                ui.text(c,"# = space",21,146,17,ink);
                break;
            case BUSY:
                ui.message(c,t("Find files"),t("Searching"),0,"",t("Cancel"));break;
            case ERROR:
                ui.message(c,t("Find files"),error,0,t("OK"),"");break;
            case INFO:
                scroll=sheet.sheet(c,t("Information"),details,scroll);break;
            case RESULTS:
                results(c);
                presented=true;break;
        }
    }
    private void results(Canvas c)throws IOException{
        String title=(result.partial?"Partial":t("Results"))+" ("+count()+")";
        if(count()==0){
            ui.message(c,title,t("No matches"),0,t("Edit"),t("Back"));return;
        }
        ui.title(c,title);
        int first=Math.max(0,row-3);
        for(int i=first;i<Math.min(count(),first+4);i++){
            int y=65+56*(i-first);
            FileTreeSearch.Hit hit=result.hits.get(i);
            boolean selected=i==row;
            if(selected)c.drawBitmap(ui.firmwareSized("Highlight_image",196,54),17,y,null);
            c.drawBitmap(ui.artwork.icon(FileListView.typeIcon(hit.item)),4,y+3,null);
            int color=ui.artwork.color(selected?"Highlight_text":"Text");
            int clip=c.save();
            c.clipRect(31,y,230,y+55);
            int pan=selected?ui.rowPan(i,hit.item.name,23,199):0;
            ui.text(c,hit.item.name,31-pan,y+23,23,color);
            ui.text(c,folder(hit),31,y+46,18,color);
            c.restoreToCount(clip);
        }
        if(count()>4){
            int height=Math.max(9,896/count()),top=65+(224-height)*first/(count()-4);
            paint.setColor(ui.artwork.color("Scrollbar_background"));c.drawRect(231,64,240,290,paint);
            paint.setColor(ui.artwork.color("Scrollbar_slider"));c.drawRect(232,top,239,top+height,paint);
        }
        ui.softkeys(c,t("Go to"),t("Information"));
    }
}
