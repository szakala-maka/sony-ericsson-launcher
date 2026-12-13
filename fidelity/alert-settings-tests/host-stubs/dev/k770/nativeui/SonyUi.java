package dev.k770.nativeui;

import android.graphics.Canvas;
import java.util.*;

public final class SonyUi {
    public final NativeLauncherActivity host=new NativeLauncherActivity();
    public final android.content.Context activity=host;
    public final Artwork artwork=new Artwork();
    public int exits,selected;
    public String title,left,right,body;
    public String[] labels;
    public int[] icons;
    public void exit(){exits++;}
    public void invalidate(){}
    public void choiceRows(Canvas c,String heading,String[] names,int[] images,int current,int disabled,
                           String l,String r,String footer){
        if(names.length!=images.length||current<0||current>=names.length)throw new AssertionError("Bad list");
        title=heading;labels=names;icons=images;selected=current;left=l;right=r;body=footer;
    }
    public void message(Canvas c,String heading,String text,int scroll,String l,String r){
        title=heading;body=text;left=l;right=r;
    }
    public void centered(Canvas c,String text,float y,int size,int color){body+=" "+text;}
    public List<String> wrap(String text,int size,int width){return Arrays.asList(text.split("\n"));}
    public static final class Artwork {
        public int color(String key){
            if(!"Text".equals(key))throw new AssertionError(key);
            return 0;
        }
    }
}
