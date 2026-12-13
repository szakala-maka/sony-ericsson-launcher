package dev.k770.nativeui.display;

import android.content.Context;
import android.graphics.*;
import dev.k770.nativeui.OriginalTheme;
import dev.k770.nativeui.swf.DesktopMovie;
import java.io.*;
import java.util.*;

/** One validated, fully prepared appearance. No I/O while composing the LCD. */
public final class ThemeSkin {
    private final Map<String,Bitmap> images=new HashMap<>();
    private final List<ThemeAnimation> animations=new ArrayList<>();
    private final Map<String,Integer> colors=new HashMap<>();
    public final WallpaperArt wallpaper;
    public final DesktopMovie desktop;
    public final boolean changesWallpaper;
    public final String warning;
    public final OriginalTheme descriptor;

    private ThemeSkin(OriginalTheme t,WallpaperArt w,DesktopMovie d,boolean changes,String warning){
        descriptor=t;wallpaper=w;desktop=d;changesWallpaper=changes;this.warning=warning;
    }
    public boolean hasAnimatedImages(){return !animations.isEmpty();}
    public Bitmap image(String name){return images.get(name);}
    /** UI thread, once before composing a frame. Time is absolute since playback began. */
    public void advance(long elapsedMs){
        for(int i=0;i<animations.size();i++)animations.get(i).advance(elapsedMs);
    }
    public int color(String name,int fallback){Integer c=colors.get(name);return c==null?fallback:c;}
    public boolean hasColor(String name){return colors.containsKey(name);}
    static String source(OriginalTheme t,String key)throws IOException{
        if(t.declarations(key).isEmpty())return "";
        String name=t.unique(key).get("Source");
        return name==null?"":name;
    }
    static byte[] member(OriginalTheme t,String name)throws IOException{
        if(t.memberNames().contains(name))return t.member(name);
        for(String k:t.memberNames())if(k.equalsIgnoreCase(name)||k.equalsIgnoreCase("./"+name))return t.member(k);
        throw new IOException("Missing theme image: "+name);
    }
    static ThemeSkin prepare(Context context, OriginalTheme t, WallpaperArt override)throws IOException{
        String standby=source(t,"Standby_image");
        String desktopFile=source(t,"Desktop_style");
        String warning="";
        DesktopMovie desktop=null;
        if(!desktopFile.isEmpty()){
            if("Aperture_desktop.swf".equals(desktopFile)){
                try(InputStream in=context.getAssets().open("sony/fs/tpa/preset/system/desktop/flash/"+desktopFile)){
                    desktop=DesktopMovie.decode(ThemeStore.read(in,512*1024));
                }
            }else warning="Uses the standard menu for this desktop.";
        }
        WallpaperArt art=override;
        if(art==null&&!standby.isEmpty())art=WallpaperArt.decode(member(t,standby));
        if(art==null&&!t.declarations("Standby").isEmpty())art=WallpaperArt.solid(t.rgb("Standby"));
        ThemeSkin skin=new ThemeSkin(t,art,desktop,art!=null,warning);
        int pixels=0,animationBudget=ThemeAnimation.PIXEL_BUDGET;
        for(String tag:t.propertyNames()){
            if(t.declarations(tag).size()!=1)continue;
            Map<String,String> a=t.unique(tag);
            if(a.containsKey("Color"))skin.colors.put(tag,t.rgb(tag));
            if(!tag.endsWith("_image")||tag.equals("Standby_image")||!a.containsKey("Source"))continue;
            String name=a.get("Source");
            if(name.isEmpty())continue;
            byte[] data=member(t,name);
            Bitmap b=WallpaperArt.bitmap(data,640);
            pixels+=b.getWidth()*b.getHeight();
            if(pixels>3*1024*1024)throw new IOException("Theme artwork exceeds memory budget");
            int width=b.getWidth(),height=b.getHeight();
            switch(tag){
                case "Background_image":case "Desktop_image":width=240;height=320;break;
                case "Tab_image":case "Title_image":width=240;height=68;break;
                case "Title_small_image":width=240;height=36;break;
                case "Tab_selected_image":width=69;height=39;break;
                case "Tab_unselected_image":width=48;height=33;break;
                case "Popup_image":width=214;height=234;break;
                case "Input_image":width=240;height=266;break;
                case "Input_small_image":width=240;height=226;break;
                case "Standby_statusbar_image":case "Statusbar_image":width=240;height=28;break;
                case "Standby_softkey_image":case "Softkey_image":case "Softkey_left_pressed_image":
                case "Softkey_right_pressed_image":width=240;height=30;break;
                case "Morelist_image":width=212;height=193;break;
                case "Desktop_highlight_image":tag="Desktop_higlight_image"; // fall through
                case "Desktop_higlight_image":width=91;height=69;break;
            }
            // Also bound object overhead for descriptors repeating very small GIFs.
            ThemeAnimation animation=skin.animations.size()<64
                    ?ThemeAnimation.prepare(data,width,height,animationBudget):null;
            if(animation!=null){
                animationBudget-=animation.pixelCost;
                skin.animations.add(animation);
                b=animation.bitmap;
            }else if(width!=b.getWidth()||height!=b.getHeight()){
                b=Bitmap.createScaledBitmap(b,width,height,false);
            }
            b.setDensity(Bitmap.DENSITY_NONE);
            skin.images.put(tag,b);
        }
        if(skin.images.isEmpty()&&skin.colors.isEmpty()&&standby.isEmpty())throw new IOException("No display settings in theme");
        // An explicit desktop color takes precedence over a generic background.
        skin.solidFallback("Background_image","Background",240,320);
        skin.solidFallback("Desktop_image","Desktop",240,320);
        if(!skin.images.containsKey("Desktop_image")&&skin.images.containsKey("Background_image"))
            skin.images.put("Desktop_image",skin.image("Background_image"));
        skin.solidFallback("Home_screen_image","Home_screen",213,235);
        skin.solidFallback("Home_screen_tab_image","Home_screen_tab",203,68);
        skin.solidFallback("Home_screen_tab_selected_image","Home_screen_tab_selected",68,34);
        skin.solidFallback("Home_screen_tab_unselected_image","Home_screen_tab_unselected",48,30);
        skin.solidFallback("Home_screen_highlight_small_image","Home_screen_highlight",176,33);
        skin.solidFallback("Home_screen_highlight_image","Home_screen_highlight",176,58);
        skin.solidFallback("Popup_title_image","Popup",195,36);
        skin.solidFallback("Title_small_image","Title",240,36);
        skin.solidFallback("Input_image","Input",240,266);
        skin.solidFallback("Input_small_image","Input",240,226);
        skin.solidFallback("Softkey_image","Softkey",240,30);
        skin.solidFallback("Statusbar_image","Statusbar",240,28);
        skin.solidFallback("Highlight_small_image","Highlight",231,33);
        skin.solidFallback("Highlight_image","Highlight",231,58);
        skin.solidFallback("Popup_image","Popup",214,234);
        skin.solidFallback("Popup_highlight_image","Popup_highlight",203,33);
        skin.solidFallback("Morelist_highlight_image","Morelist_highlight",203,33);
        skin.solidFallback("Tab_image","Tab",240,68);
        skin.solidFallback("Tab_selected_image","Tab_selected",69,39);
        skin.solidFallback("Tab_unselected_image","Tab_unselected",48,33);
        return skin;
    }
    private void solidFallback(String image,String key,int w,int h){
        if(!images.containsKey(image)&&colors.containsKey(key)){
            Bitmap bitmap=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
            bitmap.setDensity(Bitmap.DENSITY_NONE);bitmap.eraseColor(colors.get(key));images.put(image,bitmap);
        }
    }
}
