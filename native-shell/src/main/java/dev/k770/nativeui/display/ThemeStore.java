package dev.k770.nativeui.display;

import android.app.WallpaperInfo;
import android.app.WallpaperManager;
import android.content.*;
import android.graphics.Bitmap;
import android.net.Uri;
import android.util.AtomicFile;
import dev.k770.nativeui.NativeArtwork;
import dev.k770.nativeui.OriginalTheme;
import java.io.*;
import java.security.*;
import java.util.*;

/** Private library. Import names are labels only, never paths. */
public final class ThemeStore {
    static final String DEFAULT="VanillaGlow", FROM="from", NONE="none";
    static final List<String> THEMES=Arrays.asList("Aperture","Clarity","Grid line",DEFAULT);
    static final List<String> PICTURES=Arrays.asList("Call.jpg","Contour.jpg","Sony Ericsson.gif","Picture_Sony Ericsson_6023.1.png");
    static final int THEME_LIMIT=8*1024*1024, PHOTO_LIMIT=24*1024*1024;
    private static final String PREF="sony-display-v1";
    final SharedPreferences prefs;
    private final Context context;
    private final File folder;
    public ThemeStore(Context context){
        this.context=context;
        prefs=context.getSharedPreferences(PREF,0);
        folder=new File(context.getFilesDir(),"display");
    }
    public String themeLabel(){return label(theme());}
    public String theme(){return prefs.getString("theme",DEFAULT);}
    String picture(){return prefs.getString("picture",FROM);}
    public String wallpaperLabel(){
        String pic=picture();
        if(pic.equals(FROM)||pic.startsWith("theme:"))return "From theme";
        return pic.equals(NONE)?"None":label(pic);
    }
    String label(String key){
        if("Picture_Sony Ericsson_6023.1.png".equals(key))return "Sony Ericsson";
        String label=prefs.getString("name."+key,key);
        return label.replaceFirst("(?i)\\.(thm|png|jpe?g|gif|webp|bmp|heic)$","");
    }
    List<String> library(boolean themes){
        List<String> keys=new ArrayList<>(themes?THEMES:PICTURES);
        List<String> extra=new ArrayList<>();
        for(String k:prefs.getAll().keySet())if(k.startsWith(themes?"name.t-":"name.p-"))extra.add(k.substring(5));
        extra.sort(Comparator.comparing(this::label,String.CASE_INSENSITIVE_ORDER));
        keys.addAll(extra);
        return keys;
    }
    static byte[] read(InputStream input,int limit)throws IOException{
        if(input==null)throw new IOException("Unable to read file");
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        byte[] chunk=new byte[16384];
        for(int n;(n=input.read(chunk))!=-1;){
            if(n==0||n>limit-out.size())throw new IOException("File is too large or unreadable");
            out.write(chunk,0,n);
        }
        return out.toByteArray();
    }
    byte[] readUri(Uri uri,boolean theme)throws IOException{
        if(!"content".equals(uri.getScheme())&&!"file".equals(uri.getScheme()))throw new IOException("Choose a local file");
        try(InputStream in=context.getContentResolver().openInputStream(uri)){
            return read(in,theme?THEME_LIMIT:PHOTO_LIMIT);
        }
    }
    private InputStream open(String key,boolean theme)throws IOException{
        if(theme&&THEMES.contains(key))return context.getAssets().open(key.equals(DEFAULT)?NativeArtwork.THEME_ASSET:"sony/fs/tpa/user/theme/"+key+".thm");
        if(!theme&&PICTURES.contains(key))return context.getAssets().open("sony/idle/"+key);
        if(!key.matches((theme?"t":"p")+"-[0-9a-f]{64}"))throw new IOException("Unknown display file");
        return new AtomicFile(new File(folder,key)).openRead();
    }
    static final class Thumbnail {
        final Bitmap still;
        final ThemeAnimation animation;
        Thumbnail(Bitmap still,ThemeAnimation animation){this.still=still;this.animation=animation;}
    }
    Thumbnail thumbnail(String key,int remaining)throws IOException{
        try(InputStream in=open(key,false)){
            byte[] data=read(in,PHOTO_LIMIT);
            Bitmap still=WallpaperArt.bitmap(data,128);
            return new Thumbnail(still,ThemeAnimation.prepare(data,still.getWidth(),still.getHeight(),remaining));
        }
    }
    String details(String key)throws IOException{
        byte[] bytes;
        try(InputStream in=open(key,true)){bytes=read(in,THEME_LIMIT);}
        OriginalTheme theme=OriginalTheme.forDisplay(new ByteArrayInputStream(bytes));
        StringBuilder text=new StringBuilder(label(key)).append("\nTHM ").append(theme.version)
                .append("\n").append(bytes.length).append(" bytes");
        for(String tag:new String[]{"Author_firstname","Author_lastname","Author_organisation"}){
            if(theme.declarations(tag).size()!=1)continue;
            String value=theme.unique(tag).get("value");
            if(value!=null&&!value.trim().isEmpty())
                text.append('\n').append(value.substring(0,Math.min(value.length(),96)).replaceAll("[\\p{Cc}\\p{Cf}]"," "));
        }
        int colors=0,images=0;
        for(String tag:theme.propertyNames())if(theme.declarations(tag).size()==1){
            if(theme.unique(tag).containsKey("Color"))colors++;
            if(tag.endsWith("_image")&&theme.unique(tag).containsKey("Source"))images++;
        }
        text.append('\n').append(colors).append(" colors\n").append(images).append(" images");
        for(String tag:new String[]{"Standby_image","Desktop_style"}){
            String source=ThemeSkin.source(theme,tag);
            if(!source.isEmpty())text.append('\n').append(source.substring(0,Math.min(96,source.length())));
        }
        return text.toString();
    }
    private OriginalTheme loadTheme(String key)throws IOException{
        try(InputStream in=open(key,true)){return OriginalTheme.forDisplay(in);}
    }
    private WallpaperArt picture(String key)throws IOException{
        if(key.equals(NONE))return WallpaperArt.solid(0xff5d5d5d);
        if(key.startsWith("theme:")){
            OriginalTheme theme=loadTheme(key.substring(6));
            String source=ThemeSkin.source(theme,"Standby_image");
            return source.isEmpty()?WallpaperArt.solid(theme.rgb("Standby")):WallpaperArt.decode(ThemeSkin.member(theme,source));
        }
        try(InputStream in=open(key,false)){return WallpaperArt.decode(read(in,PHOTO_LIMIT));}
    }
    static final class Choice {
        final String theme,picture;
        final ThemeSkin skin;
        final boolean sync;
        String key,name;
        byte[] bytes;
        Choice(String theme,String picture,ThemeSkin skin,boolean sync){
            this.theme=theme;this.picture=picture;this.skin=skin;this.sync=sync;
        }
    }
    Choice prepare(String key,boolean isTheme,byte[] bytes,String name)throws IOException{
        if(bytes!=null){
            try{
                byte[] hash=MessageDigest.getInstance("SHA-256").digest(bytes);
                key=(isTheme?"t-":"p-")+String.format(Locale.ROOT,"%064x",new java.math.BigInteger(1,hash));
            }catch(NoSuchAlgorithmException e){throw new IOException(e);}
        }
        String id=isTheme?key:theme();
        OriginalTheme t=isTheme&&bytes!=null?OriginalTheme.forDisplay(new ByteArrayInputStream(bytes)):loadTheme(id);
        String pic=isTheme?FROM:key;
        WallpaperArt override=FROM.equals(pic)?null:bytes!=null?WallpaperArt.decode(bytes):picture(pic);
        ThemeSkin skin=ThemeSkin.prepare(context,t,override);
        boolean sync=skin.changesWallpaper;
        if(!sync){
            // A colour-only theme keeps the previous wallpaper, including across restart.
            pic=picture().equals(FROM)?"theme:"+theme():picture();
            skin=ThemeSkin.prepare(context,t,picture(pic));
        }
        restoreFrame(pic,skin.wallpaper);
        Choice result=new Choice(id,pic,skin,sync);
        result.key=key;result.name=name;result.bytes=bytes;
        return result;
    }
    public ThemeSkin restore()throws IOException{
        if(DEFAULT.equals(theme())&&FROM.equals(picture()))return null;
        ThemeSkin skin=ThemeSkin.prepare(context,loadTheme(theme()),FROM.equals(picture())?null:picture(picture()));
        restoreFrame(picture(),skin.wallpaper);
        return skin;
    }
    private void restoreFrame(String key,WallpaperArt art){
        if(art!=null&&key.equals(picture())&&!FROM.equals(key))
            art.framing(prefs.getInt("framing",11010));
    }
    WallpaperArt currentWallpaper()throws IOException{
        WallpaperArt art=picture().equals(FROM)?picture("theme:"+theme()):picture(picture());
        restoreFrame(picture(),art);
        return art;
    }
    boolean canDelete(String key){
        return key.matches("[tp]-[0-9a-f]{64}")&&!key.equals(theme())&&!key.equals(picture())&&!picture().equals("theme:"+key);
    }
    synchronized void remove(String key)throws IOException{
        if(!canDelete(key))throw new IOException("Choose a different theme or picture first");
        if(!prefs.edit().remove("name."+key).commit())throw new IOException("Could not save library");
        new AtomicFile(new File(folder,key)).delete();
    }
    private void store(Choice choice)throws IOException{
        SharedPreferences.Editor edit=prefs.edit();
        if(choice.bytes!=null){
            if(!folder.isDirectory()&&!folder.mkdirs())throw new IOException("Cannot create the theme library");
            File dest=new File(folder,choice.key);
            if(!dest.exists()){
                long used=0;File[] entries=folder.listFiles();
                if(entries==null)throw new IOException("Cannot read the theme library");
                for(File file:entries)used+=file.length();
                if(used+choice.bytes.length>128L*1024*1024)throw new IOException("Library full. Remove an imported item.");
                AtomicFile file=new AtomicFile(dest);
                FileOutputStream out=file.startWrite();
                try{out.write(choice.bytes);file.finishWrite(out);}
                catch(IOException e){file.failWrite(out);throw e;}
            }
            edit.putString("name."+choice.key,choice.name);
        }
        edit.putInt("framing",choice.skin.wallpaper.framing());
        if(!edit.putString("theme",choice.theme).putString("picture",choice.picture)
                .putLong("revision",prefs.getLong("revision",0)+1).commit())throw new IOException("Could not save display settings");
    }
    interface SystemWallpaper {void set(WallpaperArt art)throws IOException;}
    void setSystem(WallpaperArt art,boolean includeLock)throws IOException{
        WallpaperManager wm=WallpaperManager.getInstance(context);
        if(!wm.isWallpaperSupported()||!wm.isSetWallpaperAllowed())throw new IOException("Android policy blocks wallpaper changes");
        WallpaperInfo current=wm.getWallpaperInfo();
        // Preserve the live engine when installed. Its revision listener refreshes home.
        boolean live=current!=null&&current.getComponent().equals(new ComponentName(context,SonyWallpaperService.class));
        int flags=live?0:WallpaperManager.FLAG_SYSTEM;
        if(includeLock&&(!live||wm.getWallpaperId(WallpaperManager.FLAG_LOCK)>0))flags|=WallpaperManager.FLAG_LOCK;
        if(flags!=0&&wm.setBitmap(art.systemFrame(),null,false,flags)<=0)throw new IOException("Android declined the wallpaper");
    }
    synchronized String apply(Choice choice,SystemWallpaper system)throws IOException{
        store(choice);
        if(choice.sync)try{system.set(choice.skin.wallpaper);}
        catch(IOException|RuntimeException e){return "Saved in launcher. Android wallpaper unchanged. "+e.getMessage();}
        return choice.skin.warning;
    }
}
