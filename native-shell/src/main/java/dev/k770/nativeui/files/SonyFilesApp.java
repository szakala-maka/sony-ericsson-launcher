package dev.k770.nativeui.files;

import android.app.Activity;
import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import java.io.File;
import java.io.IOException;
import java.util.*;
import dev.k770.nativeui.SonyApp;
import dev.k770.nativeui.SonyEditor;
import dev.k770.nativeui.SonyUi;
import static dev.k770.nativeui.files.PictureBrowser.isPicture;

/** Original Sony Canvas file surface. Android is used only at explicit permission/export boundaries. */
public final class SonyFilesApp implements SonyApp {
    public static final int REQUEST_TREE=7301,REQUEST_ACCESS=7302,REQUEST_LEGACY=7303;
    private static final String LOCATION_MORE="locations-more",ACCESS="access",ALL="All files access",USE="Use as",MANAGE="Manage file";
    private static final String BROWSE="browse",MORE="more",EDITOR="editor",CONFIRM="confirm",RESULT="result",PREVIEW="preview",BOUNDARY="boundary";
    private final SonyUi ui;
    private final PictureCanvas pictureCanvas;
    private static final String MEMORY="memory",LOCATION_SORT="locations-sort";
    private final MemoryStatus memory;
    private boolean chooseSend;
    SoundPanel sound;
    private static final String FIND="find-files",FIND_TITLE="Find files";
    private FindFiles finder;
    private boolean awaitingFolderFrame;
    private void findFiles(Bundle saved){
        if(saved==null&&(!browsingFolder()||chooseSend||marking||session.busy))return;
        if(finder==null)finder=new FindFiles(ui,session,uri->{
            mode=BROWSE;
            if(uri!=null){restoreSelection=uri;restoreIdentity=null;selected=0;awaitingFolderFrame=true;}
            ui.invalidate();
        });
        finder.open(saved);mode=FIND;
    }
    private static final String SOUND_INFO="sound-info";
    private dev.k770.nativeui.media.MusicLibraryView soundSheet;
    public void interruptSound(){
        SoundPanel panel=sound;sound=null;
        if(panel!=null){panel.close();ui.invalidate();}
    }
    private void playSound(){
        if(!foreground||!browsingFolder()||!ui.activity.hasWindowFocus())return;
        sound=new SoundPanel(ui,session.entries,selected,new SoundPanel.Host(){
            @Override public void select(int row){selected=row;}
            @Override public void exit(String action){
                int duration=sound.duration();
                interruptSound();
                if(INFO.equals(action))soundDetails(selectedEntry(),duration);
                else if(!action.isEmpty())performAction(action);
            }
        });
        sound.open();
    }
    private boolean missingCard(){
        return storageTab==1&&!session.places.isEmpty()&&places().isEmpty();
    }
    private boolean landscape,slideShow,returnToPicture,slidePaused,hidden;
    private long pausedAt;
    private String viewFolder;
    private int viewOverride=-1;
    private final FileListView fileList;
    private final FileOptionsView fileOptions;
    private final FileOptionsLabels fileLabels;
    private final FolderLayouts layouts;
    private static final String MARK="Mark",REVIEW="review",HELP="file-help";
    private final LinkedHashMap<String,FilesTransfer.Info> marks=new LinkedHashMap<>();
    private boolean marking;
    private int shareRequest;
    private String reviewAction;
    private List<FilesTransfer.Info> reviewRows;

    private static final String VIEW_MODE="View mode",SLIDES="Slide show",INFO="Information";
    private static final String SORT="Sort by",SEARCH="Search",PHOTO="Edit in PhotoDJ\u2122";
    private final SonyEditor editor=new SonyEditor();
    private final Handler main=new Handler(Looper.getMainLooper());
    private final Map<String,String> labels=new HashMap<>();
    private FilesSession session;
    private String mode=BROWSE,editorAction="",pendingName="",resultBody="",menuReturn=BROWSE;
    private FilesTransfer.Info target;
    private int selected,menuSelected,scroll,seenResult,seenPreview,seenBoundary;
    private boolean foreground,destroyed,ticking,waitingForAccess;
    private String restoreSelection,restoreIdentity;
    private List<String> previewLines;
    private String wrappedText;
    private String submenu="";
    private int parentIndex,storageTab;
    private final int[] storageRows=new int[3];
    public SonyFilesApp(SonyUi ui){this(ui,ui.activity.getSharedPreferences("sony_file_layouts",Context.MODE_PRIVATE));}
    SonyFilesApp(SonyUi ui,SharedPreferences prefs){
        this.ui=ui;
        layouts=new FolderLayouts(prefs);
        fileList=new FileListView(ui);fileOptions=new FileOptionsView(ui);fileLabels=new FileOptionsLabels(ui);
        pictureCanvas=new PictureCanvas(ui);memory=new MemoryStatus(ui);editor.maximum=32768;
    }
    @Override public String appId(){return "files";}
    private void ensure(Bundle state) {
        if(session!=null)return;
        session=FilesSession.obtain(ui.activity,state==null?null:state.getString("session"));
        session.listener=this::changed;session.start(state);
    }
    @Override public boolean open(String originalEntryId,Bundle arguments) {
        if(!"FileManager".equals(originalEntryId))return false;
        interruptSound();ensure(null);labels.clear();foreground=true;changed();ui.invalidate();return true;
    }
    private String label(String english) {
        String cached=labels.get(english);if(cached!=null)return cached;
        try{cached=ui.text(english);}catch(IOException missing){cached=english;}
        labels.put(english,cached);return cached;
    }
    private String option(String english){
        if(english.isEmpty())return "";
        if(FIND_TITLE.equals(english))return FindLabels.text(ui,english);
        String translated=fileLabels.t(english);
        return english.equals(translated)?label(english):translated;
    }
    private String title() throws IOException {return ui.label("DB_DATABROWSER_TXT");}
    private FilesTransfer.Info selectedEntry() {
        int index=selected-(session.clipboardItem==null?0:1);
        return index>=0&&index<session.entries.size()?session.entries.get(index):null;
    }
    private void changed() {
        if(destroyed||session==null)return;
        if(session.tree==null)chooseSend=false;
        if(marking&&(session.loading||!browsingFolder()))clearMarks();
        if(!session.loading&&session.ready){
            int count=session.tree==null?locations().size():rowCount();
            selected=Math.min(Math.max(0,selected),Math.max(0,count-1));
            if(restoreSelection!=null){
                if(session.tree==null){
                    List<StorageLocations.Place> places=places();
                    for(int i=0;i<places.size();i++)if(restoreSelection.equals(places.get(i).path))selected=i;
                }else for(int i=0;i<session.entries.size();i++)if(restoreSelection.equals(session.entries.get(i).uri)
                        &&(restoreIdentity==null||restoreIdentity.equals(session.entries.get(i).identity)))selected=i+(session.clipboardItem==null?0:1);
                restoreSelection=null;restoreIdentity=null;
            }
        }
        if(foreground&&!session.busy) {
            if(seenResult!=session.resultVersion){stopSlides();returnToPicture=false;seenResult=session.resultVersion;resultBody=session.result;mode=RESULT;scroll=0;}
            else if(seenPreview!=session.previewVersion){seenPreview=session.previewVersion;mode=PREVIEW;scroll=0;previewLines=null;
                int index=session.entries.indexOf(session.previewEntry);
                if(index>=0)selected=index;
                if(slideShow&&!slidePaused&&session.previewBitmap!=null)scheduleSlide();}
            else if(seenBoundary!=session.boundaryVersion){
                stopSlides();
                seenBoundary=session.boundaryVersion;scroll=0;
                if("photo".equals(session.boundaryAction))openPhoto();
                else if("video".equals(session.boundaryAction))openVideo();
                else if("vcard".equals(session.boundaryAction))openVCard();
                else if(Arrays.asList("theme","wallpaper","saver","startup").contains(session.boundaryAction))openDisplay();
                else mode=BOUNDARY;
            }
        }
        if(session.busy&&foreground&&!ticking){ticking=true;main.post(tick);}
        ui.invalidate();
    }
    private int layout(){
        String folder=session.current();
        if(folder!=null&&folder.equals(viewFolder)&&viewOverride>=0)return viewOverride;
        return layouts.mode(folder,session.pictures);
    }
    private boolean grid(){
        return browsingFolder()&&!session.entries.isEmpty()&&layout()<=FolderLayouts.THREE;
    }
    private int columns(){return layout()==FolderLayouts.FIVE?5:3;}
    private boolean viewingPicture(){
        return session!=null&&session.previewBitmap!=null&&
                (PREVIEW.equals(mode)||(MORE.equals(mode)&&PREVIEW.equals(menuReturn)));
    }
    @Override public boolean drawsOverStatus(){return viewingPicture()&&(!session.busy||session.openingPreview());}
    private final Runnable nextSlide=()->{
        if(foreground&&slideShow&&!slidePaused&&PREVIEW.equals(mode)&&!session.busy)browsePicture(1);
    };
    private void scheduleSlide(){main.removeCallbacks(nextSlide);main.postDelayed(nextSlide,3000);}
    private void stopSlides(){
        if(slidePaused&&session!=null)session.resumeAnimation(ui.animationTime()-pausedAt);
        slidePaused=slideShow=hidden=false;main.removeCallbacks(nextSlide);
    }
    private void slideKey(int key){
        if(key==BACK||key==END){stopSlides();landscape=false;return;}
        if(key==RSK||key==MENU){hidden=!hidden;return;}
        if(key==LSK||key==SELECT){
            slidePaused=!slidePaused;
            if(slidePaused){pausedAt=ui.animationTime();main.removeCallbacks(nextSlide);}
            else{session.resumeAnimation(ui.animationTime()-pausedAt);scheduleSlide();}
            return;
        }
        if(key==LEFT||key==RIGHT||key==UP||key==DOWN){
            main.removeCallbacks(nextSlide);
            browsePicture(key==LEFT||key==UP?-1:1);
        }
    }
    private void browsePicture(int direction){
        int next=session.pictures.adjacent(selected,direction);
        if(next==selected)return;
        session.preview(session.entries.get(next));
    }
    private final Runnable tick=new Runnable(){@Override public void run(){
        if(destroyed||!foreground||session==null||!session.busy){ticking=false;return;}
        ui.invalidate();main.postDelayed(this,250);
    }};
    private int dim(){return 0x60000000|(ui.artwork.themedColor("Popup_dim",0xff989898)&0xffffff);}
    private String progress() {
        FilesTransfer.Job job=session.transfer;
        if(job==null)return session.message;
        return (job.cancelled?"Cancellation requested; waiting for provider.":job.phase)+"\n"+job.bytes
                +(job.size<0?" bytes":" / "+job.size+" bytes")+"\n"
                +(job.deletionStarted?"Source deletion is finishing.":"Cancel keeps the source; a destination may remain.");
    }
    @Override public void draw(Canvas canvas) throws IOException {
        ensure(null);ui.background(canvas);
        if(sound!=null){sound.draw(canvas);return;}
        if(FIND.equals(mode)){finder.draw(canvas);return;}
        if(session.openingPreview()){
            if(viewingPicture())drawPreview(canvas);
            else if(browsingFolder())drawFolder(canvas);
            else ui.title(canvas,title());
            if(!slideShow)hourglass(canvas);return;
        }
        if(session.busy){
            FilesTransfer.Job job=session.transfer;
            ui.message(canvas,title(),progress(),0,"",job!=null&&!job.deletionStarted?label("Cancel"):"");
            if(job!=null)ui.transferBar(canvas,job.bytes,job.size);
            return;
        }
        if(MEMORY.equals(mode)){
            if(browsingFolder())drawFolder(canvas);else drawLocations(canvas);
            memory.draw(canvas);return;
        }
        if((LOCATION_MORE.equals(mode)||LOCATION_SORT.equals(mode))&&session.tree==null&&!session.loading){
            drawLocations(canvas);canvas.drawColor(dim());
            boolean sort=LOCATION_SORT.equals(mode);
            ui.messageMore(canvas,Arrays.asList(label("Send"),label(SORT),label("Memory status"),label(INFO)),
                    sort?1:menuSelected,label("Select"),"",2);
            if(sort)drawSort(canvas);
            return;
        }
        if(ACCESS.equals(mode)){
            String body=Build.VERSION.SDK_INT>=30
                    ?"All files access lets File manager read, change and delete files across shared storage. Continue to Android settings to allow or revoke it. For one folder only, go back and select Choose folder."
                    :"Storage permission lets File manager read, change and delete shared files. Continue for Android permissions or go back and select Choose folder.";
            ui.message(canvas,title(),body,scroll,label("Continue"),label("Back"));return;
        }
        if(EDITOR.equals(mode)){
            String heading=SEARCH.equals(editorAction)?SEARCH:editorAction.equals("rename")?"Rename":
                    editorAction.equals("folder")?"New folder":editorAction.equals("paste")?"Paste":"New file";
            ui.editor(canvas,label(heading),editor,label(editorAction.equals("content")?"Save":"OK"),label("Cancel"));return;
        }
        if(HELP.equals(mode)){
            ui.message(canvas,option(actions().get(menuSelected)),resultBody,scroll,label("OK"),"");return;
        }
        if(REVIEW.equals(mode)){
            StringBuilder body=new StringBuilder(label(reviewAction)).append(" ").append(reviewRows.size()).append(" files?");
            if("Delete".equals(reviewAction))body.append("\nThis is permanent.");
            else if("Send".equals(reviewAction))body.append("\nChoose an Android app next.");
            else body.append("\nTo ").append(session.title).append("\nExisting files will not be replaced.");
            for(FilesTransfer.Info row:reviewRows)body.append('\n').append(row.name);
            ui.message(canvas,title(),body.toString(),scroll,label("Yes"),label("No"));return;
        }
        if(CONFIRM.equals(mode)){ui.message(canvas,label("Delete"),(target==null?"":target.name)+"\n"+label(target!=null&&target.directory?"Delete folder?":"Delete file?")+"\nThis is permanent. Folders must be empty.",scroll,label("Yes"),label("No"));return;}
        if(SOUND_INFO.equals(mode)){
            if(soundSheet==null)soundSheet=new dev.k770.nativeui.media.MusicLibraryView(ui);
            scroll=soundSheet.sheet(canvas,SoundLabels.text(ui,INFO),resultBody,scroll);
            return;
        }
        if(RESULT.equals(mode)){ui.message(canvas,title(),resultBody,scroll,label("OK"),label("Back"));return;}
        if(BOUNDARY.equals(mode)) {
            String action="share".equals(session.boundaryAction)?"Send opens Android's share chooser. Choose an app to receive this file.":"Open this file in an Android viewer?";
            ui.message(canvas,title(),action,scroll,label("Continue"),label("Back"));return;
        }
        if(PREVIEW.equals(mode)){drawPreview(canvas);return;}
        if(MORE.equals(mode)) {
            if(SLIDES.equals(submenu)&&viewingPicture()){
                drawPreview(canvas);canvas.drawColor(dim());
                List<String> rows=new ArrayList<>();
                for(String action:topActions())rows.add(label(action));
                ui.messageMore(canvas,rows,parentIndex,label("Select"),"");
                Paint paint=new Paint();
                paint.setColor(dim());canvas.drawRect(28,126,240,289,paint);
                paint.setColor(ui.artwork.color("Morelist_frame"));canvas.drawRect(116,202,240,274,paint);
                paint.setColor(ui.artwork.color("Morelist"));canvas.drawRect(117,203,238,272,paint);
                canvas.drawBitmap(ui.firmwareSized("Morelist_highlight_image",120,33),118,ui.movingPanelY("slides",207+31*menuSelected),null);
                for(int i=0;i<2;i++)ui.text(canvas,label(i==0?"Portrait":"Landscape"),121,231+31*i,24,
                        ui.artwork.color(i==menuSelected?"Morelist_highlight_text":"Morelist_text"));
                return;
            }
            if(BROWSE.equals(menuReturn)&&browsingFolder()&&!session.entries.isEmpty()){
                drawFolder(canvas);
                drawOptions(canvas,topActions(),submenu.isEmpty()?menuSelected:parentIndex,false);
                if(!submenu.isEmpty())drawOptions(canvas,actions(),menuSelected,true);
                return;
            }
            List<String> rows=new ArrayList<>();
            for(String action:actions())rows.add(label(action)+(hasSubmenu(action)?"  >":""));
            if(viewingPicture()){
                drawPreview(canvas);
                canvas.drawColor(0x60808080);
                ui.messageMore(canvas,rows,menuSelected,label("Select"),"");return;
            }
            ui.list(canvas,label(submenu.isEmpty()?"More":submenu),rows,menuSelected,label("Select"),label("Back"));return;
        }
        if(session.tree==null){
            if(!session.ready||session.loading)hourglass(canvas);
            else drawLocations(canvas);
            return;
        }
        if(session.loading){hourglass(canvas);return;}
        boolean picking=session.clipboardItem!=null;
        if(filtered()&&rowCount()==0){ui.message(canvas,label(SEARCH),session.view.query+"\n"+label("No matches"),0,label(SEARCH),label("Back"));return;}
        if(session.folder==null||rowCount()==0){ui.message(canvas,session.title,session.message,scroll,label("More"),label("Back"));return;}
        if(!picking){drawFolder(canvas);awaitingFolderFrame=false;return;}
        List<String> rows=new ArrayList<>();
        rows.add(label("New folder"));
        for(FilesTransfer.Info entry:session.entries)rows.add((entry.directory?"> ":"")+entry.name);
        ui.list(canvas,heading(),rows,selected,label(selectedEntry()==null?"Add":"Open"),label("Paste"));
    }
    private void hourglass(Canvas canvas)throws IOException{
        canvas.drawBitmap(ui.artwork.icon(60246),87,127,null);
    }
    private boolean browsingFolder(){return !session.loading&&session.folder!=null&&session.clipboardItem==null;}
    private boolean filtered(){return browsingFolder()&&!session.view.query.isEmpty();}
    private String heading(){return filtered()?label(SEARCH)+" "+session.view.query:session.title;}
    private void drawOptions(Canvas canvas,List<String> items,int row,boolean child)throws IOException{
        int[] arrows=new int[items.size()];int count=0;
        List<String> translated=new ArrayList<>();
        for(int i=0;i<items.size();i++){
            String item=items.get(i);
            translated.add(option(item));
            if(!child&&hasSubmenu(item))arrows[count++]=i;
        }
        fileOptions.draw(canvas,translated,row,Arrays.copyOf(arrows,count),child);
    }
    private void drawFolder(Canvas canvas)throws IOException{
        FilesTransfer.Info item=selectedEntry();
        if(item==null){hourglass(canvas);return;}
        String left=marking?(!item.regular?"":marks.containsKey(item.uri)?"Unmark":MARK):
                chooseSend&&item.regular?"Send":isPicture(item)?"View":PictureBrowser.isVideo(item)||SoundSource.supports(item)?"Play":"Open";
        String right="More";
        String action="Play".equals(left)&&SoundSource.supports(item)?SoundLabels.text(ui,left):option(left);
        String title=heading();
        Set<String> marked=marking?marks.keySet():null;
        if(grid())pictureCanvas.grid(canvas,session,selected,title,action,option(right),columns(),marked);
        else fileList.draw(canvas,session,selected,title,action,option(right),layout()==FolderLayouts.THUMB_LIST,marked,AndroidFiles.direct(session.tree)?storageTab:0);
    }
    private void drawSort(Canvas canvas)throws IOException{
        Paint paint=new Paint();
        paint.setColor(dim());canvas.drawRect(28,95,240,289,paint);
        paint.setColor(ui.artwork.color("Morelist_frame"));canvas.drawRect(125,142,240,275,paint);
        paint.setColor(ui.artwork.color("Morelist"));canvas.drawRect(126,143,238,273,paint);
        int save=canvas.save();canvas.clipRect(126,143,238,273);
        for(int i=0;i<FolderView.SORTS.size();i++){
            int y=148+i*31;
            if(i==menuSelected)canvas.drawBitmap(ui.firmwareSized("Morelist_highlight_image",112,33),126,y,null);
            ui.text(canvas,label(FolderView.SORTS.get(i)),130,y+24,25,
                    ui.artwork.color(i==menuSelected?"Morelist_highlight_text":"Morelist_text"));
        }
        canvas.restoreToCount(save);
    }
    private int rowCount(){return session.entries.size()+(session.clipboardItem==null?0:1);}
    private List<StorageLocations.Place> places(){return StorageLocations.filter(session.places,storageTab);}
    private void drawLocations(Canvas c)throws IOException{
        String heading=label(StorageLocations.TITLES[storageTab]);
        if(session.clipboardItem!=null)heading=label(session.clipboardCut?"Move to:":"Copy to:")+" "+heading;
        if(missingCard()){
            ui.storageRows(c,heading,storageTab,Collections.emptyList(),new int[0],0,"","");
            c.drawBitmap(ui.artwork.icon(60939),22,116,null);
            String warning=label("Memory Stick not inserted");
            List<String> lines=ui.wrap(warning,25,220);
            for(int i=0;i<Math.min(3,lines.size());i++)
                ui.centered(c,lines.get(i),Math.min(248,277-29*(lines.size()-1))+29*i,25,ui.artwork.color("Text"));
            return;
        }
        List<StorageLocations.Place> places=places();
        List<String> names=locations();
        int[] icons=new int[names.size()];
        for(int i=0;i<places.size();i++)icons[i]=places.get(i).icon;
        boolean folder=selected<places.size();
        ui.storageRows(c,heading,storageTab,names,icons,selected,label(folder?"Open":"Select"),label(folder&&session.clipboardItem==null?"More":"Back"));
    }
    private List<String> locations(){
        List<String> rows=new ArrayList<>();
        List<StorageLocations.Place> places=places();
        for(StorageLocations.Place place:places){
            String name=place.title;
            for(StorageLocations.Place other:places)if(other!=place&&other.title.equals(name)){
                name=(place.root.primary?"Phone":place.root.label)+" / "+name;break;
            }
            rows.add(name.equals(place.title)&&place.icon!=0?label(name):name);
        }
        rows.add(ALL);
        rows.add(label("Choose folder"));
        if(session.savedTree!=null)rows.add("Saved folder");
        rows.add(label("Refresh"));
        return rows;
    }
    private void selectLocation(){
        List<StorageLocations.Place> places=places();
        int offset=selected-places.size();
        if(offset<0){String path=places.get(selected).path;selected=0;session.selectRoot(path);}
        else if(offset==0){mode=ACCESS;scroll=0;}
        else if(offset==1)chooseFolder();
        else if(offset==2&&session.savedTree!=null){selected=0;session.selectRoot(session.savedTree);}
        else session.load();
    }
    private void more(String from){
        chooseSend=false;menuReturn=from;mode=MORE;menuSelected=0;submenu="";
    }
    private static String usePicture(String label){
        if("Wallpaper".equals(label))return "wallpaper";
        if("Screen saver".equals(label))return "saver";
        if("Start-up screen".equals(label))return "startup";
        return null;
    }
    private static boolean hasSubmenu(String action){
        return action.equals(USE)||action.equals(MANAGE)||action.equals(VIEW_MODE)||action.equals(MARK)||action.equals(SORT);
    }
    private List<String> actions(){
        if(SLIDES.equals(submenu))return Arrays.asList("Portrait","Landscape");
        if(SORT.equals(submenu))return FolderView.SORTS;
        if(USE.equals(submenu))return Arrays.asList("Wallpaper","Screen saver","Start-up screen");
        if(MANAGE.equals(submenu))return marking?Arrays.asList("Copy","Move"):Arrays.asList("Copy","Move","Rename");
        if(VIEW_MODE.equals(submenu))return FolderLayouts.NAMES;
        if(MARK.equals(submenu))return Arrays.asList("Mark several","Mark all");
        return topActions();
    }
    private List<String> topActions(){
        if(marking)return Arrays.asList("Unmark all","Mark all","Send",MANAGE,"Delete",SORT,"Cancel");
        List<String> items=new ArrayList<>();
        if(PREVIEW.equals(menuReturn)){
            items.add("Send");
            if(session.previewBitmap!=null){
                items.add(PHOTO);items.add(USE);items.add("Delete");
                if(session.pictures.count()>1)items.add(SLIDES);
                items.add(INFO);return items;
            }
            if(session.previewText!=null)items.add("Edit");
            items.add("Details");return items;
        }
        return browseActions();
    }
    private List<String> browseActions(){
        List<String> items=new ArrayList<>();
        FilesTransfer.Info item=selectedEntry();
        if(item!=null&&item.regular){
            items.add("Send");
            if(isPicture(item)){items.add(PHOTO);items.add(USE);}
            items.add(MANAGE);
        }else if(item!=null&&item.directory)items.add("Rename");
        items.add("New folder");
        if(item!=null)items.add("Delete");
        items.addAll(Arrays.asList("New file","Refresh","Choose folder","Storage locations",ALL));
        if(browsingFolder()&&item!=null){
            if(PictureBrowser.isVideo(item)||SoundSource.supports(item))items.add("Open with");
            items.add(MARK);items.add(VIEW_MODE);
            if(AndroidFiles.direct(session.tree))items.add("Memory status");
            items.add(INFO);
        }
        if(browsingFolder()){items.add(FIND_TITLE);items.add(SORT);items.add(SEARCH);}
        return items;
    }
    private void drawPreview(Canvas canvas) throws IOException {
        if(session.previewBitmap!=null) {
            pictureCanvas.viewer(canvas,session,selected,landscape,
                    label(slideShow?(slidePaused?"Resume":"Pause"):landscape?"Send":"Landscape"),
                    label(slideShow?"Hide icons":"More"),hidden,slidePaused?pausedAt:ui.animationTime());
            return;
        }
        ui.title(canvas,session.previewEntry==null?title():session.previewEntry.name);
        String text=session.previewText==null?"":session.previewText;
        if(previewLines==null||!text.equals(wrappedText)){previewLines=ui.wrap(text,20,230);wrappedText=text;}
        int first=Math.min(Math.max(0,scroll),Math.max(0,previewLines.size()-9));
        for(int i=0;i<9&&first+i<previewLines.size();i++)ui.text(canvas,previewLines.get(first+i),4,84+i*23,20,ui.artwork.color("Text"));
        ui.softkeys(canvas,label("Back"),label("More"));
    }
    @Override public boolean key(int key,int unicode,int repeat) {
        ensure(null);
        if(FIND.equals(mode)){
            if(key==END)return false;
            finder.key(key,unicode,repeat);ui.invalidate();return true;
        }
        if(awaitingFolderFrame&&BROWSE.equals(mode)&&browsingFolder()&&key!=END&&key!=BACK)return true;
        if(sound!=null){if(key==END)return false;sound.key(key,repeat);return true;}
        if(repeat>0&&!EDITOR.equals(mode)&&key!=UP&&key!=DOWN&&key!=LEFT&&key!=RIGHT)return true;
        if(repeat>0&&key==RIGHT&&session.tree!=null&&!grid()&&!PREVIEW.equals(mode)&&!EDITOR.equals(mode))return true;
        if(session.busy){
            if(session.openingPreview()&&slideShow&&(key==RSK||key==MENU)){
                slideKey(key);ui.invalidate();return true;
            }
            if(session.openingPreview()&&(key==BACK||slideShow)){
                session.cancelPreview();
                if(viewingPicture())pictureKey(key);
                ui.invalidate();
            }
            else if((key==RSK||key==BACK||key==CLEAR)&&session.transfer!=null){session.transfer.cancel();ui.invalidate();}
            return true;
        }
        if(MEMORY.equals(mode)){
            if(!memory.key(key,repeat)){memory.close();mode=BROWSE;}
            ui.invalidate();return true;
        }
        if(LOCATION_SORT.equals(mode)){
            if(key==BACK||key==RSK||key==LEFT){mode=LOCATION_MORE;menuSelected=1;}
            else if(key==UP||key==DOWN)menuSelected=Math.floorMod(menuSelected+(key==UP?-1:1),4);
            else if((key==SELECT||key==LSK)&&repeat==0){
                session.view.sort=menuSelected;mode=BROWSE;
            }
            ui.invalidate();return true;
        }
        if(LOCATION_MORE.equals(mode)){
            if(key==BACK||key==RSK||key==LEFT)mode=BROWSE;
            else if(key==UP||key==DOWN)menuSelected=Math.floorMod(menuSelected+(key==UP?-1:1),4);
            else if((key==SELECT||key==LSK||key==RIGHT)&&repeat==0){
                mode=BROWSE;
                List<StorageLocations.Place> places=places();
                if(session.loading||selected>=places.size())return true;
                StorageLocations.Place place=places.get(selected);
                if(menuSelected==0){
                    // Select a single file inside this folder. Sharing still requires
                    // the existing explicit boundary review and Android chooser.
                    chooseSend=true;selectLocation();
                }else if(menuSelected==1){
                    mode=LOCATION_SORT;menuSelected=session.view.sort;
                }else if(menuSelected==2){
                    memory.open(session.places,storageTab);mode=MEMORY;
                }else show(place.title+"\n"+place.root.label+"\n"+place.path);
            }
            ui.invalidate();return true;
        }
        if(EDITOR.equals(mode)) {
            if(key==RSK||key==BACK){mode=BROWSE;editor.commit();}
            else if(key==LSK||key==SELECT)commitEditor();
            else editor.key(key,unicode,repeat);
            ui.invalidate();return true;
        }
        if(HELP.equals(mode)){
            if(key==DOWN)scroll++;else if(key==UP)scroll=Math.max(0,scroll-1);
            else if(key==BACK||key==LSK||key==RSK||key==SELECT){scroll=0;mode=MORE;}
            ui.invalidate();return true;
        }
        if(REVIEW.equals(mode)){
            if(key==UP)scroll=Math.max(0,scroll-1);
            else if(key==DOWN)scroll++;
            else if(key==BACK||key==RSK||key==LEFT){mode=BROWSE;reviewRows=null;scroll=0;}
            else if((key==LSK||key==SELECT)&&repeat==0)acceptReview();
            ui.invalidate();return true;
        }
        if(CONFIRM.equals(mode)) {
            if(key==UP)scroll=Math.max(0,scroll-1);else if(key==DOWN)scroll++;
            else if(key==RSK||key==BACK){dismiss();target=null;}
            else if(key==LSK||key==SELECT){FilesTransfer.Info item=target;returnToPicture=false;mode=BROWSE;target=null;if(item!=null)session.delete(item);}
            ui.invalidate();return true;
        }
        if(SOUND_INFO.equals(mode)||RESULT.equals(mode)||BOUNDARY.equals(mode)||ACCESS.equals(mode)) {
            if(key==UP)scroll=Math.max(0,scroll-1);else if(key==DOWN)scroll++;
            else if(key==RSK||key==BACK){dismiss();}
            else if(key==LSK||key==SELECT){if(BOUNDARY.equals(mode))launchBoundary();else if(ACCESS.equals(mode))requestAccess();else dismiss();}
            ui.invalidate();return true;
        }
        if(PREVIEW.equals(mode)) {
            if(session.previewBitmap!=null)pictureKey(key);
            else if(key==UP)scroll=Math.max(0,scroll-1);else if(key==DOWN)scroll++;
            else if(key==LSK||key==BACK){mode=BROWSE;session.clearPreview();previewLines=null;scroll=0;}
            else if(key==RSK||key==MENU)more(PREVIEW);
            ui.invalidate();return true;
        }
        if(MORE.equals(mode)) {
            if(repeat>0&&key!=UP&&key!=DOWN)return true;
            List<String> options=actions();
            int size=options.size();
            if(key==RSK&&submenu.isEmpty()&&BROWSE.equals(menuReturn)&&menuSelected<size){
                String option=options.get(menuSelected);
                if(MARK.equals(option)||USE.equals(option)){
                    mode=HELP;scroll=0;
                    resultBody=MARK.equals(option)?"Mark up to 32 files with the centre key. Open More to send, copy, move or delete the selection. Back clears the marks.":
                            "Preview this picture as wallpaper, a screen saver or a start-up screen. Confirm the change in Display.";
                    ui.invalidate();return true;
                }
            }
            if(key==UP)menuSelected=(menuSelected+size-1)%size;else if(key==DOWN)menuSelected=(menuSelected+1)%size;
            else if(key==RSK||key==BACK||key==LEFT){
                if(submenu.isEmpty())mode=menuReturn;
                else{submenu="";menuSelected=parentIndex;}
            }else if(key==SELECT||key==LSK||key==RIGHT)performMenu();ui.invalidate();return true;
        }
        if(marking){
            if(key==BACK)clearMarks();
            else if(key==SELECT||key==LSK)toggleMark();
            else if(key==RSK||key==MENU){
                more(BROWSE);
            }else if(key==CLEAR&&!marks.isEmpty())markedAction("Delete");
            else if(key==UP||key==DOWN||key==LEFT||key==RIGHT){
                if(grid())moveGrid(key);
                else if(key==UP||key==DOWN)selected=Math.floorMod(selected+(key==UP?-1:1),session.entries.size());
            }
            ui.invalidate();return true;
        }
        if(filtered()&&(key==BACK||rowCount()==0&&(key==RSK||key==LEFT))){
            selected=session.arrange(session.view.sort,"",selectedEntry());ui.invalidate();return true;
        }
        if(browsingFolder()&&unicode=='*'&&!chooseSend){findFiles(null);ui.invalidate();return true;}
        if(browsingFolder()&&key>=0&&Character.isLetterOrDigit(unicode)){
            search("");editor.key(key,unicode,repeat);ui.invalidate();return true;
        }
        if(filtered()&&rowCount()==0){
            if(key==LSK||key==MENU||key==SELECT)search(session.view.query);
            ui.invalidate();return true;
        }
        if(grid()&&(key==UP||key==DOWN||key==LEFT||key==RIGHT)){
            moveGrid(key);
            ui.invalidate();return true;
        }
        if(browsingFolder()&&selectedEntry()!=null&&key==CLEAR&&repeat==0){performAction("Delete");ui.invalidate();return true;}
        if(session.clipboardItem==null&&session.tree==null&&session.ready&&!session.loading&&key==RSK&&selected<places().size()){
            mode=LOCATION_MORE;menuSelected=0;ui.invalidate();return true;
        }
        if(session.tree==null&&(key==LEFT||key==RIGHT)&&session.ready&&!session.loading){
            storageRows[storageTab]=selected;
            storageTab=(storageTab+(key==RIGHT?1:2))%3;
            selected=Math.min(storageRows[storageTab],locations().size()-1);
            ui.invalidate();return true;
        }
        if(session.tree==null&&session.ready&&!session.loading&&missingCard()&&key!=BACK)return true;
        if(key==BACK||key==LEFT||(key==RSK&&(session.tree==null||session.folder==null||rowCount()==0))){
            if(session.tree==null){
                if(session.clipboardItem!=null){restoreSelection=session.clipboardItem.uri;selected=0;session.cancelDestination();}
                else if(key!=LEFT)ui.exit();
            }
            else{if(session.path.size()<=1)chooseSend=false;restoreSelection=session.current();selected=0;session.up();}
        }
        else if(session.loading||!session.ready)return true;
        else if(session.tree==null){
            int count=locations().size();
            if(key==UP)selected=(selected+count-1)%count;
            else if(key==DOWN)selected=(selected+1)%count;
            else if(key==SELECT||key==RIGHT||key==LSK||key==MENU)selectLocation();
        }
        else if((key==UP||key==DOWN)&&rowCount()>0)selected=Math.floorMod(selected+(key==UP?-1:1),rowCount());
        else if(session.folder==null||rowCount()==0){
            if(key==LSK||key==MENU||key==SELECT)more(BROWSE);
        }
        else if(key==RSK){
            if(session.clipboardItem!=null)performAction("Paste");else more(BROWSE);
        }
        else if(key==SELECT||key==RIGHT||key==LSK||key==MENU){
            if(selectedEntry()==null)performAction("New folder");else openSelected();
        }
        ui.invalidate();return true;
    }
    private void moveGrid(int key){
        selected=session.pictures.move(selected,key==LEFT?-1:key==RIGHT?1:0,key==UP?-1:key==DOWN?1:0,columns());
    }
    private void clearMarks(){marks.clear();marking=false;}
    private void toggleMark(){
        FilesTransfer.Info row=selectedEntry();
        if(row==null||!row.regular)return;
        if(marks.remove(row.uri)!=null)return;
        if(marks.size()>=FilesBatch.MAX){show("Mark up to "+FilesBatch.MAX+" files at a time.");return;}
        marks.put(row.uri,row);
    }
    private void markAll(){
        LinkedHashMap<String,FilesTransfer.Info> all=new LinkedHashMap<>();
        for(FilesTransfer.Info row:session.entries)if(row.regular){
            all.put(row.uri,row);
            if(all.size()>FilesBatch.MAX){show("Mark up to "+FilesBatch.MAX+" files at a time.");return;}
        }
        marks.clear();marks.putAll(all);
    }
    private void markedAction(String action){
        mode=BROWSE;submenu="";
        if("Cancel".equals(action)){clearMarks();return;}
        if("Unmark all".equals(action)){marks.clear();return;}
        if("Mark all".equals(action)){markAll();return;}
        if(marks.isEmpty()){show(option("No files marked"));return;}
        List<FilesTransfer.Info> rows=new ArrayList<>(marks.values());
        if("Move".equals(action)||"Delete".equals(action)){
            for(FilesTransfer.Info row:rows)if(!session.writable||!row.deletable){
                show("One or more marked files cannot be deleted. Use Copy.");return;
            }
        }
        if("Copy".equals(action)||"Move".equals(action)){
            clearMarks();selected=0;session.chooseBatchDestination(rows,"Move".equals(action));
        }else review(action,rows);
    }
    private void review(String action,List<FilesTransfer.Info> rows){
        reviewAction=action;reviewRows=new ArrayList<>(rows);mode=REVIEW;scroll=0;
    }
    private void acceptReview(){
        List<FilesTransfer.Info> rows=reviewRows;
        reviewRows=null;mode=BROWSE;scroll=0;clearMarks();
        if("Send".equals(reviewAction)){
            int token=++shareRequest;
            session.checkShare(rows,()->{
                if(!foreground||destroyed||token!=shareRequest)return;
                try{
                    Intent chooser=Intent.createChooser(shareIntent(rows),label("Send"));
                    ui.activity.startActivity(chooser);
                }catch(RuntimeException denied){show("Cannot share these files. Check folder access.");}
            });
        }else session.runBatch(rows,"Delete".equals(reviewAction));
    }
    private Uri link(FilesTransfer.Info row){
        Uri uri=AndroidFiles.direct(row.uri)?FilesShareProvider.grant(ui.activity,row):Uri.parse(row.uri);
        if(!"content".equals(uri.getScheme()))throw new IllegalArgumentException("Expected content URI");
        return uri;
    }
    Intent shareIntent(List<FilesTransfer.Info> rows){
        if(rows.isEmpty()||rows.size()>FilesBatch.MAX)throw new IllegalArgumentException("Invalid share size");
        ArrayList<Uri> uris=new ArrayList<>();
        String mime=rows.get(0).mime;
        for(FilesTransfer.Info row:rows){
            if(!row.regular)throw new IllegalArgumentException("Expected regular files");
            if(!mime.equals(row.mime)){
                int split=mime.indexOf('/');
                mime=split>0&&row.mime.startsWith(mime.substring(0,split+1))?mime.substring(0,split)+"/*":"*/*";
            }
            uris.add(link(row));
        }
        ClipData clips=ClipData.newRawUri("Files",uris.get(0));
        for(int i=1;i<uris.size();i++)clips.addItem(new ClipData.Item(uris.get(i)));
        Intent intent=uris.size()==1?new Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM,uris.get(0)):
                new Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM,uris);
        intent.setClipData(clips);
        return intent.setType(mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
    }
    private void dismiss(){
        mode=returnToPicture&&session.previewBitmap!=null?PREVIEW:BROWSE;
        returnToPicture=false;scroll=0;
    }
    private void pictureKey(int key){
        if(slideShow){slideKey(key);return;}
        if(key==BACK){
            if(landscape)landscape=false;
            else{session.clearPreview();mode=BROWSE;}
        }else if(key==LSK){
            if(landscape){returnToPicture=true;session.prepareBoundary(session.previewEntry,"share");}
            else landscape=true;
        }else if(key==LEFT||(landscape&&key==UP))browsePicture(-1);
        else if(key==RIGHT||(landscape&&key==DOWN))browsePicture(1);
        else if(key==RSK||key==MENU)more(PREVIEW);
        else if(key==CLEAR){returnToPicture=true;performAction("Delete");}
    }
    private void performMenu() {
        List<String> items=actions();
        if(menuSelected<0||menuSelected>=items.size()){mode=BROWSE;return;}
        String action=items.get(menuSelected);
        if(SLIDES.equals(submenu)){
            landscape=menuSelected==1;mode=PREVIEW;submenu="";
            slideShow=true;hidden=slidePaused=false;scheduleSlide();return;
        }
        if(PHOTO.equals(action)){
            mode=menuReturn;submenu="";
            FilesTransfer.Info item=PREVIEW.equals(mode)?session.previewEntry:selectedEntry();
            if(item!=null&&isPicture(item))session.prepareBoundary(item,"photo");
            return;
        }
        if(SLIDES.equals(action)){
            parentIndex=menuSelected;menuSelected=landscape?1:0;submenu=SLIDES;return;
        }
        if(MARK.equals(submenu)){
            marking=true;mode=BROWSE;submenu="";
            if("Mark all".equals(action))markAll();
            return;
        }
        if(hasSubmenu(action)){
            parentIndex=menuSelected;
            menuSelected=SORT.equals(action)?session.view.sort:VIEW_MODE.equals(action)?layout():0;
            submenu=action;return;
        }
        if(SORT.equals(submenu)){
            selected=session.arrange(menuSelected,session.view.query,selectedEntry());
            submenu="";mode=BROWSE;return;
        }
        if(VIEW_MODE.equals(submenu)){
            viewFolder=session.current();viewOverride=menuSelected;
            layouts.choose(viewFolder,viewOverride);
            submenu="";mode=BROWSE;session.clearPage();return;
        }
        submenu="";
        if(marking){markedAction(action);return;}
        if(PREVIEW.equals(menuReturn)) {
            target=session.previewEntry;mode=PREVIEW;
            returnToPicture=session.previewBitmap!=null&&usePicture(action)==null;
            if(action.equals("Delete")){performAction(action);return;}
            if(usePicture(action)!=null&&target!=null)session.prepareBoundary(target,usePicture(action));
            else if(action.equals("Send")&&target!=null)session.prepareBoundary(target,"share");
            else if(action.equals("Edit")&&session.previewText!=null){
                pendingName="";editorAction="content";editor.maximum=32768;editor.set(session.previewText);mode=EDITOR;
                // Save-as always creates a new file, preserving the original on provider failures.
            }else if(target!=null)details(target);
            return;
        }
        performAction(action);
    }
    private void performAction(String action){
        mode=BROWSE;FilesTransfer.Info item=selectedEntry();
        if(action.equals("Memory status")){memory.open(session.places,storageTab);mode=MEMORY;return;}
        if(action.equals(FIND_TITLE)){findFiles(null);return;}
        if(action.equals(SEARCH)){search(session.view.query);return;}
        if(action.equals(ALL)){mode=ACCESS;scroll=0;return;}
        if(action.equals("Storage locations")){selected=0;session.locations();return;}
        if(action.equals("Choose folder")){chooseFolder();return;}
        if(action.equals("Refresh")){restoreSelection=item==null?null:item.uri;session.load();return;}
        if(action.equals("Open with")&&item!=null){session.prepareBoundary(item,"view");return;}
        if(action.equals("Paste")&&session.clipboardBatch!=null){
            if(canCreate())review(session.clipboardCut?"Move":"Copy",session.clipboardBatch);
            return;
        }
        if(action.equals("New file")||action.equals("New folder")||action.equals("Paste")) {
            if(!canCreate())return;
            if(action.equals("Paste")&&session.clipboardItem==null){show("Select a regular file and choose Copy or Move first.");return;}
            editorAction=action.equals("New folder")?"folder":action.equals("Paste")?"paste":"name";
            editor.maximum=180;editor.set(action.equals("Paste")?session.clipboardItem.name:action.equals("New file")?"New file.txt":"New folder");mode=EDITOR;return;
        }
        if(item==null){show("Select a file first.");return;}
        target=item;
        if(usePicture(action)!=null){session.prepareBoundary(item,usePicture(action));return;}
        if(action.equals("Details")||action.equals(INFO)){details(item);return;}
        if(action.equals("Send")){session.prepareBoundary(item,"share");return;}
        if(action.equals("Copy")||action.equals("Move")) {
            if(!item.regular){show("Directory, virtual, and partial-document transfers are unsupported. Choose a regular file.");return;}
            if(action.equals("Move")&&(!item.deletable||!session.writable)){show("This source is read-only or cannot be deleted. Use Copy.");return;}
            selected=0;session.chooseDestination(item,action.equals("Move"));return;
        }
        if(!session.writable){show("Folder access is read-only. Choose the folder again to grant write access.");return;}
        if(action.equals("Rename")){editorAction="rename";editor.maximum=180;editor.set(item.name);mode=EDITOR;}
        else if(action.equals("Delete")){if((!item.regular&&!item.directory)||!item.deletable){show("This provider cannot delete the selected item. Only regular files and empty folders are supported.");return;}mode=CONFIRM;scroll=0;}
    }
    private boolean canCreate() {
        if(session.loading){show("Wait for the folder to finish loading, or choose another folder.");return false;}
        if(!session.writable||session.folder==null||!session.folder.creatable){show("This folder is unavailable or read-only. Choose a folder with write access.");return false;}return true;
    }
    private void search(String value){
        editorAction=SEARCH;editor.maximum=180;editor.set(value);mode=EDITOR;
    }
    private void commitEditor() {
        editor.commit();String value=editor.text;
        if(SEARCH.equals(editorAction)){
            mode=BROWSE;
            if(browsingFolder())selected=session.arrange(session.view.sort,value,selectedEntry());
            return;
        }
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
    private void openSelected(){
        FilesTransfer.Info item=selectedEntry();if(item==null)return;
        if(item.directory){selected=0;session.enter(item);}
        else if(!item.regular)show("This file is unavailable, linked or incomplete.");
        else if(chooseSend){chooseSend=false;session.prepareBoundary(item,"share");}
        else if(item.name.toLowerCase(Locale.ROOT).endsWith(".vcf"))session.prepareBoundary(item,"vcard");
        else if(PictureBrowser.isVideo(item))session.prepareBoundary(item,"video");
        else if(SoundSource.supports(item))playSound();
        else if(item.name.toLowerCase(Locale.ROOT).endsWith(".thm"))session.prepareBoundary(item,"theme");
        else{landscape=false;session.preview(item);}
    }
    private void openVCard(){
        FilesTransfer.Info item=session.boundaryEntry;
        session.boundaryEntry=null;mode=BROWSE;
        if(item==null)return;
        try{
            Bundle args=new Bundle();args.putParcelable("uri",link(item));
            ui.open("ImportVCard",args);
        }catch(RuntimeException unavailable){show("Cannot open this business card. Refresh and try again.");}
    }
    Intent videoIntent(FilesTransfer.Info item){
        if(!PictureBrowser.isVideo(item))throw new IllegalArgumentException("Expected a video");
        return new Intent(ui.activity,dev.k770.nativeui.media.SonyVideoActivity.class)
                .setData(link(item)).putExtra("title",item.name);
    }
    private void openVideo(){
        FilesTransfer.Info item=session.boundaryEntry;
        session.boundaryEntry=null;mode=BROWSE;
        if(item==null)return;
        try{ui.activity.startActivity(videoIntent(item));}
        catch(RuntimeException denied){show("Unable to open video. Try More > Open with.");}
    }
    Intent photoIntent(FilesTransfer.Info item){
        if(!isPicture(item))throw new IllegalArgumentException("Expected a picture");
        Uri uri=AndroidFiles.direct(item.uri)?FilesShareProvider.grant(ui.activity,item):Uri.parse(item.uri);
        if(!"content".equals(uri.getScheme()))throw new IllegalArgumentException("Expected content URI");
        return new Intent(ui.activity,dev.k770.nativeui.imaging.NativePhotoActivity.class)
                .putExtra("entry","PhotoDJ").putExtra("uri",uri.toString());
    }
    private void openPhoto(){
        FilesTransfer.Info item=session.boundaryEntry;
        session.boundaryEntry=null;
        if(item==null)return;
        try{ui.activity.startActivity(photoIntent(item));}
        catch(RuntimeException denied){show("Unable to open picture in PhotoDJ.");}
    }
    private void openDisplay(){
        FilesTransfer.Info item=session.boundaryEntry;session.boundaryEntry=null;mode=BROWSE;
        if(item==null)return;
        if(AndroidFiles.direct(item.uri)&&!AndroidFiles.permitted(ui.activity,false)){
            session.locations();show("Storage access was revoked.");return;
        }
        Uri uri=AndroidFiles.direct(item.uri)?Uri.fromFile(new File(item.uri)):Uri.parse(item.uri);
        Bundle args=new Bundle();args.putBoolean("fromFiles",true);args.putString("uri",uri.toString());args.putString("name",item.name);
        switch(session.boundaryAction){
            case "saver":ui.open("Settings_ScreenSaver_Id",args);break;
            case "startup":ui.open("Settings_Greeting_Id",args);break;
            case "theme":ui.open("DisplayImportTheme",args);break;
            default:ui.open("DisplayImportWallpaper",args);
        }
    }
    private void soundDetails(FilesTransfer.Info item,int duration){
        if(item==null)return;
        String name=item.name;
        if(name.length()>512)name=name.substring(0,Character.isHighSurrogate(name.charAt(511))?511:512);
        StringBuilder text=new StringBuilder(label("Name:")).append(' ').append(PictureBrowser.caption(name));
        if(item.modified>0)text.append('\n').append(label("Date:")).append(' ')
                .append(new java.text.SimpleDateFormat("dd-MMM-yyyy HH:mm",Locale.getDefault()).format(new Date(item.modified)));
        if(item.size>=0)text.append('\n').append(label("File size:")).append(' ').append(item.size/1024).append(' ').append(label("KB"));
        text.append('\n').append(label("Length:")).append(' ').append(duration>0?
                String.format(Locale.ROOT,"%02d:%02d",duration/60000,duration/1000%60):label("Unknown"));
        int dot=name.lastIndexOf('.');
        if(dot>0&&name.length()-dot<=8)text.append('\n').append(label("File type:")).append(' ').append(name.substring(dot+1));
        String location="Android";
        for(StorageLocations.Place place:session.places)if(place.path.equals(session.tree)){
            location=label(place.root.primary?"Phone memory":"Memory Stick");break;
        }
        text.append('\n').append(label("Location:")).append(' ').append(location);
        resultBody=text.toString();mode=SOUND_INFO;scroll=0;ui.invalidate();
    }
    private void details(FilesTransfer.Info item){
        if(SoundSource.supports(item)){soundDetails(item,0);return;}
        String dimensions=item==session.previewEntry&&session.previewBitmap!=null?"\n"+session.imageWidth+" x "+session.imageHeight:"";
        show(item.name+"\n"+item.mime+dimensions+"\n"+(item.size<0?"Size unavailable":item.size+" bytes")+"\n"+(item.writable&&session.writable?"Writable":"Read-only")+(item.directory?"\nFolder transfers unsupported. Only empty folders can be deleted.":""));
    }
    private void show(String body){resultBody=body;mode=RESULT;scroll=0;ui.invalidate();}
    private void chooseFolder() {
        if(session.busy)return;
        Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                |Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION|Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
        try{ui.activity.startActivityForResult(intent,REQUEST_TREE);}catch(ActivityNotFoundException|SecurityException missing){show("Android folder selection is unavailable.");}
    }
    private void launchBoundary() {
        FilesTransfer.Info item=session.boundaryEntry;dismiss();if(item==null)return;
        Uri uri=AndroidFiles.direct(item.uri)?FilesShareProvider.grant(ui.activity,item):Uri.parse(item.uri);
        if(!"content".equals(uri.getScheme())){show("Only content links can be sent to another app.");return;}
        Intent intent;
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
    private void requestAccess(){
        mode=BROWSE;scroll=0;waitingForAccess=true;
        if(Build.VERSION.SDK_INT>=30){
            Intent settings=new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    Uri.fromParts("package",ui.activity.getPackageName(),null));
            try{ui.activity.startActivityForResult(settings,REQUEST_ACCESS);return;}
            catch(ActivityNotFoundException|SecurityException unavailable){
                try{ui.activity.startActivityForResult(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION),REQUEST_ACCESS);return;}
                catch(ActivityNotFoundException|SecurityException missing){/* Keep SAF available. */}
            }
        }else{
            try{
                ui.activity.requestPermissions(new String[]{android.Manifest.permission.READ_EXTERNAL_STORAGE,
                        android.Manifest.permission.WRITE_EXTERNAL_STORAGE},REQUEST_LEGACY);
                return;
            }catch(SecurityException unavailable){/* Keep SAF available. */}
        }
        waitingForAccess=false;show("Storage settings are unavailable. Use Choose folder instead.");
    }
    private void accessReturned(){
        if(!waitingForAccess)return;
        waitingForAccess=false;selected=0;mode=BROWSE;session.locations();
        if(!AndroidFiles.permitted(ui.activity,false))show("All files access is off. Select Choose folder for access to a single folder.");
        else if(!AndroidFiles.permitted(ui.activity,true))show("Read-only storage. Choose folder can grant access to one folder.");
    }
    @Override public void activityResult(int request,int result,Intent data) {
        if(request==REQUEST_ACCESS){ensure(null);accessReturned();return;}
        if(request!=REQUEST_TREE)return;ensure(null);mode=BROWSE;selected=0;
        if(result==Activity.RESULT_OK&&data!=null&&data.getData()!=null)session.enroll(data.getData(),data.getFlags());
        else show("Folder permission was not changed.");
    }
    @Override public void permissionResult(int request,String[] permissions,int[] grants) {
        if(request==REQUEST_LEGACY){ensure(null);accessReturned();}
    }
    @Override public void resume(){
        foreground=true;
        if(session==null)return;
        session.listener=this::changed;
        if(waitingForAccess)accessReturned();
        else if(!session.busy&&!session.enrolling){
            if(AndroidFiles.direct(session.tree)&&!AndroidFiles.permitted(ui.activity,false)){
                selected=0;mode=BROWSE;session.locations();
                show("All files access was revoked. Choose a folder or allow storage access again.");
            }else if(FIND.equals(mode)&&!session.loading&&session.ready){
                FilesTransfer.Info item=selectedEntry();
                restoreSelection=item==null?null:item.uri;
                restoreIdentity=item==null?null:item.identity;
                selected=0;session.load();
            }else if(BROWSE.equals(mode)&&!session.loading&&seenPreview==session.previewVersion){
                FilesTransfer.Info item=selectedEntry();restoreSelection=item==null?null:item.uri;session.load();
            }
        }
        changed();
    }
    @Override public void pause(){if(finder!=null)finder.cancel();awaitingFolderFrame=false;interruptSound();shareRequest++;memory.close();chooseSend=false;if(MEMORY.equals(mode))mode=BROWSE;foreground=false;stopSlides();main.removeCallbacks(tick);ticking=false;if(session!=null)session.clearPage();}
    @Override public Bundle save() {
        ensure(null);Bundle state=session.save();state.putBoolean("slides",slideShow);state.putBoolean("slide_paused",slidePaused);state.putBoolean("icons_hidden",hidden);state.putBoolean("waiting_access",waitingForAccess);state.putString("mode",mode);state.putInt("selected",selected);state.putInt("menu_selected",menuSelected);
        state.putInt("storageTab",storageTab);state.putIntArray("storageRows",storageRows.clone());
        state.putBoolean("marking",marking);state.putString("submenu",submenu);state.putInt("parent_index",parentIndex);
        state.putString("view_folder",viewFolder);state.putInt("view_mode",viewOverride);
        state.putBoolean("landscape",landscape);state.putBoolean("return_picture",returnToPicture);
        state.putString("menu_return",menuReturn);state.putInt("scroll",scroll);state.putString("editor_action",editorAction);
        state.putString("pending_name",pendingName);state.putString("pending_text",pendingText);state.putBundle("editor",editor.save());
        state.putString("result_body",resultBody);state.putInt("seen_result",seenResult);state.putInt("seen_preview",seenPreview);state.putInt("seen_boundary",seenBoundary);
        if(FIND.equals(mode))finder.save(state);
        if(target!=null)state.putString("target_uri",target.uri);return state;
    }
    @Override public void restore(Bundle state) {
        if(state==null)return;
        if(finder!=null)finder.cancel();awaitingFolderFrame=false;
        interruptSound();stopSlides();memory.close();chooseSend=false;
        storageTab=Math.max(0,Math.min(2,state.getInt("storageTab")));
        int[] rows=state.getIntArray("storageRows");
        if(rows!=null&&rows.length==3)System.arraycopy(rows,0,storageRows,0,3);
        ensure(state);waitingForAccess=state.getBoolean("waiting_access");mode=state.getString("mode",BROWSE);selected=state.getInt("selected");menuSelected=state.getInt("menu_selected");
        submenu=state.getString("submenu","");parentIndex=state.getInt("parent_index");
        viewFolder=state.getString("view_folder");
        viewOverride=state.getInt("view_mode",state.getBoolean("grid_override")?FolderLayouts.THREE:-1);
        if(viewOverride>FolderLayouts.LIST)viewOverride=-1;
        if(REVIEW.equals(mode)||HELP.equals(mode)||state.getBoolean("marking")){mode=BROWSE;submenu="";clearMarks();}
        landscape=state.getBoolean("landscape");returnToPicture=state.getBoolean("return_picture")&&session.previewBitmap!=null;
        menuReturn=state.getString("menu_return",BROWSE);scroll=state.getInt("scroll");editorAction=state.getString("editor_action","");
        pendingName=state.getString("pending_name","");pendingText=state.getString("pending_text","");editor.restore(state.getBundle("editor"));
        resultBody=state.getString("result_body","");seenResult=state.getInt("seen_result");seenPreview=state.getInt("seen_preview");seenBoundary=state.getInt("seen_boundary");
        String targetUri=state.getString("target_uri");if(targetUri!=null)for(FilesTransfer.Info entry:session.entries)if(entry.uri.equals(targetUri))target=entry;
        if((CONFIRM.equals(mode)||(EDITOR.equals(mode)&&editorAction.equals("rename")))&&target==null){mode=BROWSE;}
        if(EDITOR.equals(mode)&&"paste".equals(editorAction)&&session.clipboardItem==null)mode=BROWSE;
        if(FIND.equals(mode))findFiles(state);
        if(PREVIEW.equals(mode)&&session.previewEntry==null)mode=BROWSE;
        if(BOUNDARY.equals(mode)&&session.boundaryEntry==null)mode=BROWSE;
        if(LOCATION_MORE.equals(mode)||LOCATION_SORT.equals(mode)||MEMORY.equals(mode))mode=BROWSE;
        if(MORE.equals(mode)&&!PREVIEW.equals(menuReturn)&&session.entries.isEmpty())mode=BROWSE;
        if(MORE.equals(mode)&&PREVIEW.equals(menuReturn)&&session.previewEntry==null){mode=BROWSE;menuReturn=BROWSE;}
    }
    @Override public void destroy(){if(finder!=null)finder.cancel();interruptSound();memory.close();destroyed=true;foreground=false;stopSlides();main.removeCallbacks(tick);if(session!=null)session.release(ui.activity.isChangingConfigurations());}
}
