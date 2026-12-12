package dev.k770.nativeui.videodj;

import android.app.Activity;
import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import dev.k770.nativeui.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

/** Original VideoDJ visual timeline and key flow with an explicitly native silent MP4 backend. */
public final class SonyVideoDjApp implements SonyApp {
    public static final int PICK_PICTURE=7761,PICK_VIDEO=7762,COPY_OUTPUT=7763;
    private final SonyUi ui;
    private final SonyEditor editor=new SonyEditor();
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ThreadPoolExecutor worker=new ThreadPoolExecutor(1,1,0,TimeUnit.MILLISECONDS,new ArrayBlockingQueue<>(2),r->{Thread t=new Thread(r,"sony-videodj");t.setDaemon(true);return t;});
    private VideoDjStore store;
    private VideoDjTimeline timeline=new VideoDjTimeline();
    private String screen="timeline",notice="",noticeReturn="timeline",pending="",editReturn="timeline",pickerPurpose="",savedName="";
    private int selected,option,moveFrom=-1,progress;
    private volatile int previewGeneration;
    private boolean dirty,restored,active,newText,chooseForeground,busy;
    private volatile boolean destroyed;
    private VideoDjTimeline.Clip clipboard;
    private VideoDjEncoder.Job job;
    private Bitmap preview;
    private final Map<Integer,Bitmap> thumbnails=new HashMap<>();
    private File lastOutput;
    private List<File> saved=Collections.emptyList();
    private final Paint pixels=new Paint();
    private static final String[] MORE={"Play","Send","Soundtrack","Transitions","Save","Insert","New video"};
    private static final String[] INSERT={"Picture","Video clip","Text","Several pictures"};
    private static final String[] ADD={"Picture","Video clip","Text","Camera"};
    private static final String[] TEXT_EDIT={"Edit text","Colours","Duration","Delete","Move","Copy"};
    private static final String[] PICTURE_EDIT={"Duration","Delete","Move","Copy"};
    private static final String[] VIDEO_EDIT={"Trim","Add text","Delete","Move","Copy"};
    private static final String[] BACKGROUNDS={"Colour","Picture","Previous video","Next video"};
    private static final String[] TRANSITIONS={"None","Overlap","Fade","Curtain","Push","Cross","Slide","Wipe","Set per clip"};
    private static final String[] COLOUR_NAMES={"Black","White","Red","Orange","Yellow","Green","Cyan","Blue","Purple"};
    private static final int[] COLOURS={0xff000000,0xffffffff,0xffff0000,0xffff8000,0xffffff00,0xff00ff00,0xff00ffff,0xff0000ff,0xffff00ff};
    public SonyVideoDjApp(SonyUi ui){this.ui=ui;pixels.setFilterBitmap(false);editor.maximum=500;editor.sentenceCase=true;editor.hashSeparators=true;}
    @Override public String appId(){return "videodj";}
    @Override public boolean open(String id,Bundle arguments){
        if(!"VideoDJ".equals(id))return false;active=true;
        if(store==null){submit("Opening",()->{store=new VideoDjStore(ui.activity);return restored?timeline:store.recovery();},value->{timeline=value;if(!restored){dirty=timeline.size()>0;selected=0;}screen="timeline";refreshPreview();});}
        else {screen="timeline";refreshPreview();}return true;
    }
    private String t(String value){try{return ui.text(value);}catch(IOException missing){return value;}}
    private String title(){try{return ui.label("MENU_VIDEO_EDITOR_TXT");}catch(IOException missing){return "VideoDJ\u2122";}}
    private List<String> translated(String[] values){List<String> result=new ArrayList<>();for(String value:values)result.add(t(value));return result;}
    private VideoDjTimeline.Clip clip(){return selected<timeline.size()?timeline.clips().get(selected):null;}
    private String[] editRows(){VideoDjTimeline.Clip c=clip();if(c==null)return new String[0];return c.kind==VideoDjTimeline.Kind.TEXT?TEXT_EDIT:c.kind==VideoDjTimeline.Kind.PICTURE?PICTURE_EDIT:VIDEO_EDIT;}
    private void menu(String value,int initial){screen=value;option=initial;ui.invalidate();}
    @Override public boolean drawsOverStatus(){
        switch(screen){
            case "duration":case "text":case "name":case "colours":case "background":
            case "palette":case "soundtrack":case "transitions":case "saved":return false;
            default:return true;
        }
    }
    @Override public void draw(Canvas c)throws IOException{
        if(screen.equals("duration")){List<String> rows=new ArrayList<>();for(int i=1;i<=60;i++)rows.add(i+" "+t("sec."));ui.list(c,t("Duration"),rows,option,t("Select"),t("Info"));return;}
        if(screen.equals("text")){ui.editor(c,"",editor,t("OK"),t("Cancel"));return;}
        if(screen.equals("name")){ui.smallEditor(c,"",t("Name:"),editor,editor.text.isEmpty()?"":t("OK"),t("Cancel"));return;}
        if(screen.equals("colours")){ui.list(c,t("Colours"),translated(new String[]{"Background","Text"}),option,t("Select"),t("Back"));return;}
        if(screen.equals("background")){ui.list(c,t("Background"),translated(BACKGROUNDS),option,t("Select"),t("Info"));return;}
        if(screen.equals("palette")){ui.list(c,t(chooseForeground?"Text":"Colour"),translated(COLOUR_NAMES),option,t("Select"),t("Back"));return;}
        if(screen.equals("soundtrack")){ui.list(c,t("Soundtrack"),translated(new String[]{"None","Choose sound"}),option,t("Select"),t("Info"));return;}
        if(screen.equals("transitions")){ui.list(c,t("Transitions"),translated(TRANSITIONS),option,t("Select"),t("Info"));return;}
        if(screen.equals("saved")){List<String> rows=new ArrayList<>();for(File file:saved)rows.add(file.getName());if(rows.isEmpty())rows.add(t("No files"));ui.list(c,t("Videos"),rows,option,t("Open"),t("Back"));return;}
        drawTimeline(c);
        if(screen.equals("add")){addPopup(c);return;}
        if(screen.equals("edit")||screen.equals("more")||screen.equals("insert")){sideMenu(c,screen.equals("edit")?editRows():screen.equals("more")?MORE:INSERT,screen.equals("edit")?0:28);return;}
        if(screen.equals("dirty")){popupMessage(c,t("Current video not saved")+"\n"+t("Save video?"),t("Yes"),t("No"));return;}
        if(screen.equals("delete")){VideoDjTimeline.Clip clip=clip();String kind=clip==null?"video clip":clip.kind==VideoDjTimeline.Kind.TEXT?"text":clip.kind==VideoDjTimeline.Kind.PICTURE?"picture":"video clip";popupMessage(c,t("Delete "+kind+"?"),t("Yes"),t("No"));return;}
        if(screen.equals("busy")){popupMessage(c,t("Processing")+(progress>0?" "+progress+"%":""),"",t("Cancel"));return;}
        if(screen.equals("notice")){popupMessage(c,notice,t("OK"),t("Back"));return;}
        if(screen.equals("savecomplete")){popupMessage(c,"Saved in Videos\n"+savedName+".mp4\nAndroid silent MP4",t("OK"),t("More"));return;}
        if(screen.equals("outputactions")){sideMenu(c,new String[]{"Play","Open","Export","Information"},28);}
    }
    private void drawTimeline(Canvas c)throws IOException{
        c.drawColor(Color.BLACK);c.drawBitmap(ui.artwork.icon(62283),0,0,pixels);
        if(clip()!=null&&preview!=null)c.drawBitmap(preview,null,new Rect(6,6,234,192),pixels);
        if(clip()!=null){pixels.setColor(0xff777777);pixels.setStyle(Paint.Style.STROKE);c.drawRect(6.5f,6.5f,233.5f,191.5f,pixels);pixels.setStyle(Paint.Style.FILL);}
        String elapsed=clip()==null?"00:00":t(clip().kind==VideoDjTimeline.Kind.PICTURE?"Picture":clip().kind==VideoDjTimeline.Kind.TEXT?"Text":"Video clip")+" "+VideoDjTimeline.time(clip().frames);
        ui.text(c,elapsed,6,217,20,Color.WHITE);c.drawBitmap(ui.artwork.icon(62278),214,200,pixels);
        int first=Math.max(0,selected-4);
        for(int slot=0;slot<5;slot++){
            int index=first+slot,x=6+slot*46;
            if(index<timeline.size()){
                VideoDjTimeline.Clip item=timeline.clips().get(index);
                Bitmap thumb=thumbnails.get(index);if(thumb!=null)c.drawBitmap(thumb,x,231,pixels);
                int icon=item.kind==VideoDjTimeline.Kind.PICTURE?62279:item.kind==VideoDjTimeline.Kind.TEXT?62284:62294;
                c.drawBitmap(ui.artwork.icon(icon),x,231,pixels);
            }else if(index==timeline.size())c.drawBitmap(ui.artwork.icon(62275),x,231,pixels);
            if(index==selected)c.drawBitmap(ui.artwork.icon(62273),x-3,228,pixels);
        }
        ui.softkeys(c,t(screen.equals("place")?(moveFrom>=0?"Place":"Paste"):clip()==null?"Add":"Edit"),t(screen.equals("place")?"Cancel":"More"));
    }
    private void addPopup(Canvas c)throws IOException{
        dim(c);c.drawBitmap(ui.artwork.themeImage("Popup_image"),13,41,pixels);
        c.drawBitmap(ui.artwork.themeImage("Popup_title_image"),null,new Rect(23,44,218,80),pixels);ui.centered(c,t("Add"),69,22,ui.artwork.color("Popup_title_text"));
        int[] icons={62280,62294,62285,0};
        for(int i=0;i<ADD.length;i++){int y=86+i*31;if(i==option)c.drawBitmap(ui.artwork.themeImage("Popup_highlight_image"),null,new Rect(27,y,203,y+33),pixels);if(icons[i]!=0)c.drawBitmap(ui.artwork.icon(icons[i]),18,90+i*31,pixels);ui.text(c,t(ADD[i]),45,y+24,25,ui.artwork.color(i==option?"Popup_highlight_text":"Popup_text"));}
        ui.softkeys(c,t("Select"),t("Info"));
    }
    private void dim(Canvas c){
        // The tint belongs to the backdrop alone. Sharing its alpha with bitmap
        // paint darkened both the popup and every timeline frame after loading.
        int save=c.save();
        c.clipRect(0,0,240,290);
        c.drawColor(0x885d665f);
        c.restoreToCount(save);
    }
    private void sideMenu(Canvas c,String[] rows,int left)throws IOException{
        dim(c);int first=Math.max(0,option-5),count=Math.min(6,rows.length),top=290-count*31-8;
        pixels.setColor(Color.BLACK);c.drawRect(left,top,212+(left==28?28:0),290,pixels);pixels.setColor(ui.artwork.color("Morelist"));c.drawRect(left+1,top+1,211+(left==28?28:0),289,pixels);
        for(int row=0;row<count&&first+row<rows.length;row++){
            int index=first+row,y=top+6+row*31;if(index==option)c.drawBitmap(ui.artwork.themeImage("Morelist_highlight_image"),null,new Rect(left+12,y,left+188,y+33),pixels);
            int color=ui.artwork.color(index==option?"Morelist_highlight_text":"Morelist_text");if(rows[index].equals("Move")&&timeline.size()<2)color=0xff9a849c;
            int save=c.save();c.clipRect(left+2,y,238,y+33);ui.text(c,t(rows[index]),left+5,y+24,25,color);c.restoreToCount(save);
        }ui.softkeys(c,t("Select"),t("Info"));
    }
    private void popupMessage(Canvas c,String body,String left,String right)throws IOException{
        dim(c);c.drawBitmap(ui.artwork.themeImage("Popup_image"),13,41,pixels);List<String> lines=ui.wrap(body,22,194);int baseline=158-(lines.size()-1)*13;
        for(String line:lines){ui.centered(c,line,baseline,22,ui.artwork.color("Popup_text"));baseline+=26;}ui.softkeys(c,left,right);
    }
    @Override public boolean key(int key,int unicode,int repeat){
        if(destroyed)return true;
        if(screen.equals("busy")){if(key==RSK||key==BACK||key==END){if(job!=null)job.cancel();}return true;}
        if(key==END){request("exit");return true;}
        if(screen.equals("notice")){if(key==LSK||key==SELECT||key==RSK||key==BACK)screen=noticeReturn;}
        else if(screen.equals("text")||screen.equals("name")){
            if(key==BACK||key==RSK){if(screen.equals("name"))pending="";screen="timeline";}
            else if(key==LSK||key==SELECT)acceptEditor();else editor.key(key,unicode,repeat);
        }
        else if(screen.equals("dirty")){if(key==BACK){screen="timeline";pending="";}else if(key==RSK)continuePending();else if(key==LSK||key==SELECT)beginSave();}
        else if(screen.equals("delete")){if(key==BACK||key==RSK)screen="timeline";else if(key==LSK||key==SELECT){change(timeline.delete(selected));selected=Math.min(selected,timeline.size());screen="timeline";refreshPreview();}}
        else if(screen.equals("timeline")){
            if(key==LEFT||key==RIGHT){selected=Math.max(0,Math.min(timeline.size(),selected+(key==RIGHT?1:-1)));refreshPreview();}
            else if(key==LSK||key==SELECT)menu(clip()==null?"add":"edit",0);
            else if(key==RSK||key==MENU)menu("more",0);else if(key==CLEAR&&clip()!=null)screen="delete";else if(key==BACK)request("exit");
        }
        else if(screen.equals("place")){
            if(key==BACK||key==RSK){moveFrom=-1;clipboard=null;screen="timeline";}
            else if(key==LEFT||key==RIGHT){selected=Math.max(0,Math.min(timeline.size(),selected+(key==RIGHT?1:-1)));refreshPreview();}
            else if(key==LSK||key==SELECT){try{if(moveFrom>=0){int destination=selected;change(timeline.move(moveFrom,destination));selected=destination>moveFrom?destination-1:destination;}else if(clipboard!=null){change(timeline.insert(selected,Collections.singletonList(clipboard)));}moveFrom=-1;clipboard=null;screen="timeline";refreshPreview();}catch(IllegalArgumentException ex){message(ex.getMessage(),"place");}}
        }
        else if(screen.equals("savecomplete")){if(key==RSK||key==MENU)menu("outputactions",0);else if(key==BACK||key==LSK||key==SELECT){screen="timeline";if(!pending.isEmpty())continuePending();}}
        else{
            int count=rowCount();if(key==UP||key==DOWN)option=Math.max(0,Math.min(count-1,option+(key==DOWN?1:-1)));
            else if(key==BACK||key==RSK){if(screen.equals("insert"))menu("more",5);else if(screen.equals("palette"))menu("colours",chooseForeground?1:0);else if(screen.equals("background"))menu("colours",0);else screen="timeline";}
            else if(key==LSK||key==SELECT)choose();
        }
        ui.invalidate();return true;
    }
    private int rowCount(){switch(screen){case "add":return ADD.length;case "more":return MORE.length;case "insert":return INSERT.length;case "edit":return editRows().length;case "duration":return 60;case "colours":case "soundtrack":return 2;case "background":return 4;case "palette":return COLOURS.length;case "transitions":return TRANSITIONS.length;case "saved":return Math.max(1,saved.size());case "outputactions":return 4;default:return 1;}}
    private void choose(){
        if(screen.equals("add")||screen.equals("insert")){
            String chosen=(screen.equals("add")?ADD:INSERT)[option];
            if(chosen.equals("Picture")||chosen.equals("Several pictures"))pick(false,chosen.equals("Several pictures"),"insert");
            else if(chosen.equals("Video clip"))pick(true,false,"insert");else if(chosen.equals("Text")){newText=true;edit("text","");}
            else message("Add a picture or video from Camera using the file picker.","timeline");return;
        }
        if(screen.equals("more")){
            switch(option){case 0:preview();break;case 1:if(lastOutput==null)message("Save the video before exporting it.","timeline");else copyOutput();break;case 2:menu("soundtrack",0);break;case 3:menu("transitions",0);break;case 4:pending="";beginSave();break;case 5:menu("insert",0);break;case 6:request("new");break;}return;
        }
        if(screen.equals("edit")){
            String action=editRows()[option];switch(action){
                case "Edit text":newText=false;edit("text",clip().text);break;
                case "Colours":menu("colours",0);break;
                case "Duration":menu("duration",clip().frames/VideoDjTimeline.FPS-1);break;
                case "Delete":screen="delete";break;
                case "Move":if(timeline.size()>1){moveFrom=selected;screen="place";}break;
                case "Copy":clipboard=clip();moveFrom=-1;selected++;screen="place";refreshPreview();break;
                default:message("The original "+t(action)+" range controls are not implemented in the native video backend.","timeline");
            }return;
        }
        if(screen.equals("duration")){try{change(timeline.replace(selected,clip().duration(option+1)));screen="timeline";refreshPreview();}catch(IllegalArgumentException ex){message(ex.getMessage(),"duration");}return;}
        if(screen.equals("colours")){chooseForeground=option==1;if(chooseForeground)menu("palette",colourIndex(clip().foreground));else menu("background",clip().background.ordinal());return;}
        if(screen.equals("background")){
            if(option==0){chooseForeground=false;menu("palette",colourIndex(clip().colour));}
            else if(option==1)pick(false,false,"background");
            else {int other=selected+(option==2?-1:1);if(other>=0&&other<timeline.size()&&timeline.clips().get(other).kind==VideoDjTimeline.Kind.VIDEO){VideoDjTimeline.Clip item=clip();change(timeline.replace(selected,item.colours(item.foreground,item.colour,VideoDjTimeline.Background.values()[option],"")));screen="timeline";refreshPreview();}}
            return;
        }
        if(screen.equals("palette")){VideoDjTimeline.Clip item=clip();change(timeline.replace(selected,item.colours(chooseForeground?COLOURS[option]:item.foreground,chooseForeground?item.colour:COLOURS[option],chooseForeground?item.background:VideoDjTimeline.Background.COLOUR,chooseForeground?item.backgroundPicture:"")));screen="timeline";refreshPreview();return;}
        if(screen.equals("soundtrack")){if(option==0)screen="timeline";else message("Soundtracks are not supported. VideoDJ exports silent video.","soundtrack");return;}
        if(screen.equals("transitions")){if(option==0)screen="timeline";else message("Transition rendering is not implemented in the native backend.","transitions");return;}
        if(screen.equals("outputactions")){
            if(option==0)preview();else if(option==1)loadSaved();else if(option==2)copyOutput();else message(savedName+".mp4\n"+VideoDjTimeline.time(timeline.frames())+"\n176*144\nAudio codec: NONE\nFile type: mp4", "outputactions");return;
        }
        if(screen.equals("saved")&&!saved.isEmpty()){File file=saved.get(option);importSaved(file);}
    }
    private int colourIndex(int value){for(int i=0;i<COLOURS.length;i++)if(COLOURS[i]==value)return i;return 0;}
    private void edit(String next,String value){editor.set(value);editor.numeric=false;editor.maximum=next.equals("name")?48:500;screen=next;}
    private void acceptEditor(){
        editor.commit();if(editor.text.isEmpty())return;
        if(screen.equals("text")){
            try{if(newText)change(timeline.insert(selected,Collections.singletonList(VideoDjTimeline.Clip.text(editor.text))));else change(timeline.replace(selected,clip().withText(editor.text)));screen="timeline";refreshPreview();}
            catch(IllegalArgumentException ex){message(ex.getMessage(),"text");}
        }else{
            if(!VideoDjStore.validName(editor.text)){message(t("Filename contains illegal characters"),"name");return;}
            String name=editor.text;VideoDjTimeline snapshot=timeline;
            submit("Saving",()->{File output=store.output(name);VideoDjEncoder.export(snapshot,store,ui.artwork.bold,output,job,value->{main.post(()->{if(!destroyed&&busy){progress=value;ui.invalidate();}});});return output;},output->{dirty=false;lastOutput=output;savedName=name;screen="savecomplete";});
        }
    }
    private void beginSave(){if(timeline.size()==0){message("Add a picture, video clip or text first.","timeline");return;}edit("name","VideoDJ");}
    private void request(String action){pending=action;if(dirty&&timeline.size()>0)screen="dirty";else continuePending();ui.invalidate();}
    private void continuePending(){String action=pending;pending="";if(action.equals("new")||action.equals("exit")){change(new VideoDjTimeline());dirty=false;selected=0;clearPreview();screen="timeline";if(action.equals("exit")){active=false;ui.exit();}}}
    private void message(String body,String back){notice=body==null?"Operation failed":body;noticeReturn=back;screen="notice";ui.invalidate();}
    private void change(VideoDjTimeline value){timeline=value;dirty=true;queueRecovery(value);}
    private void queueRecovery(VideoDjTimeline value){
        try{worker.execute(()->{try{if(store!=null)store.recover(value);}catch(IOException failure){main.post(()->{if(!destroyed&&!busy)message("Working video recovery could not be saved: "+failure.getMessage(),"timeline");});}});}
        catch(RejectedExecutionException full){message("VideoDJ is busy. Please wait.","timeline");}
    }
    private void clearPreview(){if(preview!=null){preview.recycle();preview=null;}for(Bitmap thumb:thumbnails.values())thumb.recycle();thumbnails.clear();}
    private void refreshPreview(){
        int generation=++previewGeneration;clearPreview();if(store==null||timeline.size()==0){ui.invalidate();return;}VideoDjTimeline snapshot=timeline;int current=selected;
        try{worker.execute(()->{
            if(generation!=previewGeneration||destroyed)return;
            try(VideoDjRenderer renderer=new VideoDjRenderer(store,ui.artwork.bold)){
                Bitmap result=current<snapshot.size()?renderer.frame(snapshot,snapshot.firstFrame(current)).copy(Bitmap.Config.ARGB_8888,false):null;
                Map<Integer,Bitmap> thumbs=new HashMap<>();try{for(int i=Math.max(0,current-4);i<Math.min(snapshot.size(),Math.max(0,current-4)+5);i++){if(generation!=previewGeneration||destroyed)break;thumbs.put(i,Bitmap.createScaledBitmap(renderer.frame(snapshot,snapshot.firstFrame(i)),41,32,false));}}
                catch(IOException|RuntimeException failure){if(result!=null)result.recycle();for(Bitmap thumb:thumbs.values())thumb.recycle();throw failure;}
                main.post(()->{if(destroyed||generation!=previewGeneration){if(result!=null)result.recycle();for(Bitmap thumb:thumbs.values())thumb.recycle();return;}clearPreview();preview=result;thumbnails.putAll(thumbs);ui.invalidate();});
            }catch(IOException|RuntimeException failure){main.post(()->{if(!destroyed&&generation==previewGeneration&&!busy)message(failure.getMessage(),"timeline");});}
        });}catch(RejectedExecutionException full){/* A later key or export refreshes the selected preview. */}
        ui.invalidate();
    }
    private interface Task<T>{T run()throws Exception;}
    private interface Done<T>{void accept(T result);}
    private <T> void submit(String label,Task<T> task,Done<T> done){
        if(busy||destroyed)return;busy=true;progress=0;screen="busy";job=new VideoDjEncoder.Job();ui.invalidate();
        try{worker.execute(()->{try{job.check();T result=task.run();main.post(()->{if(destroyed)return;busy=false;job=null;done.accept(result);ui.invalidate();});}
            catch(Exception failure){main.post(()->{if(destroyed)return;busy=false;job=null;message(failure.getMessage(),label.equals("Saving")?"name":"timeline");});}});}
        catch(RejectedExecutionException full){busy=false;job=null;message("VideoDJ is busy. Please wait.","timeline");}
    }
    private void pick(boolean video,boolean several,String purpose){
        pickerPurpose=purpose;Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT);intent.setType(video?"video/*":"image/*");intent.addCategory(Intent.CATEGORY_OPENABLE);intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE,several);intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);screen="timeline";
        try{ui.activity.startActivityForResult(intent,video?PICK_VIDEO:PICK_PICTURE);}catch(ActivityNotFoundException failure){message("No document picker is available.","timeline");}
    }
    @Override public void activityResult(int request,int result,Intent data){
        if(request!=PICK_PICTURE&&request!=PICK_VIDEO&&request!=COPY_OUTPUT)return;if(result!=Activity.RESULT_OK||data==null){screen="timeline";ui.invalidate();return;}
        if(request==COPY_OUTPUT){Uri uri=data.getData();File output=lastOutput;submit("Exporting",()->{store.copyOutput(output,uri,job);return Boolean.TRUE;},ignored->message("Video exported.","timeline"));return;}
        List<Uri> uris=new ArrayList<>();if(data.getClipData()!=null){int count=data.getClipData().getItemCount();if(count>VideoDjTimeline.MAX_CLIPS){message("Too many pictures.","timeline");return;}for(int i=0;i<count;i++)uris.add(data.getClipData().getItemAt(i).getUri());}else if(data.getData()!=null)uris.add(data.getData());
        boolean video=request==PICK_VIDEO;String purpose=pickerPurpose;int at=selected;VideoDjTimeline baseline=timeline;
        if(uris.isEmpty())return;
        submit("Adding",()->{
            List<VideoDjTimeline.Clip> clips=new ArrayList<>();try{
                for(Uri uri:uris){job.check();clips.add(store.importMedia(uri,video,job));}
                if(purpose.equals("background")){VideoDjTimeline.Clip c=baseline.clips().get(at);return baseline.replace(at,c.colours(c.foreground,c.colour,VideoDjTimeline.Background.PICTURE,clips.get(0).source));}
                return baseline.insert(at,clips);
            }catch(Exception failure){for(VideoDjTimeline.Clip c:clips)try{store.source(c.source).delete();}catch(IOException ignored){}throw failure;}
        },next->{selected=at;change(next);screen="timeline";refreshPreview();});
    }
    private void copyOutput(){if(lastOutput==null){message("Save the video before exporting it.","timeline");return;}Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("video/mp4").addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE,lastOutput.getName());try{ui.activity.startActivityForResult(intent,COPY_OUTPUT);}catch(ActivityNotFoundException failure){message("No document picker is available.","timeline");}}
    private void preview(){
        if(timeline.size()==0){message("Add a picture, video clip or text first.","timeline");return;}
        try{ui.activity.startActivity(new Intent(ui.activity,VideoDjPreviewActivity.class).putExtra("project",VideoDjProjectCodec.encode(timeline)));screen="timeline";}
        catch(IOException|RuntimeException failure){message("Cannot open preview: "+failure.getMessage(),"timeline");}
    }
    /** Host integration can expose saved own videos via openSavedVideos(); firmware File manager owns this route. */
    public void openSavedVideos(){if(store==null)return;loadSaved();}
    private void loadSaved(){saved=store.saved();menu("saved",0);}
    private void importSaved(File file){
        // Own exports are already trusted private media, but import still makes an immutable private input copy.
        submit("Opening",()->{
            String token=UUID.randomUUID().toString().replace("-","")+".vid";File copied=new File(store.media,token);boolean good=false;
            try{try(InputStream in=new FileInputStream(file);FileOutputStream out=new FileOutputStream(copied)){byte[] b=new byte[32768];int n;long bytes=0;while((n=in.read(b))!=-1){job.check();bytes+=n;if(bytes>VideoDjStore.MAX_INPUT_BYTES)throw new IOException("Video is too large");out.write(b,0,n);}}
                android.media.MediaMetadataRetriever r=new android.media.MediaMetadataRetriever();try{r.setDataSource(copied.getAbsolutePath());long ms=Long.parseLong(r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION));VideoDjTimeline result=new VideoDjTimeline(Collections.singletonList(VideoDjTimeline.Clip.video(token,ms*1000)));good=true;return result;}finally{try{r.release();}catch(Exception ignored){}}
            }finally{if(!good)copied.delete();}
        },next->{change(next);selected=0;screen="timeline";refreshPreview();});
    }
    @Override public void pause(){active=false;}
    @Override public void resume(){active=true;ui.invalidate();}
    @Override public void destroy(){destroyed=true;active=false;previewGeneration++;if(job!=null)job.cancel();worker.shutdown();clearPreview();}
    @Override public Bundle save(){Bundle state=new Bundle();try{state.putByteArray("project",VideoDjProjectCodec.encode(timeline));}catch(IOException ignored){}state.putInt("selected",selected);state.putBoolean("dirty",dirty);return state;}
    @Override public void restore(Bundle state){if(state==null)return;byte[] bytes=state.getByteArray("project");if(bytes==null)return;try{timeline=VideoDjProjectCodec.decode(bytes);restored=true;selected=Math.max(0,Math.min(timeline.size(),state.getInt("selected")));dirty=state.getBoolean("dirty");screen="timeline";}catch(IOException failure){message("Working video could not be restored.","timeline");}}
}
