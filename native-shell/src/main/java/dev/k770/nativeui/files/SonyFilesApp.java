package dev.k770.nativeui.files;

import android.app.Activity;
import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import java.io.IOException;
import java.util.*;
import dev.k770.nativeui.SonyApp;
import dev.k770.nativeui.SonyEditor;
import dev.k770.nativeui.SonyUi;

/** Original Sony Canvas file surface. Android is used only at explicit permission/export boundaries. */
public final class SonyFilesApp implements SonyApp {
    public static final int REQUEST_TREE=7301;
    private static final String BROWSE="browse",MORE="more",EDITOR="editor",CONFIRM="confirm",RESULT="result",PREVIEW="preview",BOUNDARY="boundary";
    private final SonyUi ui;
    private final SonyEditor editor=new SonyEditor();
    private final Handler main=new Handler(Looper.getMainLooper());
    private final Map<String,String> labels=new HashMap<>();
    private FilesSession session;
    private String mode=BROWSE,editorAction="",pendingName="",resultBody="",menuReturn=BROWSE;
    private FilesTransfer.Info target;
    private int selected,menuSelected,scroll,seenResult,seenPreview,seenBoundary;
    private boolean foreground,destroyed,ticking;
    private List<String> previewLines;
    private String wrappedText;
    private static final String[] ACTIONS={"Open","New file","New folder","Rename","Delete","Copy","Cut","Paste","Send","Details","Refresh","Choose folder"};
    public SonyFilesApp(SonyUi ui){this.ui=ui;editor.maximum=32768;}
    @Override public String appId(){return "files";}
    private void ensure(Bundle state) {
        if(session!=null)return;
        session=FilesSession.obtain(ui.activity,state==null?null:state.getString("session"));
        session.listener=this::changed;session.start(state);
    }
    @Override public boolean open(String originalEntryId,Bundle arguments) {
        if(!"FileManager".equals(originalEntryId))return false;
        ensure(null);foreground=true;changed();ui.invalidate();return true;
    }
    private String label(String english) {
        String cached=labels.get(english);if(cached!=null)return cached;
        try{cached=ui.text(english);}catch(IOException missing){cached=english;}
        labels.put(english,cached);return cached;
    }
    private String title() throws IOException {return ui.label("DB_DATABROWSER_TXT");}
    private FilesTransfer.Info selectedEntry() {
        return selected>=0&&selected<session.entries.size()?session.entries.get(selected):null;
    }
    private void changed() {
        if(destroyed||session==null)return;
        selected=Math.min(Math.max(0,selected),Math.max(0,session.entries.size()-1));
        if(foreground&&!session.busy) {
            if(seenResult!=session.resultVersion){seenResult=session.resultVersion;resultBody=session.result;mode=RESULT;scroll=0;}
            else if(seenPreview!=session.previewVersion){seenPreview=session.previewVersion;mode=PREVIEW;scroll=0;previewLines=null;}
            else if(seenBoundary!=session.boundaryVersion){seenBoundary=session.boundaryVersion;mode=BOUNDARY;scroll=0;}
        }
        if(session.busy&&foreground&&!ticking){ticking=true;main.post(tick);}
        ui.invalidate();
    }
    private final Runnable tick=new Runnable(){@Override public void run(){
        if(destroyed||!foreground||session==null||!session.busy){ticking=false;return;}
        ui.invalidate();main.postDelayed(this,250);
    }};
    private String progress() {
        FilesTransfer.Job job=session.transfer;
        if(job==null)return session.message;
        return (job.cancelled?"Cancellation requested; waiting for provider.":job.phase)+"\n"+job.bytes
                +(job.size<0?" bytes":" / "+job.size+" bytes")+"\n"
                +(job.deletionStarted?"Source deletion is finishing.":"Cancel keeps the source; a destination may remain.");
    }
    @Override public void draw(Canvas canvas) throws IOException {
        ensure(null);ui.background(canvas);
        if(session.busy){ui.message(canvas,title(),progress(),0,"",label(session.transfer!=null&&!session.transfer.deletionStarted?"Cancel":"Back"));return;}
        if(EDITOR.equals(mode)){ui.editor(canvas,label(editorAction.equals("content")?"New file":editorAction.equals("rename")?"Rename":editorAction.equals("folder")?"New folder":editorAction.equals("paste")?"Paste":"New file"),editor,label(editorAction.equals("content")?"Save":"OK"),label("Cancel"));return;}
        if(CONFIRM.equals(mode)){ui.message(canvas,label("Delete"),"Delete "+(target==null?"":target.name)+"?\nThis permanently removes the selected item. Folders must be empty.",scroll,label("Yes"),label("No"));return;}
        if(RESULT.equals(mode)){ui.message(canvas,title(),resultBody,scroll,label("OK"),label("Back"));return;}
        if(BOUNDARY.equals(mode)) {
            String action="share".equals(session.boundaryAction)?"Send opens Android's share chooser. Choose an app to receive this file.":"This format is unsupported by the native preview. Open it in an Android viewer?";
            ui.message(canvas,title(),action,scroll,label("Continue"),label("Back"));return;
        }
        if(PREVIEW.equals(mode)){drawPreview(canvas);return;}
        if(MORE.equals(mode)) {
            List<String> rows=new ArrayList<>();
            if(PREVIEW.equals(menuReturn)){rows.add(label("Send"));if(session.previewText!=null)rows.add(label("Edit"));rows.add(label("Details"));}
            else for(String action:ACTIONS)rows.add(label(action)+(action.equals("Paste")&&session.clipboardName!=null?" "+session.clipboardName:""));
            ui.list(canvas,label("More"),rows,menuSelected,label("Select"),label("Back"));return;
        }
        if(session.tree==null){ui.message(canvas,title(),session.loading?"Loading folder access...":"Choose a folder to grant access. Android's folder picker is used only to enroll permission; file browsing stays here.",scroll,label("Select"),label("Back"));return;}
        if(session.loading){ui.message(canvas,title(),"Loading folder...",0,label("More"),label("Back"));return;}
        if(session.entries.isEmpty()){ui.message(canvas,session.title,session.message,scroll,label("More"),label("Back"));return;}
        List<String> rows=new ArrayList<>();for(FilesTransfer.Info entry:session.entries)rows.add((entry.directory?"> ":"")+entry.name);
        ui.list(canvas,session.title,rows,selected,label("More"),label("Back"));
    }
    private void drawPreview(Canvas canvas) throws IOException {
        ui.title(canvas,session.previewEntry==null?title():session.previewEntry.name);
        if(session.previewBitmap!=null) {
            Bitmap bitmap=session.previewBitmap;float scale=Math.min(232f/bitmap.getWidth(),222f/bitmap.getHeight());
            float width=bitmap.getWidth()*scale,height=bitmap.getHeight()*scale;
            Paint paint=new Paint();paint.setFilterBitmap(false);
            canvas.drawBitmap(bitmap,null,new RectF((240-width)/2,64+(222-height)/2,(240+width)/2,64+(222+height)/2),paint);
        }else {
            String text=session.previewText==null?"":session.previewText;
            if(previewLines==null||!text.equals(wrappedText)){previewLines=ui.wrap(text,20,230);wrappedText=text;}
            int first=Math.min(Math.max(0,scroll),Math.max(0,previewLines.size()-9));
            for(int i=0;i<9&&first+i<previewLines.size();i++)ui.text(canvas,previewLines.get(first+i),4,84+i*23,20,ui.artwork.color("Text"));
        }
        ui.softkeys(canvas,label("More"),label("Back"));
    }
    @Override public boolean key(int key,int unicode,int repeat) {
        ensure(null);
        if(session.busy){if((key==RSK||key==BACK||key==CLEAR)&&session.transfer!=null){session.transfer.cancel();ui.invalidate();}return true;}
        if(EDITOR.equals(mode)) {
            if(key==RSK||key==BACK){mode=BROWSE;editor.commit();}
            else if(key==LSK||key==SELECT)commitEditor();
            else if(key==UP||key==DOWN){editor.commit();}
            else editor.key(key,unicode,repeat);
            ui.invalidate();return true;
        }
        if(CONFIRM.equals(mode)) {
            if(key==RSK||key==BACK){mode=BROWSE;target=null;}
            else if(key==LSK||key==SELECT){FilesTransfer.Info item=target;mode=BROWSE;target=null;if(item!=null)session.delete(item);}
            ui.invalidate();return true;
        }
        if(RESULT.equals(mode)||BOUNDARY.equals(mode)) {
            if(key==UP)scroll=Math.max(0,scroll-1);else if(key==DOWN)scroll++;
            else if(key==RSK||key==BACK){mode=BROWSE;scroll=0;}
            else if(key==LSK||key==SELECT){if(BOUNDARY.equals(mode))launchBoundary();else{mode=BROWSE;scroll=0;}}
            ui.invalidate();return true;
        }
        if(PREVIEW.equals(mode)) {
            if(key==UP)scroll=Math.max(0,scroll-1);else if(key==DOWN)scroll++;
            else if(key==RSK||key==BACK){mode=BROWSE;session.clearPreview();previewLines=null;scroll=0;}
            else if(key==LSK||key==MENU){menuReturn=PREVIEW;mode=MORE;menuSelected=0;}
            ui.invalidate();return true;
        }
        if(MORE.equals(mode)) {
            int size=PREVIEW.equals(menuReturn)?session.previewText==null?2:3:ACTIONS.length;
            if(key==UP)menuSelected=(menuSelected+size-1)%size;else if(key==DOWN)menuSelected=(menuSelected+1)%size;
            else if(key==RSK||key==BACK)mode=menuReturn;
            else if(key==SELECT||key==LSK)performMenu();ui.invalidate();return true;
        }
        if(key==RSK||key==BACK){if(!session.up())ui.exit();}
        else if(key==LSK||key==MENU){if(session.tree==null)chooseFolder();else{menuReturn=BROWSE;mode=MORE;menuSelected=0;}}
        else if(key==UP)selected=Math.max(0,selected-1);
        else if(key==DOWN)selected=Math.min(Math.max(0,session.entries.size()-1),selected+1);
        else if(key==LEFT){session.up();selected=0;}
        else if(key==SELECT||key==RIGHT){if(session.tree==null)chooseFolder();else openSelected();}
        ui.invalidate();return true;
    }
    private void performMenu() {
        if(PREVIEW.equals(menuReturn)) {
            target=session.previewEntry;mode=PREVIEW;
            if(menuSelected==0&&target!=null)session.prepareBoundary(target,"share");
            else if(menuSelected==1&&session.previewText!=null){
                pendingName="";editorAction="content";editor.maximum=32768;editor.set(session.previewText);mode=EDITOR;
                // Save-as always creates a new file, preserving the original on provider failures.
            }else if(target!=null)details(target);
            return;
        }
        String action=ACTIONS[menuSelected];mode=BROWSE;FilesTransfer.Info item=selectedEntry();
        if(action.equals("Choose folder")){chooseFolder();return;}
        if(action.equals("Refresh")){session.load();return;}
        if(action.equals("New file")||action.equals("New folder")||action.equals("Paste")) {
            if(!canCreate())return;
            if(action.equals("Paste")&&session.clipboardUri==null){show("Select a regular file and choose Copy or Cut first.");return;}
            editorAction=action.equals("New folder")?"folder":action.equals("Paste")?"paste":"name";
            editor.maximum=180;editor.set(action.equals("Paste")?session.clipboardName:action.equals("New file")?"New file.txt":"New folder");mode=EDITOR;return;
        }
        if(item==null){show("Select a file first.");return;}
        target=item;
        if(action.equals("Open")){openSelected();return;}
        if(action.equals("Details")){details(item);return;}
        if(action.equals("Send")){session.prepareBoundary(item,"share");return;}
        if(action.equals("Copy")||action.equals("Cut")) {
            if(!item.regular){show("Directory, virtual, and partial-document transfers are unsupported. Choose a regular file.");return;}
            if(action.equals("Cut")&&(!item.deletable||!session.writable)){show("This source is read-only or cannot be deleted. Use Copy.");return;}
            session.clipboardUri=item.uri;session.clipboardName=item.name;session.clipboardCut=action.equals("Cut");show(action+": "+item.name+". Open a destination folder and choose Paste.");return;
        }
        if(!session.writable){show("Folder access is read-only. Choose the folder again to grant write access.");return;}
        if(action.equals("Rename")){editorAction="rename";editor.maximum=180;editor.set(item.name);mode=EDITOR;}
        else if(action.equals("Delete")){if((!item.regular&&!item.directory)||!item.deletable){show("This provider cannot delete the selected item. Only regular files and empty folders are supported.");return;}mode=CONFIRM;scroll=0;}
    }
    private boolean canCreate() {
        if(session.loading){show("Wait for the folder to finish loading, or choose another folder.");return false;}
        if(!session.writable||session.folder==null||!session.folder.creatable){show("This folder is unavailable or read-only. Choose a folder with write access.");return false;}return true;
    }
    private void commitEditor() {
        editor.commit();String value=editor.text;
        if(editorAction.equals("content")) {
            if(pendingName.isEmpty()){ // Editing a preview uses Save as, never truncates the original.
                pendingText=value;editorAction="save_as";editor.maximum=180;editor.set("Copy.txt");ui.invalidate();return;
            }
            mode=BROWSE;session.newText(pendingName,value);pendingName="";return;
        }
        try{FilesTransfer.validName(value);}catch(IOException invalid){resultBody=invalid.getMessage();mode=RESULT;return;}
        if(editorAction.equals("name")){pendingName=value;editorAction="content";editor.maximum=32768;editor.set("");}
        else if(editorAction.equals("save_as")){mode=BROWSE;if(canCreate())session.newText(value,pendingText);pendingText="";}
        else if(editorAction.equals("folder")){mode=BROWSE;session.newFolder(value);}
        else if(editorAction.equals("paste")){mode=BROWSE;session.paste(value);}
        else if(editorAction.equals("rename")){mode=BROWSE;if(target!=null){if(value.equals(target.name))show("Name unchanged.");else session.rename(target,value);}}
    }
    private String pendingText="";
    private void openSelected(){FilesTransfer.Info item=selectedEntry();if(item==null)return;if(item.directory){session.enter(item);selected=0;}else session.preview(item);}
    private void details(FilesTransfer.Info item){show(item.name+"\n"+item.mime+"\n"+(item.size<0?"Size unavailable":item.size+" bytes")+"\n"+(item.writable&&session.writable?"Writable":"Read-only")+(item.directory?"\nFolder transfers unsupported. Only empty folders can be deleted.":""));}
    private void show(String body){resultBody=body;mode=RESULT;scroll=0;ui.invalidate();}
    private void chooseFolder() {
        if(session.busy)return;
        Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                |Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION|Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
        try{ui.activity.startActivityForResult(intent,REQUEST_TREE);}catch(ActivityNotFoundException missing){show("No folder permission provider is installed.");}
    }
    private void launchBoundary() {
        FilesTransfer.Info item=session.boundaryEntry;mode=BROWSE;if(item==null)return;
        Uri uri=Uri.parse(item.uri);Intent intent;
        if("share".equals(session.boundaryAction)) {
            Intent send=new Intent(Intent.ACTION_SEND).setType(item.mime).putExtra(Intent.EXTRA_STREAM,uri)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            send.setClipData(ClipData.newRawUri(item.name,uri));
            intent=Intent.createChooser(send,label("Send"));intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        }else {intent=new Intent(Intent.ACTION_VIEW).setDataAndType(uri,item.mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            intent.setClipData(ClipData.newRawUri(item.name,uri));}
        session.boundaryEntry=null;
        try{ui.activity.startActivity(intent);}catch(ActivityNotFoundException missing){show("No Android app supports this file format.");}
        catch(SecurityException denied){show("File access was revoked. Choose the folder again.");}
    }
    @Override public void activityResult(int request,int result,Intent data) {
        if(request!=REQUEST_TREE)return;ensure(null);mode=BROWSE;
        if(result==Activity.RESULT_OK&&data!=null&&data.getData()!=null)session.enroll(data.getData(),data.getFlags());
        else show("Folder permission was not changed.");
    }
    @Override public void permissionResult(int request,String[] permissions,int[] grants) { /* SAF grants; no runtime permissions. */ }
    @Override public void resume(){foreground=true;if(session!=null){session.listener=this::changed;changed();}}
    @Override public void pause(){foreground=false;main.removeCallbacks(tick);ticking=false;}
    @Override public Bundle save() {
        ensure(null);Bundle state=session.save();state.putString("mode",mode);state.putInt("selected",selected);state.putInt("menu_selected",menuSelected);
        state.putString("menu_return",menuReturn);state.putInt("scroll",scroll);state.putString("editor_action",editorAction);
        state.putString("pending_name",pendingName);state.putString("pending_text",pendingText);state.putBundle("editor",editor.save());
        state.putString("result_body",resultBody);state.putInt("seen_result",seenResult);state.putInt("seen_preview",seenPreview);state.putInt("seen_boundary",seenBoundary);
        if(target!=null)state.putString("target_uri",target.uri);return state;
    }
    @Override public void restore(Bundle state) {
        if(state==null)return;ensure(state);mode=state.getString("mode",BROWSE);selected=state.getInt("selected");menuSelected=state.getInt("menu_selected");
        menuReturn=state.getString("menu_return",BROWSE);scroll=state.getInt("scroll");editorAction=state.getString("editor_action","");
        pendingName=state.getString("pending_name","");pendingText=state.getString("pending_text","");editor.restore(state.getBundle("editor"));
        resultBody=state.getString("result_body","");seenResult=state.getInt("seen_result");seenPreview=state.getInt("seen_preview");seenBoundary=state.getInt("seen_boundary");
        String targetUri=state.getString("target_uri");if(targetUri!=null)for(FilesTransfer.Info entry:session.entries)if(entry.uri.equals(targetUri))target=entry;
        if((CONFIRM.equals(mode)||(EDITOR.equals(mode)&&editorAction.equals("rename")))&&target==null){mode=BROWSE;}
        if(PREVIEW.equals(mode)&&session.previewEntry==null)mode=BROWSE;
        if(BOUNDARY.equals(mode)&&session.boundaryEntry==null)mode=BROWSE;
        if(MORE.equals(mode)&&PREVIEW.equals(menuReturn)&&session.previewEntry==null){mode=BROWSE;menuReturn=BROWSE;}
    }
    @Override public void destroy(){destroyed=true;foreground=false;main.removeCallbacks(tick);if(session!=null)session.release(ui.activity.isChangingConfigurations());}
}
