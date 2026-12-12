package dev.k770.nativeui.display;

import android.app.*;
import android.content.*;
import android.database.Cursor;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.provider.OpenableColumns;
import dev.k770.nativeui.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

/** Physical-key wallpaper and theme selection. Parsing and wallpaper IPC run off the UI thread. */
public final class SonyDisplayApp implements SonyApp {
    private static final int PICK_THEME=7800, PICK_PICTURE=7801;
    private enum Page { WALLPAPER, THEMES, MORE, INFORMATION, FOLDERS, PICTURES, APPLICATION, PREVIEW, NOTICE, REMOVE, LOADING, APPLYING }
    private final SonyUi ui;
    private final ThemeStore store;
    private final Handler main=new Handler(Looper.getMainLooper());
    private static final ExecutorService worker=Executors.newSingleThreadExecutor();
    private Page page,base;
    private boolean closed;
    private int row,request,generation,preview;
    private ThemePreview samples;
    private boolean fullPreview;
    private static final ThemePreview.Screen[] SCREENS=ThemePreview.Screen.values();
    private boolean includeLock,fromFiles,adjusting;
    private int previousFrame;
    private boolean canFrame(){
        return choice!=null&&base!=Page.THEMES&&choice.sync&&!ThemeStore.FROM.equals(choice.picture)
                &&choice.skin.wallpaper.adjustable();
    }
    private long started;
    private String notice="",name="";
    private List<String> keys=Collections.emptyList();
    private ThemeStore.Choice choice;
    private final Paint paint=new Paint();
    private int thumbPage=-1,playing=-1,option,scroll;
    private volatile int thumbRequest;
    private long playStart;
    private String information;
    private final Bitmap[] thumbs=new Bitmap[9];
    private final ThemeStore.Thumbnail[] loaded=new ThemeStore.Thumbnail[9];
    private final dev.k770.nativeui.files.PictureMotion reveal=new dev.k770.nativeui.files.PictureMotion();
    private String t(int slot)throws IOException{return ui.artwork.language.slot(slot);}

    private void resetGrid(){
        thumbPage=-1;thumbRequest++;playing=-1;
        Arrays.fill(loaded,null);Arrays.fill(thumbs,null);
    }
    private void loadGrid(){
        int start=(row/9)*9;
        if(start==thumbPage)return;
        resetGrid();thumbPage=start;
        int token=thumbRequest;
        List<String> snapshot=keys;
        worker.execute(()->{
            int remaining=ThemeAnimation.PIXEL_BUDGET;
            for(int i=0;i<9&&start+i<=snapshot.size()&&token==thumbRequest;i++){
                if(i+start==0)continue;
                try{
                    int cell=i;
                    ThemeStore.Thumbnail result=store.thumbnail(snapshot.get(start+i-1),remaining);
                    if(result.animation!=null)remaining-=result.animation.pixelCost;
                    main.post(()->{if(!closed&&token==thumbRequest){loaded[cell]=result;ui.invalidate();}});
                }catch(IOException|RuntimeException missing){/* Selection reports an unreadable image. */}
            }
        });
    }
    private void pictures(Canvas c)throws IOException{
        loadGrid();
        long now=ui.motionTime();
        int caption=reveal.grid(keys,thumbPage,row,now);
        if(now>=0&&(playing!=row||now<playStart)){playing=row;playStart=now;}
        for(int i=0;i<9;i++){
            int index=thumbPage+i;
            ThemeStore.Thumbnail item=loaded[i];
            thumbs[i]=null;
            if(item==null||!reveal.visible(index,thumbPage==0?i-1:i,now))continue;
            if(index==row&&item.animation!=null&&now>=0){
                item.animation.advance(now-playStart);
                thumbs[i]=item.animation.bitmap;
            }else thumbs[i]=item.still;
        }
        ui.pictureGrid(c,caption==0?t(6568):store.label(keys.get(caption-1)),row,keys.size()+1,
                thumbPage,thumbs,row>0&&store.canDelete(keys.get(row-1))?t(2998):t(2976));
    }

    public SonyDisplayApp(SonyUi ui){this.ui=ui;store=new ThemeStore(ui.activity.getApplicationContext());}
    @Override public String appId(){return "display";}
    @Override public boolean open(String id,Bundle args){
        boolean theme="Display_SetTheme_Id".equals(id)||"DisplayImportTheme".equals(id);
        if(!theme&&!"Settings_Background_Id".equals(id)&&!"DisplayImportWallpaper".equals(id))return false;
        generation++;request=0;choice=null;samples=null;fromFiles=args!=null&&args.getBoolean("fromFiles");
        show(theme?Page.THEMES:Page.WALLPAPER);
        if(id.startsWith("DisplayImport")){
            String uri=args==null?null:args.getString("uri");
            if(uri==null)message("Choose a file first.");
            else prepare(null,theme,Uri.parse(uri),args.getString("name"));
        }
        return true;
    }
    private int current(){
        String pic=store.picture();
        return ThemeStore.NONE.equals(pic)?3:ThemeStore.FROM.equals(pic)||pic.startsWith("theme:")?1:0;
    }
    private void show(Page target){
        resetGrid();information=null;
        page=base=target;row=0;choice=null;samples=null;keys=Collections.emptyList();
        if(target==Page.THEMES||target==Page.PICTURES){
            boolean theme=target==Page.THEMES;
            keys=store.library(theme);
            row=1+Math.max(0,keys.indexOf(theme?store.theme():store.picture()));
        }else if(target==Page.WALLPAPER)row=current();
        ui.invalidate();
    }
    private String heading()throws IOException{
        return t(base==Page.THEMES?1451:base==Page.PICTURES?3421:3451);
    }
    private void message(String text){choice=null;samples=null;notice=text;page=Page.NOTICE;ui.invalidate();}
    private static String label(String s,boolean theme){
        if(s==null||s.trim().isEmpty())return theme?"Imported theme":"Picture";
        s=s.replaceAll("[\\p{Cc}\\p{Cf}]"," ").trim();
        return s.substring(0,Math.min(96,s.length()));
    }
    private String fileName(Uri uri){
        try(Cursor c=ui.activity.getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
            if(c!=null&&c.moveToFirst())return c.getString(0);
        }catch(RuntimeException ignored){/* optional metadata */}
        return uri.getLastPathSegment();
    }
    private void prepare(String key,boolean theme,Uri uri,String suppliedName){
        page=Page.LOADING;int token=++generation;ui.invalidate();
        worker.execute(()->{
            try{
                String title=label(uri==null?store.label(key):suppliedName!=null?suppliedName:fileName(uri),theme);
                byte[] bytes=uri==null?null:store.readUri(uri,theme);
                ThemeStore.Choice candidate=store.prepare(key,theme,bytes,title);
                main.post(()->{
                    if(closed||token!=generation)return;
                    name=ThemeStore.FROM.equals(key)?"From theme":ThemeStore.NONE.equals(key)?"None":title;
                    choice=candidate;adjusting=false;fullPreview=false;
                    samples=base==Page.THEMES&&ui.activity instanceof NativeLauncherActivity
                            ?new ThemePreview((NativeLauncherActivity)ui.activity):null;
                    includeLock=true;started=SystemClock.uptimeMillis();preview=0;page=Page.PREVIEW;ui.invalidate();
                });
            }catch(IOException|RuntimeException e){
                main.post(()->{if(!closed&&token==generation)message("Cannot open file. "+e.getMessage());});
            }
        });
    }
    private void apply(){
        ThemeStore.Choice selected=choice;
        boolean lock=includeLock;
        int token=++generation;
        page=Page.APPLYING;ui.invalidate();
        worker.execute(()->{
            try{
                String result=store.apply(selected,art->store.setSystem(art,lock));
                main.post(()->{
                    // The launcher shares its artwork across activity recreation.
                    boolean vanilla=ThemeStore.DEFAULT.equals(selected.theme)&&ThemeStore.FROM.equals(selected.picture);
                    ui.artwork.install(vanilla?null:selected.skin);
                    if(closed||token!=generation)return;
                    show(base==Page.THEMES?Page.THEMES:Page.WALLPAPER);
                    if(!result.isEmpty())message(result);
                    else if(fromFiles)ui.open("FileManager",new Bundle());
                    else if(base==Page.WALLPAPER)ui.exit();
                });
            }catch(IOException|RuntimeException e){
                main.post(()->{if(!closed&&token==generation)message("Unable to save. "+e.getMessage());});
            }
        });
    }
    private void browse(){
        boolean theme=base==Page.THEMES;
        Intent picker=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType(theme?"*/*":"image/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        if(base==Page.FOLDERS){
            picker.putExtra(android.provider.DocumentsContract.EXTRA_INITIAL_URI,
                    android.provider.DocumentsContract.buildDocumentUri(
                            "com.android.externalstorage.documents","primary:DCIM/Camera"));
        }
        request=theme?PICK_THEME:PICK_PICTURE;
        try{ui.activity.startActivityForResult(picker,request);}
        catch(ActivityNotFoundException|SecurityException e){request=0;message("No file picker available. Use File manager.");}
    }
    private void live(){
        Intent intent=row==0?new Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
                .putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,new ComponentName(ui.activity,SonyWallpaperService.class))
                :new Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER);
        try{ui.activity.startActivity(intent);}
        catch(ActivityNotFoundException|SecurityException e){message("Live wallpapers are unavailable on this device.");}
    }
    @Override public void activityResult(int code,int result,Intent data){
        if(request==0||request!=code||closed)return;
        request=0;
        if(result==Activity.RESULT_OK&&data!=null&&data.getData()!=null&&"content".equals(data.getData().getScheme()))
            prepare(null,code==PICK_THEME,data.getData(),null);
    }
    private void cancel(){
        if(page==Page.APPLYING)return;
        generation++;choice=null;samples=null;
        if(fromFiles){ui.open("FileManager",new Bundle());return;}
        if(page!=base)page=base;
        else if(page==Page.PICTURES){show(Page.FOLDERS);row=1;}
        else if(page==Page.FOLDERS||page==Page.APPLICATION){
            int selected=page==Page.FOLDERS?0:2;
            show(Page.WALLPAPER);row=selected;
        }
        else ui.exit();
        ui.invalidate();
    }
    @Override public boolean key(int key,int unicode,int repeat){
        if(page==Page.PREVIEW&&samples!=null){
            if(key==LEFT||key==RIGHT){
                preview=(preview+(key==RIGHT?1:SCREENS.length-1))%SCREENS.length;
                ui.invalidate();return true;
            }
            // In an unobstructed sample, even the apparent Send/Save softkeys
            // only return to the controls. Applying needs a separate fresh press.
            if(fullPreview||unicode=='0'){
                if(repeat==0){fullPreview=!fullPreview;ui.invalidate();}
                return true;
            }
        }
        if(page==Page.PREVIEW&&canFrame()){
            WallpaperArt art=choice.skin.wallpaper;
            if(adjusting){
                if(key==LEFT||key==RIGHT)art.adjust(key==LEFT?-1:1,0,0);
                else if(key==UP||key==DOWN)art.adjust(0,key==UP?-1:1,0);
                else if(unicode=='#'||unicode=='*')art.adjust(0,0,unicode=='#'?1:-1);
                else if(repeat==0){
                    if(unicode=='0')art.framing(11010);
                    else if(key==SELECT||key==LSK)adjusting=false;
                    else if(key==BACK||key==RSK||key==CLEAR||key==END){
                        art.framing(previousFrame);adjusting=false;
                    }
                }
                ui.invalidate();return true;
            }
            if(unicode=='5'&&repeat==0){previousFrame=art.framing();adjusting=true;ui.invalidate();return true;}
        }
        if(key==BACK||key==END){cancel();return true;}
        if(page==Page.LOADING||page==Page.APPLYING)return true;
        if(page==Page.INFORMATION){
            if(key==DOWN)scroll=Math.min(scroll+1,Math.max(0,ui.wrap(information,20,230).size()-9));
            else if(key==UP)scroll=Math.max(0,scroll-1);
            else if(repeat==0&&(key==LSK||key==SELECT||key==RSK||key==CLEAR))cancel();
        }else if(page==Page.MORE){
            String keyName=keys.get(row-1);
            int count=store.canDelete(keyName)?3:2;
            if(key==UP||key==DOWN)option=(option+(key==UP?count-1:1))%count;
            else if(repeat==0&&(key==RSK||key==CLEAR))cancel();
            else if(repeat==0&&(key==SELECT||key==LSK)){
                if(option==0)prepare(keyName,true,null,null);
                else if(option==1)details(keyName);
                else if(count==3)page=Page.REMOVE;
            }
        }else if(page==Page.PREVIEW&&choice.sync&&(key==UP||key==DOWN)&&repeat==0){
            includeLock=!includeLock;
        }else if(page==Page.PICTURES&&(key==UP||key==DOWN||key==LEFT||key==RIGHT)){
            int count=keys.size()+1;
            if(key==RIGHT||key==LEFT)row=(row+(key==RIGHT?1:count-1))%count;
            else if(key==UP)row=row>=3?row-3:row+3*((count-1-row)/3);
            else row=row+3<count?row+3:row%3;
        }else if((key==UP||key==DOWN)&&page==base){
            int count=page==Page.WALLPAPER?4:(page==Page.APPLICATION||page==Page.FOLDERS)?2:keys.size()+1;
            row=(row+(key==UP?count-1:1))%count;
        }else if(repeat==0){
            if(key==RSK||key==CLEAR){
                if(page==Page.THEMES&&row>0&&key==RSK){page=Page.MORE;option=0;}
                else if(page==base&&row>0&&row<=keys.size()&&store.canDelete(keys.get(row-1)))page=Page.REMOVE;
                else cancel();
            }else if(key==SELECT||key==LSK){
                switch(page){
                    case WALLPAPER:
                        if(row==0)show(Page.FOLDERS);
                        else if(row==2)show(Page.APPLICATION);
                        else prepare(row==1?ThemeStore.FROM:ThemeStore.NONE,false,null,null);
                        break;
                    case FOLDERS:if(row==0)browse();else show(Page.PICTURES);break;
                    case APPLICATION:live();break;
                    case THEMES:case PICTURES:
                        if(row==0)browse();else prepare(keys.get(row-1),page==Page.THEMES,null,null);
                        break;
                    case PREVIEW:apply();break;
                    case REMOVE:
                        try{store.remove(keys.get(row-1));show(base);}
                        catch(IOException e){message(e.getMessage());}
                        break;
                    case NOTICE:cancel();break;
                    default:break;
                }
            }
        }
        ui.invalidate();return true;
    }
    @Override public boolean drawsOverStatus(){return page==Page.PREVIEW;}
    private void preview(Canvas c)throws IOException{
        ThemeSkin skin=choice.skin;
        long elapsed=SystemClock.uptimeMillis()-started;
        if(samples!=null){
            boolean vanilla=ThemeStore.DEFAULT.equals(choice.theme)&&ThemeStore.FROM.equals(choice.picture);
            samples.draw(c,vanilla?null:skin,SCREENS[preview],name,elapsed,System.currentTimeMillis());
            if(fullPreview)return;
        }else skin.wallpaper.draw(c,elapsed);
        paint.setColor(samples==null?0xb0000000:0xff15131c);c.drawRect(0,0,240,28,paint);c.drawRect(0,264,240,320,paint);
        if(adjusting){
            ui.centered(c,"Move with D-pad   "+skin.wallpaper.scaleLabel(),21,18,Color.WHITE);
            ui.centered(c,"* / #  Zoom      0  Reset",284,18,Color.WHITE);
            ui.chrome.previewKeys(c,t(2194),null,t(2166));
            return;
        }
        if(samples==null)ui.centered(c,canFrame()?"5  Adjust picture":name,21,18,Color.WHITE);
        else{
            ui.text(c,"< "+(preview+1)+"/"+SCREENS.length+" >",4,21,17,Color.WHITE);
            int saved=c.save();c.clipRect(69,0,237,28);
            ui.text(c,name,69,21,18,Color.WHITE);c.restoreToCount(saved);

        }
        ui.centered(c,choice.sync?(includeLock?"Up/down: Home + lock":"Up/down: Home only"):"Keeps current wallpaper",284,16,Color.WHITE);
        ui.chrome.previewKeys(c,t(1412),samples==null?null:"0 Full",t(2166));
    }
    private void details(String key){
        page=Page.LOADING;int token=++generation;
        worker.execute(()->{
            try{
                String text=store.details(key);
                main.post(()->{
                    if(token!=generation||closed)return;
                    information=text;scroll=0;page=Page.INFORMATION;ui.invalidate();
                });
            }catch(IOException|RuntimeException e){
                main.post(()->{if(!closed&&token==generation)message("Cannot read theme. "+e.getMessage());});
            }
        });
    }
    private void library(Canvas c)throws IOException{
        int first=Math.max(0,row-6),end=Math.min(keys.size()+1,first+7);
        String[] labels=new String[end-first];
        for(int i=first;i<end;i++)labels[i-first]=i==0?t(1090)+"...":store.label(keys.get(i-1));
        ui.themeRows(c,t(1451),labels,first,row,keys.size()+1);
        ui.softkeys(c,row==0?t(1286):t(1412),row>0?t(2232):"");
    }
    @Override public void draw(Canvas c)throws IOException{
        switch(page){
            case WALLPAPER:
                int[] icons=new int[4];Arrays.fill(icons,60983);icons[current()]=58914;
                ui.displayChoices(c,t(3451),new String[]{t(3449),t(3450),t(3447),t(3448)},icons,row);break;
            case FOLDERS:
                ui.displayChoices(c,t(3451),new String[]{t(1098),t(3421)},new int[]{58928,58940},row);break;
            case APPLICATION:ui.list(c,t(3447),Arrays.asList("K770 live wallpaper","Android wallpapers"),row,t(2270),t(2976));break;
            case PICTURES:pictures(c);break;
            case THEMES:library(c);break;
            case MORE:
                library(c);
                List<String> options=new ArrayList<>(Arrays.asList(t(1309),t(1190)));
                if(store.canDelete(keys.get(row-1)))options.add(t(2998));
                ui.messageMore(c,options,option,t(2270),"");break;
            case INFORMATION:ui.message(c,t(1190),information,scroll,t(2243),"");break;
            case PREVIEW:preview(c);break;
            case NOTICE:ui.message(c,heading(),notice,0,t(2243),"");break;
            case REMOVE:ui.message(c,heading(),t(2998)+" "+store.label(keys.get(row-1))+"?",0,t(2291),t(2238));break;
            default:
                if(base==Page.THEMES)library(c);
                else ui.title(c,heading());
                c.drawBitmap(ui.artwork.icon(60246),87,127,null);ui.softkeys(c,"","");break;
        }
    }
    @Override public Bundle save(){
        Bundle out=new Bundle();out.putString("page",page.name());out.putString("base",base.name());
        out.putBoolean("fullPreview",page==Page.PREVIEW&&fullPreview);
        out.putInt("sample",preview);
        out.putBoolean("adjusting",page==Page.PREVIEW&&adjusting);out.putBoolean("fromFiles",fromFiles);out.putInt("row",row);out.putInt("request",request);return out;
    }
    @Override public void restore(Bundle state){
        if(state==null){show(Page.WALLPAPER);return;}
        Page target=Page.valueOf(state.getString("base","WALLPAPER"));
        show(target);row=Math.min(Math.max(0,state.getInt("row")),target==Page.WALLPAPER?3:(target==Page.APPLICATION||target==Page.FOLDERS)?1:keys.size());
        request=state.getInt("request");fromFiles=state.getBoolean("fromFiles");
    }
    @Override public void pause(){
        if(page==Page.LOADING){generation++;page=base;}
        if(page==Page.PREVIEW&&ui.activity instanceof NativeLauncherActivity
                &&((NativeLauncherActivity)ui.activity).activeApp()!=this){choice=null;samples=null;page=base;}
    }
    @Override public void destroy(){closed=true;generation++;resetGrid();choice=null;samples=null;}
}
