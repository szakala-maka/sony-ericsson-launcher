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
    private static final String[] WALLPAPER={"Picture","From theme","Application","None"};
    private enum Page { WALLPAPER, THEMES, PICTURES, APPLICATION, PREVIEW, NOTICE, REMOVE, LOADING, APPLYING }
    private final SonyUi ui;
    private final ThemeStore store;
    private final Handler main=new Handler(Looper.getMainLooper());
    private static final ExecutorService worker=Executors.newSingleThreadExecutor();
    private Page page,base;
    private boolean closed;
    private int row,request,generation,preview;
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
    private int thumbPage=-1,thumbRequest;
    private Bitmap[] thumbs=new Bitmap[9];
    private void loadGrid(){
        int start=(row/9)*9;
        if(start==thumbPage)return;
        thumbPage=start;thumbs=new Bitmap[9];
        int token=++thumbRequest;
        List<String> snapshot=keys;
        worker.execute(()->{
            Bitmap[] result=new Bitmap[9];
            for(int i=0;i<9&&start+i<=snapshot.size();i++){
                if(i+start==0)continue;
                try{result[i]=store.thumbnail(snapshot.get(start+i-1));}
                catch(IOException|RuntimeException missing){/* Selection reports an unreadable image. */}
            }
            main.post(()->{if(!closed&&token==thumbRequest){thumbs=result;ui.invalidate();}});
        });
    }

    public SonyDisplayApp(SonyUi ui){this.ui=ui;store=new ThemeStore(ui.activity.getApplicationContext());}
    @Override public String appId(){return "display";}
    @Override public boolean open(String id,Bundle args){
        boolean theme="Display_SetTheme_Id".equals(id)||"DisplayImportTheme".equals(id);
        if(!theme&&!"Settings_Background_Id".equals(id)&&!"DisplayImportWallpaper".equals(id))return false;
        generation++;request=0;choice=null;fromFiles=args!=null&&args.getBoolean("fromFiles");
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
        thumbPage=-1;thumbRequest++;
        page=base=target;row=0;choice=null;keys=Collections.emptyList();
        if(target==Page.THEMES||target==Page.PICTURES){
            boolean theme=target==Page.THEMES;
            keys=store.library(theme);
            row=1+Math.max(0,keys.indexOf(theme?store.theme():store.picture()));
        }else if(target==Page.WALLPAPER)row=current();
        ui.invalidate();
    }
    private String heading(){
        return base==Page.THEMES?"Themes":base==Page.PICTURES?"Pictures":"Wallpaper";
    }
    private void message(String text){choice=null;notice=text;page=Page.NOTICE;ui.invalidate();}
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
                    choice=candidate;adjusting=false;includeLock=true;started=SystemClock.uptimeMillis();preview=0;page=Page.PREVIEW;ui.invalidate();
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
        generation++;choice=null;
        if(fromFiles){ui.open("FileManager",new Bundle());return;}
        if(page!=base)page=base;
        else if(page==Page.PICTURES||page==Page.APPLICATION)show(Page.WALLPAPER);
        else ui.exit();
        ui.invalidate();
    }
    @Override public boolean key(int key,int unicode,int repeat){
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
        if(page==Page.PREVIEW&&choice.sync&&(key==UP||key==DOWN)&&repeat==0){
            includeLock=!includeLock;
        }else if(page==Page.PREVIEW&&(key==LEFT||key==RIGHT)&&base==Page.THEMES){
            preview=(preview+(key==RIGHT?1:2))%3;
        }else if(page==Page.PICTURES&&(key==UP||key==DOWN||key==LEFT||key==RIGHT)){
            int count=keys.size()+1;
            if(key==RIGHT||key==LEFT)row=(row+(key==RIGHT?1:count-1))%count;
            else if(key==UP)row=row>=3?row-3:row+3*((count-1-row)/3);
            else row=row+3<count?row+3:row%3;
        }else if((key==UP||key==DOWN)&&page==base){
            int count=page==Page.WALLPAPER?4:page==Page.APPLICATION?2:keys.size()+1;
            row=(row+(key==UP?count-1:1))%count;
        }else if(repeat==0){
            if(key==RSK||key==CLEAR){
                if(page==base&&row>0&&row<=keys.size()&&store.canDelete(keys.get(row-1)))page=Page.REMOVE;
                else cancel();
            }else if(key==SELECT||key==LSK){
                switch(page){
                    case WALLPAPER:
                        if(row==0)show(Page.PICTURES);
                        else if(row==2)show(Page.APPLICATION);
                        else prepare(row==1?ThemeStore.FROM:ThemeStore.NONE,false,null,null);
                        break;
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
        if(preview==0)skin.wallpaper.draw(c,elapsed);
        else if(preview==1&&skin.desktop!=null)skin.desktop.draw(c,elapsed,4);
        else{
            String id=preview==1?"Desktop_image":"Background_image";
            Bitmap b=skin.image(id);
            c.drawBitmap(b!=null?b:ui.artwork.themeImage(id),0,0,null);
            if(preview==1&&ui.activity instanceof NativeLauncherActivity){
                List<OriginalMenu.Entry> main=((NativeLauncherActivity)ui.activity).navigation().desktopEntries();
                for(int i=0;i<main.size();i++){
                    if(i==4&&skin.image("Desktop_higlight_image")!=null){
                        OriginalDesktopGeometry.Box r=OriginalDesktopGeometry.selectedBox(i);
                        c.drawBitmap(skin.image("Desktop_higlight_image"),r.left,r.top,null);
                    }
                    for(OriginalMenu.Icon icon:main.get(i).icons())if((i==4?"selected":"unselected").equals(icon.position())){
                        Bitmap glyph=ui.artwork.icon(icon.identifier());
                        OriginalDesktopGeometry.Box pos=OriginalDesktopGeometry.artwork(i,i==4,glyph.getWidth(),glyph.getHeight());
                        c.drawBitmap(glyph,pos.left,pos.top,null);break;
                    }
                }
            }
            if(preview==2){
                String[] labels={"Wallpaper","Themes","Start-up screen","Screen saver","Clock size","Brightness"};
                ui.centered(c,"Display",52,22,skin.color("Title_text",Color.WHITE));
                for(int i=0;i<labels.length;i++){
                    int y=64+i*31;
                    if(i==1&&skin.image("Highlight_small_image")!=null)
                        c.drawBitmap(skin.image("Highlight_small_image"),null,new Rect(0,y,231,y+32),null);
                    ui.text(c,labels[i],3,y+24,24,skin.color(i==1?"Highlight_text":"Text",Color.WHITE));
                }
            }
        }
        paint.setColor(0xb0000000);c.drawRect(0,0,240,28,paint);c.drawRect(0,264,240,320,paint);
        if(adjusting){
            ui.centered(c,"Move with D-pad   "+skin.wallpaper.scaleLabel(),21,18,Color.WHITE);
            ui.centered(c,"* / #  Zoom      0  Reset",284,18,Color.WHITE);
            ui.text(c,"Done",3,314,24,Color.WHITE);ui.text(c,"Cancel",166,314,22,Color.WHITE);
            return;
        }
        ui.centered(c,canFrame()?"5  Adjust picture":(base==Page.THEMES?"<  ":"")+name+(base==Page.THEMES?"  >":""),21,18,Color.WHITE);
        ui.centered(c,choice.sync?(includeLock?"Up/down: Home + lock":"Up/down: Home only"):"Keeps current wallpaper",284,16,Color.WHITE);
        ui.text(c,"Set",3,314,24,Color.WHITE);ui.text(c,"Cancel",166,314,22,Color.WHITE);
    }
    private void library(Canvas c)throws IOException{
        c.drawBitmap(ui.artwork.icon(60012),68,35,null);
        ui.text(c,"Themes",99,57,22,ui.artwork.color("Title_text"));
        int first=Math.max(0,row-6),end=Math.min(keys.size()+1,first+7);
        for(int i=first;i<end;i++){
            int y=64+(i-first)*31;
            if(i==row)c.drawBitmap(ui.artwork.themeImage("Highlight_small_image"),null,new Rect(0,y,231,y+32),null);
            String label=i==0?"Browse...":store.label(keys.get(i-1));
            c.drawBitmap(ui.artwork.icon(i==0?58934:59942),4,y+4,null);
            if(i!=0)c.drawBitmap(ui.artwork.icon(59952),31,y+4,null);
            int x=i==0?31:58;
            int save=c.save();c.clipRect(x,y,232,y+31);
            ui.text(c,label,x,y+24,24,ui.artwork.color(i==row?"Highlight_text":"Text"));c.restoreToCount(save);
        }
        int y=80+(end-first)*31;
        if(y<288){paint.setColor(ui.artwork.color("Text"));c.drawRect(57,y,175,y+1,paint);}
        ui.softkeys(c,row==0?"Open":"Set",row>0&&store.canDelete(keys.get(row-1))?"Delete":"");
    }
    @Override public void draw(Canvas c)throws IOException{
        switch(page){
            case WALLPAPER:
                int[] icons=new int[4];Arrays.fill(icons,60983);icons[current()]=58914;
                ui.choiceRows(c,"Wallpaper",WALLPAPER,icons,row,0,"Select","","");break;
            case APPLICATION:ui.list(c,"Application",Arrays.asList("K770 live wallpaper","Android wallpapers"),row,"Select","Back");break;
            case PICTURES:
                loadGrid();
                ui.pictureGrid(c,row==0?"From file":store.label(keys.get(row-1)),row,keys.size()+1,thumbPage,
                        thumbs,row>0&&store.canDelete(keys.get(row-1))?"Delete":"Back");
                break;
            case THEMES:library(c);break;
            case PREVIEW:preview(c);break;
            case NOTICE:ui.message(c,heading(),notice,0,"OK","");break;
            case REMOVE:ui.message(c,heading(),"Delete "+store.label(keys.get(row-1))+"?",0,"Yes","No");break;
            default:ui.message(c,heading(),page==Page.LOADING?"Opening...":"Applying...",0,"","");break;
        }
    }
    @Override public Bundle save(){
        Bundle out=new Bundle();out.putString("page",page.name());out.putString("base",base.name());
        out.putBoolean("adjusting",page==Page.PREVIEW&&adjusting);out.putBoolean("fromFiles",fromFiles);out.putInt("row",row);out.putInt("request",request);return out;
    }
    @Override public void restore(Bundle state){
        if(state==null){show(Page.WALLPAPER);return;}
        Page target=Page.valueOf(state.getString("base","WALLPAPER"));
        show(target);row=Math.min(Math.max(0,state.getInt("row")),target==Page.WALLPAPER?3:target==Page.APPLICATION?1:keys.size());
        request=state.getInt("request");fromFiles=state.getBoolean("fromFiles");
    }
    @Override public void pause(){
        if(page==Page.LOADING){generation++;page=base;}
        if(page==Page.PREVIEW&&ui.activity instanceof NativeLauncherActivity
                &&((NativeLauncherActivity)ui.activity).activeApp()!=this){choice=null;page=base;}
    }
    @Override public void destroy(){closed=true;generation++;choice=null;}
}
