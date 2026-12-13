package dev.k770.nativeui.files;

import android.content.*;
import android.graphics.Bitmap;
import dev.k770.nativeui.OriginalGif;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.*;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.*;
import java.util.*;
import java.util.concurrent.*;

/** Application-context session retained by token across Activity recreation. Never replays writes. */
final class FilesSession {
    interface Listener {void changed();}
    private static final Map<String,FilesSession> LIVE=new HashMap<>();
    static synchronized FilesSession obtain(Context context,String token) {
        FilesSession old=token==null?null:LIVE.get(token);
        if(old!=null)return old;
        FilesSession created=new FilesSession(context);LIVE.put(created.token,created);return created;
    }
    final String token=UUID.randomUUID().toString();
    final Context context;
    final ContentResolver resolver;
    final SharedPreferences prefs;
    final Handler main=new Handler(Looper.getMainLooper());
    final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final ExecutorService thumbnails=Executors.newSingleThreadExecutor();
    private CancellationSignal pageSignal,previewSignal;
    private int pageStart=-1;
    private Bitmap[] page=new Bitmap[PictureBrowser.PAGE];
    PictureBrowser pictures=new PictureBrowser(Collections.emptyList(),"");
    int imageWidth,imageHeight;
    final List<String> path=new ArrayList<>();
    final FolderView view=new FolderView();
    final List<FilesTransfer.Info> entries=view.entries;
    private String listedFolder;
    final List<StorageLocations.Place> places=new ArrayList<>();
    String savedTree,tree,title="File manager",message="Choose a folder to grant access.",result="";
    String originTree;boolean clipboardCut;
    final List<String> originPath=new ArrayList<>();
    FilesTransfer.Info clipboardItem;
    List<FilesTransfer.Info> clipboardBatch;
    boolean ready,enrolling;
    boolean loading,busy,writable,closed,started;
    int generation,resultVersion,previewVersion,boundaryVersion;
    FilesTransfer.Info folder,previewEntry,boundaryEntry;
    String previewText,boundaryAction;
    Bitmap previewBitmap;
    private OriginalGif animation;
    private int[] animationPixels;
    private int animationIndex;
    private long animationStart;
    static OriginalGif readAnimation(InputStream input,CancellationSignal signal)throws IOException{
        ByteArrayOutputStream data=new ByteArrayOutputStream();
        byte[] chunk=new byte[8192];
        for(int count;(count=input.read(chunk))!=-1;){
            signal.throwIfCanceled();
            if(count==0||data.size()+count>2*1024*1024)return null;
            data.write(chunk,0,count);
        }
        byte[] bytes=data.toByteArray();
        if(bytes.length<10)return null;
        int w=(bytes[6]&255)|((bytes[7]&255)<<8),h=(bytes[8]&255)|((bytes[9]&255)<<8);
        if(w>640||h>640)return null;
        try{return OriginalGif.decode(bytes,3*1024*1024);}
        catch(IOException unsupported){return null;}
    }
    private static OriginalGif animation(AndroidFiles store,FilesTransfer.Info item,CancellationSignal signal)throws Exception{
        if(item.size>2*1024*1024||!("image/gif".equals(item.mime)||item.name.toLowerCase(Locale.ROOT).endsWith(".gif")))return null;
        try(InputStream input=store.read(item.uri)){return readAnimation(input,signal);}
    }
    static Bitmap still(OriginalGif gif,boolean thumbnail){
        int frame=thumbnail?gif.frameCount()/2:0;
        Bitmap image=Bitmap.createBitmap(gif.width,gif.height,Bitmap.Config.ARGB_8888);
        image.setPixels(gif.copyArgb(frame),0,gif.width,0,0,gif.width,gif.height);
        if(thumbnail&&Math.max(gif.width,gif.height)>144){
            float factor=144f/Math.max(gif.width,gif.height);
            Bitmap small=Bitmap.createScaledBitmap(image,Math.max(1,Math.round(gif.width*factor)),Math.max(1,Math.round(gif.height*factor)),true);
            if(small!=image)image.recycle();
            return small;
        }
        return image;
    }
    void startAnimation(OriginalGif gif,long now){
        animation=gif;animationStart=now;animationIndex=0;
        animationPixels=gif==null?null:new int[gif.width*gif.height];
    }
    void resumeAnimation(long pausedMs){
        if(animation!=null)animationStart+=Math.max(0,pausedMs);
    }
    void advanceAnimation(long now){
        if(animation==null||previewBitmap==null)return;
        int index=animation.frameIndex(now-animationStart,50);
        if(index==animationIndex)return;
        animation.copyArgb(index,animationPixels);
        previewBitmap.setPixels(animationPixels,0,animation.width,0,0,animation.width,animation.height);
        animationIndex=index;
    }
    FilesTransfer.Job transfer;
    Listener listener;
    CancellationSignal queryCancellation;

    private FilesSession(Context activity) {
        Context app=activity.getApplicationContext();context=app==null?activity:app;
        resolver=context.getContentResolver();prefs=context.getSharedPreferences("sony_native_files",Context.MODE_PRIVATE);
    }
    void start(Bundle state) {
        if(started)return;started=true;
        // Called only for a newly allocated session. Token restoration adopts LIVE before this point.
        if(state!=null) {
            tree=state.getString("tree");ArrayList<String> saved=state.getStringArrayList("path");if(saved!=null)path.addAll(saved);
            // Across process death never recover a transfer selection from an unverified path.
            // Align consumed event counters so a missing old preview cannot mask a new event.
            resultVersion=state.getInt("seen_result");previewVersion=state.getInt("seen_preview");
            boundaryVersion=state.getInt("seen_boundary");
            view.sort=state.getInt("file_sort");
            view.query=state.getString("file_query","");
            listedFolder=current();
        }
        worker.execute(()->{
            String saved=prefs.getString("tree",null),pending=prefs.getString("pending",null),last=prefs.getString("result","");
            main.post(()->{
                if(closed)return;
                savedTree=saved;ready=true;
                if(tree!=null&&path.isEmpty())tree=null;
                if(pending!=null){clearClipboard();
                    result="Previous operation was interrupted. Source deletion/destination state is uncertain. Inspect both locations before retrying. No operation was restarted.";
                    resultVersion++;message=result;
                }else if(!last.isEmpty())message=last;
                if(!enrolling)load();
            });
        });
    }
    Bundle save() {
        Bundle state=new Bundle();state.putString("session",token);state.putString("tree",tree);
        state.putStringArrayList("path",new ArrayList<>(path));
        state.putInt("file_sort",view.sort);state.putString("file_query",view.query);
        return state;
    }
    String current(){return path.isEmpty()?null:path.get(path.size()-1);}
    void notifyUi(){if(listener!=null)listener.changed();}
    private boolean grant(Uri target,boolean write) {
        for(UriPermission permission:resolver.getPersistedUriPermissions())
            if(permission.getUri().equals(target)&&permission.isReadPermission()&&(!write||permission.isWritePermission()))return true;
        return false;
    }
    void requireAccess(String treeValue,boolean write) throws IOException {
        if(AndroidFiles.direct(treeValue)){AndroidFiles.require(context,write);return;}
        if(treeValue==null||!grant(Uri.parse(treeValue),write))throw new IOException("Folder access is unavailable or revoked. Choose the folder again (More > Choose folder).");
    }
    void enroll(Uri chosen,int providerFlags) {
        if(busy||enrolling)return;
        clearPage();
        if(queryCancellation!=null)queryCancellation.cancel();generation++;enrolling=true;loading=true;notifyUi();
        int actual=providerFlags&(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        worker.execute(()->{
            String error=null;boolean canWrite=false;String root=null;
            try {
                if(!"content".equals(chosen.getScheme())||!DocumentsContract.isTreeUri(chosen))throw new IOException("Invalid folder permission.");
                if((actual&Intent.FLAG_GRANT_READ_URI_PERMISSION)==0)throw new IOException("The provider did not grant read access. Choose the folder again.");
                if((providerFlags&Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)==0)throw new IOException("The provider did not offer persistent folder access. Choose another provider.");
                resolver.takePersistableUriPermission(chosen,actual);
                requireAccess(chosen.toString(),false);canWrite=grant(chosen,true);
                root=DocumentsContract.buildDocumentUriUsingTree(chosen,DocumentsContract.getTreeDocumentId(chosen)).toString();
                if(!new SafFiles(resolver).info(root).directory)throw new IOException("The selected document is not a folder.");
                if(!prefs.edit().putString("tree",chosen.toString()).commit())throw new IOException("Could not save folder access locally. Choose the folder again.");
            }catch(Exception e){error=explain(e);}
            final String failure=error,rootValue=root;final boolean write=canWrite;
            main.post(()->{
                if(closed)return;enrolling=false;loading=false;
                if(failure!=null){publish(failure);load();return;}
                savedTree=tree=chosen.toString();writable=write;path.clear();path.add(rootValue);
                message=write?"Folder access granted.":"Read-only folder grant. Browsing, preview and Copy are available.";load();
            });
        });
    }
    void locations(){
        if(busy||enrolling)return;
        tree=null;path.clear();clearPreview();boundaryEntry=null;load();
    }
    void selectRoot(String value){
        if(busy||enrolling||value==null)return;
        try{
            String here=AndroidFiles.direct(value)?value:DocumentsContract.buildDocumentUriUsingTree(
                    Uri.parse(value),DocumentsContract.getTreeDocumentId(Uri.parse(value))).toString();
            tree=value;path.clear();path.add(here);load();
        }catch(RuntimeException invalid){savedTree=null;publish("Choose the folder again.");}
    }
    private void loadLocations(int version){
        places.clear();notifyUi();
        worker.execute(()->{
            List<LocalFiles.Root> found=new ArrayList<>();
            String error=null;
            try{
                if(AndroidFiles.permitted(context,false)){
                    found=AndroidFiles.roots(context);
                    if(found.isEmpty())error="No shared storage is mounted. Refresh or choose a folder.";
                }
            }
            catch(Exception unavailable){error="Cannot list mounted storage. Choose a folder instead.";}
            final List<StorageLocations.Place> accessible=StorageLocations.scan(found);
            final String failure=error;
            main.post(()->{
                if(closed||version!=generation)return;
                loading=false;places.addAll(accessible);
                if(failure!=null)publish(failure);else notifyUi();
            });
        });
    }
    void load() {
        if(closed||busy||!ready||enrolling)return;
        clearPage();clearPreview();
        int version=++generation;if(queryCancellation!=null)queryCancellation.cancel();
        loading=true;folder=null;writable=false;
        view.reset(clipboardItem==null&&current()!=null&&current().equals(listedFolder));
        listedFolder=current();
        final int sort=view.sort;
        if(tree==null||current()==null){loadLocations(version);return;}
        CancellationSignal signal=new CancellationSignal();queryCancellation=signal;
        final String chosen=tree,here=current();notifyUi();
        worker.execute(()->{
            List<FilesTransfer.Info> found=new ArrayList<>();FilesTransfer.Info metadata=null;String error=null;boolean canWrite=false;
            try {
                requireAccess(chosen,false);
                AndroidFiles store=new AndroidFiles(context,signal);metadata=store.info(here);
                canWrite=writableFolder(chosen,metadata);
                if(!metadata.directory)throw new IOException("Folder is no longer available. Go up or choose a folder again.");
                found=store.children(here);found.sort(FolderView.order(sort));
            }catch(Exception e){error=explain(e);}
            final List<FilesTransfer.Info> rows=found;final FilesTransfer.Info item=metadata;final String failure=error;final boolean write=canWrite;
            main.post(()->{
                if(closed||version!=generation)return;loading=false;writable=write;entries.clear();
                if(failure==null)showFolder(item,rows,write);
                else{folder=null;title="File manager";message=failure;}
                pictures=new PictureBrowser(entries,title);
                notifyUi();
            });
        });
    }
    boolean writableFolder(String chosen,FilesTransfer.Info parent){
        return AndroidFiles.direct(chosen)?AndroidFiles.permitted(context,true)&&parent.writable:grant(Uri.parse(chosen),true);
    }
    // Adopt only the complete parent listing checked by the search worker.
    void reveal(FileTreeSearch.Hit hit,FileTreeSearch.Listing listing,boolean write){
        clearPage();clearPreview();generation++;
        for(FilesTransfer.Info ancestor:hit.parents)path.add(ancestor.uri);
        listedFolder=current();view.reset(false);
        showFolder(listing.folder,listing.rows,write);
        pictures=new PictureBrowser(entries,title);
        notifyUi();
    }
    private void showFolder(FilesTransfer.Info item,List<FilesTransfer.Info> rows,boolean write){
        folder=item;title=item.name;writable=write;
        view.loaded(rows,clipboardItem!=null);
        message=(write?"":"Read-only. ")+(rows.isEmpty()?"Folder is empty.":rows.size()+" items.");
    }
    int arrange(int sort,String query,FilesTransfer.Info selected){
        clearPage();
        int position=view.apply(sort,query,selected);
        pictures=new PictureBrowser(entries,title);
        return position;
    }
    void enter(FilesTransfer.Info entry){if(busy||loading||!entry.directory)return;path.add(entry.uri);load();}
    boolean up(){
        if(busy||enrolling)return true;
        if(tree==null)return false;
        if(path.size()<2)locations();else{path.remove(path.size()-1);load();}
        return true;
    }
    void publish(String value){message=value;result=value;resultVersion++;notifyUi();}
    private interface Work {String run(AndroidFiles store) throws Exception;}
    private void mutate(String operation,Work action,Runnable completed) {
        if(closed||loading||busy||current()==null)return;
        busy=true;message=operation;notifyUi();final String chosen=tree;
        worker.execute(()->{
            String outcome;boolean started=false;
            try {
                requireAccess(chosen,true);
                if(!prefs.edit().putString("pending",operation).commit())throw new IOException("Could not save operation journal. No write started.");
                started=true;
                try(AndroidFiles store=new AndroidFiles(context,null)){outcome=action.run(store);}
            }catch(Exception e){outcome=(started?"Operation was not confirmed; inspect the folder before retrying. ":"")+explain(e);}
            // If this cannot commit, the pending marker remains: process recovery conservatively warns.
            boolean recorded=prefs.edit().remove("pending").putString("result",outcome).commit();
            if(!recorded)outcome+=" Recovery record could not be saved; inspect this folder if the app restarts.";
            final String value=outcome;
            main.post(()->{
                busy=false;transfer=null;if(completed!=null)completed.run();
                if(!closed){publish(value);load();}
            });
        });
    }
    private FilesTransfer.Info createChecked(AndroidFiles store,String here,String mime,String name) throws Exception {
        FilesTransfer.Info parent=store.info(here);if(!parent.directory||!parent.creatable)throw new IOException("Folder does not allow creation.");
        Set<String> existing=FilesTransfer.checkNames(store,here,name,null);
        String uri=store.create(here,mime,name);if(uri==null)throw new IOException("Provider did not confirm creation; inspect this folder.");
        FilesTransfer.Info created=store.info(uri);
        if(existing.contains(created.identity)||created.identity.equals(parent.identity)||!name.equals(created.name))throw new IOException("Provider did not return a new document with the requested name. Nothing was written.");
        FilesTransfer.checkNames(store,here,name,created.identity);return created;
    }
    void newFolder(String name) {
        final String here=current();mutate("Creating folder",store->{FilesTransfer.Info created=createChecked(store,here,Document.MIME_TYPE_DIR,name);
            if(!created.directory)throw new IOException("Provider did not confirm a folder.");return "Folder created: "+created.name;},null);
    }
    void newText(String name,String text) {
        final String here=current();mutate("Creating text file",store->{FilesTransfer.Info created=null;
            try {created=createChecked(store,here,"text/plain",name);if(!created.regular||!created.writable)throw new IOException("New file is not writable.");
                byte[] bytes=text.getBytes(StandardCharsets.UTF_8);
                try(OutputStream output=store.write(created.uri)){output.write(bytes);output.flush();}
                return "Text file created: "+created.name+" ("+bytes.length+" bytes).";
            }catch(Exception e){throw new IOException("A destination may have been created or be partial. Inspect the folder before retrying. "+explain(e),e);}},null);
    }
    void rename(FilesTransfer.Info selected,String name) {
        final String here=current();mutate("Renaming "+selected.name,store->{
            FilesTransfer.Info now=store.info(selected.uri);if(!sameSelection(selected,now))throw new IOException("Selected document changed. Refresh.");
            FilesTransfer.checkNames(store,here,name,null); // Even a case-only conflict refuses replacement.
            String changed=store.rename(selected.uri,name);
            return "Renamed to "+store.info(changed).name+".";},null);
    }
    private static boolean sameSelection(FilesTransfer.Info selected,FilesTransfer.Info now){
        return selected.sameVersion(now)||(selected.directory&&now.directory&&selected.identity.equals(now.identity)
                &&selected.name.equals(now.name)&&selected.modified==now.modified);
    }
    void delete(FilesTransfer.Info selected) {
        mutate("Deleting "+selected.name,store->{
            FilesTransfer.Info now=store.info(selected.uri);
            if(!sameSelection(selected,now))
                throw new IOException("Selected document changed. Refresh and confirm deletion again.");
            if(!now.deletable)throw new IOException("Provider does not allow deletion.");
            // Refuse recursive deletion. A complete empty listing is required for a folder.
            if(now.directory&&!store.children(now.uri).isEmpty())throw new IOException("Non-empty folder deletion is unsupported. Remove its files individually first.");
            return store.delete(selected.uri)?"Deleted "+selected.name+".":"Deletion was not confirmed. Inspect the folder before retrying.";
        },null);
    }
    void chooseDestination(FilesTransfer.Info item,boolean move){
        clipboardItem=item;clipboardCut=move;originTree=tree;originPath.clear();originPath.addAll(path);
        locations();
    }
    void chooseBatchDestination(List<FilesTransfer.Info> items,boolean move){
        clipboardBatch=new ArrayList<>(items);
        chooseDestination(clipboardBatch.get(0),move);
    }
    void runBatch(List<FilesTransfer.Info> selected,boolean delete){
        if(closed||busy||loading||current()==null)return;
        List<FilesTransfer.Info> rows=new ArrayList<>(selected);
        String destination=delete?null:current(),source=delete?tree:originTree;
        boolean move=!delete&&clipboardCut;
        final FilesTransfer.Info expectedFolder=folder;
        FilesTransfer.Job job=new FilesTransfer.Job();transfer=job;
        mutate((delete?"Deleting ":move?"Moving ":"Copying ")+rows.size()+" files",store->{
            requireAccess(source,delete||move);
            if(!delete&&(expectedFolder==null||!expectedFolder.identity.equals(store.info(destination).identity)))
                throw new IOException("Destination changed. Select the folder again.");
            return FilesBatch.run(store,rows,destination,move,job);
        },delete?null:this::clearClipboard);
    }
    // A user-confirmed share is discarded if its screen went away during validation.
    void checkShare(List<FilesTransfer.Info> rows,Runnable onReady){
        if(closed||busy||loading||current()==null)return;
        String source=tree;
        busy=true;message="Checking selected files";notifyUi();
        worker.execute(()->{
            String reason=null;
            try(AndroidFiles store=new AndroidFiles(context,null)){
                requireAccess(source,false);FilesBatch.validate(store,rows,false);
            }catch(Exception e){reason=explain(e);}
            final String failure=reason;
            main.post(()->{
                busy=false;if(closed)return;
                if(failure!=null)publish(failure);
                else{notifyUi();onReady.run();}
            });
        });
    }
    void cancelDestination(){
        tree=originTree;path.clear();path.addAll(originPath);clearClipboard();load();
    }
    private void clearClipboard(){
        clipboardBatch=null;clipboardItem=null;clipboardCut=false;originTree=null;originPath.clear();
    }
    void paste(String name) {
        if(clipboardItem==null||busy||loading)return;
        final String source=clipboardItem.uri,here=current();final boolean cut=clipboardCut;
        final FilesTransfer.Info selected=clipboardItem;
        FilesTransfer.Job job=new FilesTransfer.Job();transfer=job;
        mutate(cut?"Moving file":"Copying file",store->FilesTransfer.run(store,source,here,name,cut,job,selected),this::clearClipboard);
    }
    private static Bitmap decode(AndroidFiles store,FilesTransfer.Info item,int limit,
                                 CancellationSignal signal,BitmapFactory.Options bounds) throws Exception {
        bounds.inJustDecodeBounds=true;
        try(InputStream input=store.read(item.uri)){BitmapFactory.decodeStream(input,null,bounds);}
        signal.throwIfCanceled();
        BitmapFactory.Options options=new BitmapFactory.Options();
        options.inSampleSize=PictureBrowser.sample(bounds.outWidth,bounds.outHeight,limit);
        if(options.inSampleSize==0)return null;
        try(InputStream input=store.read(item.uri)){return BitmapFactory.decodeStream(input,null,options);}
    }
    // Keep at most one decoded animation for the focused cell. Do not retain nine
    // potentially multi-megabyte GIFs while the user moves around the grid.
    private CancellationSignal focusSignal;
    private FilesTransfer.Info focusEntry;
    private OriginalGif focusMovie;
    private Bitmap focusBitmap;
    private int[] focusPixels;
    private int focusFrame;
    private long focusStart;
    private void clearFocus(){
        if(focusSignal!=null)focusSignal.cancel();
        focusSignal=null;focusEntry=null;focusMovie=null;focusBitmap=null;focusPixels=null;
    }
    void focusMovie(OriginalGif movie){
        focusMovie=movie;
        focusBitmap=still(movie,false);
        focusPixels=new int[movie.width*movie.height];
        focusStart=-1;focusFrame=0;
    }
    Bitmap animatedThumbnail(int selected,long now){
        if(now<0||closed||selected<pageStart||pageStart<0||selected>=entries.size()
                ||selected>=pageStart+page.length){clearFocus();return null;}
        FilesTransfer.Info item=entries.get(selected);
        if(item!=focusEntry){
            clearFocus();focusEntry=item;
            if(!item.regular||!("image/gif".equals(item.mime)||item.name.toLowerCase(Locale.ROOT).endsWith(".gif")))return null;
            final String chosen=tree;
            final CancellationSignal signal=focusSignal=new CancellationSignal();
            thumbnails.execute(()->{
                if(signal.isCanceled())return;
                try(AndroidFiles store=new AndroidFiles(context,signal)){
                    requireAccess(chosen,false);
                    if(!item.sameVersion(store.info(item.uri)))return;
                    OriginalGif movie=animation(store,item,signal);
                    if(movie==null||movie.frameCount()<2)return;
                    main.post(()->{
                        if(closed||signal!=focusSignal||item!=focusEntry)return;
                        focusMovie(movie);notifyUi();
                    });
                }catch(Exception unavailable){/* The still thumbnail remains usable. */}
            });
        }
        if(focusMovie==null)return null;
        if(focusStart<0||now<focusStart)focusStart=now;
        int next=focusMovie.frameIndex(now-focusStart,50);
        if(focusFrame!=next){
            focusMovie.copyArgb(next,focusPixels);
            focusBitmap.setPixels(focusPixels,0,focusMovie.width,0,0,focusMovie.width,focusMovie.height);
            focusFrame=next;
        }
        return focusBitmap;
    }
    void clearPage(){
        clearFocus();
        if(pageSignal!=null)pageSignal.cancel();
        pageSignal=null;pageStart=-1;
        Arrays.fill(page,null);
    }
    // Only the current page of up to 25 cells is retained. Slow providers must never queue ahead of a user action.
    Bitmap[] thumbnails(int first){return thumbnails(first,PictureBrowser.PAGE);}
    Bitmap[] thumbnails(int first,int count){
        if(count<1||count>25||first<0||first>entries.size())throw new IllegalArgumentException("Invalid thumbnail page");
        if(closed)return new Bitmap[count];
        if(pageStart==first&&page.length==count)return page;
        clearPage();pageStart=first;page=new Bitmap[count];
        final CancellationSignal signal=pageSignal=new CancellationSignal();
        final String chosen=tree;
        List<FilesTransfer.Info> snapshot=new ArrayList<>(entries.subList(first,Math.min(first+page.length,entries.size())));
        thumbnails.execute(()->{
            if(signal.isCanceled())return;
            try(AndroidFiles store=new AndroidFiles(context,signal)){
                for(int i=0;i<snapshot.size();i++){
                    signal.throwIfCanceled();
                    FilesTransfer.Info entry=snapshot.get(i);
                    boolean video=PictureBrowser.isVideo(entry);
                    if(!video&&!PictureBrowser.isPicture(entry))continue;
                    requireAccess(chosen,false);
                    try{
                        if(!entry.sameVersion(store.info(entry.uri)))continue;
                        OriginalGif gif=video?null:animation(store,entry,signal);
                        Bitmap image=video?VideoThumbnail.read(context,entry,144,signal):
                                gif==null?decode(store,entry,144,signal,new BitmapFactory.Options()):still(gif,true);
                        if(image==null)continue;
                        if(signal.isCanceled()||!entry.sameVersion(store.info(entry.uri))){image.recycle();continue;}
                        final int cell=i;
                        main.post(()->{
                            if(closed||pageSignal!=signal){image.recycle();return;}
                            page[cell]=image;notifyUi();
                        });
                    }catch(Exception unreadable){/* Opening the cell reports the error or offers an external viewer. */}
                }
            }catch(Exception cancelledOrRevoked){/* Keep placeholders and navigation responsive. */}
        });
        return page;
    }
    boolean openingPreview(){return previewSignal!=null;}
    void cancelPreview(){
        previewSignal.cancel();previewSignal=null;busy=false;
    }
    void preview(FilesTransfer.Info entry) {
        if(busy||loading)return;
        clearFocus();
        final CancellationSignal signal=previewSignal=new CancellationSignal();
        final String chosen=tree;
        busy=true;message="Opening "+entry.name;notifyUi();
        worker.execute(()->{
            String text=null,error=null;Bitmap bitmap=null;OriginalGif gif=null;boolean external=false;
            BitmapFactory.Options bounds=new BitmapFactory.Options();
            try(AndroidFiles store=new AndroidFiles(context,signal)) {
                signal.throwIfCanceled();requireAccess(chosen,false);
                FilesTransfer.Info info=store.info(entry.uri);
                if(!sameSelection(entry,info))throw new IOException("File changed. Refresh and select it again.");
                if(!info.regular)throw new IOException("Virtual/partial documents cannot be previewed. Use a complete regular file.");
                if(PictureBrowser.isPicture(info)){
                    gif=animation(store,info,signal);
                    if(gif!=null){
                        bitmap=still(gif,false);bounds.outWidth=gif.width;bounds.outHeight=gif.height;
                    }else bitmap=decode(store,info,640,signal,bounds);
                    external=bitmap==null;
                }else if(info.mime.startsWith("text/")||info.name.toLowerCase(Locale.ROOT).endsWith(".txt")) {
                    try(InputStream input=store.read(entry.uri);ByteArrayOutputStream output=new ByteArrayOutputStream()) {
                        byte[] bytes=new byte[4096];int count;
                        while((count=input.read(bytes))!=-1){if(output.size()+count>32768)throw new IOException("Native text preview supports UTF-8 files up to 32 KiB. This file is too large to preview here.");output.write(bytes,0,count);}
                        text=StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(output.toByteArray())).toString();
                    }
                }else external=true;
            }catch(CharacterCodingException e){external=true;}
            catch(Exception e){error=explain(e);}
            final String value=text,failure=error;final Bitmap image=bitmap;final OriginalGif movie=gif;final boolean outside=external;
            main.post(()->{
                if(closed||previewSignal!=signal){if(image!=null)image.recycle();return;}
                previewSignal=null;busy=false;clearPreview();
                imageWidth=bounds.outWidth;imageHeight=bounds.outHeight;
                if(failure!=null)publish(failure);
                else if(outside){boundaryEntry=entry;boundaryAction="view";boundaryVersion++;notifyUi();}
                else{previewEntry=entry;previewText=value;previewBitmap=image;startAnimation(movie,SystemClock.uptimeMillis());previewVersion++;notifyUi();}
            });
        });
    }
    void prepareBoundary(FilesTransfer.Info entry,String action) {
        if(busy||loading)return;
        final String chosen=tree;
        busy=true;message="Checking "+entry.name;notifyUi();worker.execute(()->{
            String error=null;
            try(AndroidFiles store=new AndroidFiles(context,null)){
                requireAccess(chosen,false);
                FilesTransfer.Info now=store.info(entry.uri);
                if(!entry.sameVersion(now))throw new IOException("File changed. Refresh and select it again.");
                if(!now.regular)throw new IOException("Only complete regular files can be shared or opened externally.");}
            catch(Exception e){error=explain(e);}
            final String failure=error;main.post(()->{busy=false;if(closed)return;
                if(failure!=null)publish(failure);else{boundaryEntry=entry;boundaryAction=action;boundaryVersion++;notifyUi();}});
        });
    }
    void clearPreview(){animation=null;animationPixels=null;if(previewBitmap!=null)previewBitmap.recycle();previewBitmap=null;previewText=null;previewEntry=null;}
    void release(boolean configurationChange) {
        listener=null;
        if(configurationChange)return;
        closed=true;if(queryCancellation!=null)queryCancellation.cancel();
        clearPage();thumbnails.shutdown();
        if(previewSignal!=null)previewSignal.cancel();
        // Submitted writes finish once. No Activity is retained; only application context survives.
        worker.shutdown();clearPreview();synchronized(FilesSession.class){LIVE.remove(token);}
    }
    static String explain(Exception e) {
        if(e instanceof SecurityException)return "Folder access was denied or revoked. Choose the folder again (More > Choose folder).";
        if(e instanceof OperationCanceledException)return "Provider request cancelled. Refresh or choose another folder.";
        if(e instanceof IOException&&e.getMessage()!=null)return e.getMessage();
        return "Provider could not complete this request. Refresh, go up, or choose another folder. ("+e.getClass().getSimpleName()+")";
    }
}
