package dev.k770.nativeui.files;

import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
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
    final List<String> path=new ArrayList<>();
    final List<FilesTransfer.Info> entries=new ArrayList<>();
    String tree,title="File manager",message="Choose a folder to grant access.",result="";
    String clipboardUri,clipboardName;boolean clipboardCut;
    boolean loading,busy,writable,closed,started;
    int generation,resultVersion,previewVersion,boundaryVersion;
    FilesTransfer.Info folder,previewEntry,boundaryEntry;
    String previewText,boundaryAction;
    Bitmap previewBitmap;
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
            clipboardUri=state.getString("clipboard_uri");clipboardName=state.getString("clipboard_name");clipboardCut=state.getBoolean("clipboard_cut");
        }
        worker.execute(()->{
            String savedTree=prefs.getString("tree",null),pending=prefs.getString("pending",null),last=prefs.getString("result","");
            main.post(()->{
                if(closed)return;
                if(tree==null)tree=savedTree;
                if(tree!=null&&path.isEmpty())try{path.add(DocumentsContract.buildDocumentUriUsingTree(Uri.parse(tree),DocumentsContract.getTreeDocumentId(Uri.parse(tree))).toString());}
                    catch(Exception ignored){tree=null;path.clear();}
                if(pending!=null){clipboardUri=null;clipboardName=null;clipboardCut=false;
                    result="Previous operation was interrupted. Source deletion/destination state is uncertain. Inspect both locations before retrying. No operation was restarted.";
                    resultVersion++;message=result;
                }else if(!last.isEmpty())message=last;
                if(tree!=null)load();else notifyUi();
            });
        });
    }
    Bundle save() {
        Bundle state=new Bundle();state.putString("session",token);state.putString("tree",tree);
        state.putStringArrayList("path",new ArrayList<>(path));state.putString("clipboard_uri",clipboardUri);
        state.putString("clipboard_name",clipboardName);state.putBoolean("clipboard_cut",clipboardCut);state.putBoolean("was_busy",busy);
        return state;
    }
    String current(){return path.isEmpty()?null:path.get(path.size()-1);}
    void notifyUi(){if(listener!=null)listener.changed();}
    private boolean grant(Uri target,boolean write) {
        for(UriPermission permission:resolver.getPersistedUriPermissions())
            if(permission.getUri().equals(target)&&permission.isReadPermission()&&(!write||permission.isWritePermission()))return true;
        return false;
    }
    private void requireAccess(String treeValue,boolean write) throws IOException {
        if(treeValue==null||!grant(Uri.parse(treeValue),write))throw new IOException("Folder access is unavailable or revoked. Choose the folder again (More > Choose folder).");
    }
    void enroll(Uri chosen,int providerFlags) {
        if(busy)return;
        if(queryCancellation!=null)queryCancellation.cancel();generation++;loading=true;notifyUi();
        int actual=providerFlags&(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        worker.execute(()->{
            String error=null;boolean canWrite=false;String root=null;
            try {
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
                if(closed)return;loading=false;
                if(failure!=null){publish(failure);return;}
                tree=chosen.toString();writable=write;path.clear();path.add(rootValue);
                message=write?"Folder access granted.":"Read-only folder grant. Browsing, preview and Copy are available.";load();
            });
        });
    }
    void load() {
        if(closed||busy||tree==null||current()==null)return;
        int version=++generation;if(queryCancellation!=null)queryCancellation.cancel();
        CancellationSignal signal=new CancellationSignal();queryCancellation=signal;
        final String chosen=tree,here=current();loading=true;folder=null;entries.clear();notifyUi();
        worker.execute(()->{
            List<FilesTransfer.Info> found=new ArrayList<>();FilesTransfer.Info metadata=null;String error=null;boolean canWrite=false;
            try {
                requireAccess(chosen,false);canWrite=grant(Uri.parse(chosen),true);
                SafFiles store=new SafFiles(resolver,signal);metadata=store.info(here);
                if(!metadata.directory)throw new IOException("Folder is no longer available. Go up or choose a folder again.");
                found=store.children(here);Collections.sort(found,Comparator.comparing((FilesTransfer.Info i)->!i.directory).thenComparing(i->i.name,String.CASE_INSENSITIVE_ORDER));
            }catch(Exception e){error=explain(e);}
            final List<FilesTransfer.Info> rows=found;final FilesTransfer.Info item=metadata;final String failure=error;final boolean write=canWrite;
            main.post(()->{
                if(closed||version!=generation)return;loading=false;writable=write;entries.clear();
                if(failure==null){folder=item;title=item.name;entries.addAll(rows);message=(write?"":"Read-only. ")+(rows.isEmpty()?"Folder is empty.":rows.size()+" items.");}
                else{folder=null;message=failure;}
                notifyUi();
            });
        });
    }
    void enter(FilesTransfer.Info entry){if(busy||loading||!entry.directory)return;path.add(entry.uri);load();}
    boolean up(){if(busy||loading||path.size()<2)return false;path.remove(path.size()-1);load();return true;}
    void publish(String value){message=value;result=value;resultVersion++;notifyUi();}
    private interface Work {String run(SafFiles store) throws Exception;}
    private void mutate(String operation,Work action,Runnable completed) {
        if(closed||loading||busy||current()==null)return;
        busy=true;message=operation;notifyUi();final String chosen=tree;
        worker.execute(()->{
            String outcome;boolean started=false;
            try {
                requireAccess(chosen,true);
                if(!prefs.edit().putString("pending",operation).commit())throw new IOException("Could not save operation journal. No write started.");
                started=true;outcome=action.run(new SafFiles(resolver));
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
    private FilesTransfer.Info createChecked(SafFiles store,String here,String mime,String name) throws Exception {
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
            FilesTransfer.Info now=store.info(selected.uri);if(!now.identity.equals(selected.identity))throw new IOException("Selected document changed. Refresh.");
            FilesTransfer.checkNames(store,here,name,null); // Even a case-only conflict refuses replacement.
            Uri changed=DocumentsContract.renameDocument(resolver,Uri.parse(selected.uri),name);
            if(changed==null)throw new IOException("Provider did not confirm rename. Inspect the folder.");
            return "Renamed to "+store.info(changed.toString()).name+".";},()->{if(selected.uri.equals(clipboardUri)){clipboardUri=null;clipboardName=null;}});
    }
    void delete(FilesTransfer.Info selected) {
        mutate("Deleting "+selected.name,store->{
            FilesTransfer.Info now=store.info(selected.uri);
            if(!now.identity.equals(selected.identity)||!now.name.equals(selected.name)||now.size!=selected.size||now.modified!=selected.modified)
                throw new IOException("Selected document changed. Refresh and confirm deletion again.");
            if(!now.deletable)throw new IOException("Provider does not allow deletion.");
            // Refuse recursive deletion. A complete empty listing is required for a folder.
            if(now.directory&&!store.children(now.uri).isEmpty())throw new IOException("Non-empty folder deletion is unsupported. Remove its files individually first.");
            return store.delete(selected.uri)?"Deleted "+selected.name+".":"Deletion was not confirmed. Inspect the folder before retrying.";
        },()->{if(selected.uri.equals(clipboardUri)){clipboardUri=null;clipboardName=null;}});
    }
    void paste(String name) {
        if(clipboardUri==null||busy||loading)return;
        final String source=clipboardUri,here=current();final boolean cut=clipboardCut;
        FilesTransfer.Job job=new FilesTransfer.Job();transfer=job;
        mutate(cut?"Moving file":"Copying file",store->FilesTransfer.run(store,source,here,name,cut,job),()->{
            if(cut){clipboardUri=null;clipboardName=null;clipboardCut=false;}
        });
    }
    void preview(FilesTransfer.Info entry) {
        if(busy||loading)return;busy=true;message="Opening "+entry.name;notifyUi();
        worker.execute(()->{
            String text=null,error=null;Bitmap bitmap=null;boolean external=false;
            try {
                SafFiles store=new SafFiles(resolver);FilesTransfer.Info info=store.info(entry.uri);
                if(!info.regular)throw new IOException("Virtual/partial documents cannot be previewed. Use a complete regular file.");
                if(info.mime.startsWith("text/")||info.name.toLowerCase(Locale.ROOT).endsWith(".txt")) {
                    try(InputStream input=store.read(entry.uri);ByteArrayOutputStream output=new ByteArrayOutputStream()) {
                        byte[] bytes=new byte[4096];int count;
                        while((count=input.read(bytes))!=-1){if(output.size()+count>32768)throw new IOException("Native text preview supports UTF-8 files up to 32 KiB. This file is too large to preview here.");output.write(bytes,0,count);}
                        text=StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(output.toByteArray())).toString();
                    }
                }else if(info.mime.startsWith("image/")) {
                    BitmapFactory.Options options=new BitmapFactory.Options();options.inJustDecodeBounds=true;
                    try(InputStream input=store.read(entry.uri)){BitmapFactory.decodeStream(input,null,options);}
                    if(options.outWidth<=0||options.outHeight<=0){external=true;}
                    else {options.inJustDecodeBounds=false;options.inSampleSize=1;while(options.outWidth/options.inSampleSize>640||options.outHeight/options.inSampleSize>640)options.inSampleSize*=2;
                        try(InputStream input=store.read(entry.uri)){bitmap=BitmapFactory.decodeStream(input,null,options);}
                        if(bitmap==null)external=true;
                    }
                }else external=true;
            }catch(CharacterCodingException e){external=true;}
            catch(Exception e){error=explain(e);}
            final String value=text,failure=error;final Bitmap image=bitmap;final boolean outside=external;
            main.post(()->{
                busy=false;if(closed){if(image!=null)image.recycle();return;}
                if(failure!=null)publish(failure);
                else if(outside){boundaryEntry=entry;boundaryAction="view";boundaryVersion++;notifyUi();}
                else{clearPreview();previewEntry=entry;previewText=value;previewBitmap=image;previewVersion++;notifyUi();}
            });
        });
    }
    void prepareBoundary(FilesTransfer.Info entry,String action) {
        if(busy||loading)return;busy=true;notifyUi();worker.execute(()->{
            String error=null;
            try{FilesTransfer.Info now=new SafFiles(resolver).info(entry.uri);if(!now.regular)throw new IOException("Only complete regular files can be shared or opened externally.");}
            catch(Exception e){error=explain(e);}
            final String failure=error;main.post(()->{busy=false;if(closed)return;
                if(failure!=null)publish(failure);else{boundaryEntry=entry;boundaryAction=action;boundaryVersion++;notifyUi();}});
        });
    }
    void clearPreview(){if(previewBitmap!=null)previewBitmap.recycle();previewBitmap=null;previewText=null;previewEntry=null;}
    void release(boolean configurationChange) {
        listener=null;
        if(configurationChange)return;
        closed=true;if(queryCancellation!=null)queryCancellation.cancel();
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
