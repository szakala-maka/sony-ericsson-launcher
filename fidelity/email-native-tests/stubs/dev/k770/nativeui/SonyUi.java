package dev.k770.nativeui;
import android.graphics.Canvas;
import java.io.IOException;
import java.util.*;
/** Records controller draw requests only. No pixels, assets, fonts, or Android UI. */
public final class SonyUi {
    public final Object activity=new Object();
    public final Artwork artwork=new Artwork();
    public static final class Artwork {public int color(String name){return 0;}}
    public String method="",title="",left="",right="",body="";
    public List<String> rows=Collections.emptyList(),values=Collections.emptyList();
    public int invalidations,exits;
    public String text(String value)throws IOException{return value;}
    public void invalidate(){invalidations++;}
    public void exit(){exits++;}
    private void record(String m,String t,String l,String r){method=m;title=t;left=l;right=r;}
    public void list(Canvas c,String t,List<String> rows,int selected,String l,String r){record("list",t,l,r);this.rows=new ArrayList<>(rows);}
    public List<Boolean> unread;
    public void emailFolder(Canvas c,String title,List<String> subjects,List<String> people,List<Boolean> flags,int selected,String l,String r){
        record("folder",title,l,r);rows=subjects;values=people;unread=flags;
    }
    public void settingsPairs(Canvas c,String t,List<String> rows,List<String> values,int selected,String l,String r){record("pairs",t,l,r);this.rows=new ArrayList<>(rows);this.values=new ArrayList<>(values);}
    public void popup(Canvas c,String t,List<String> rows,int selected,Object icons,String l,String r){record("popup",t,l,r);this.rows=new ArrayList<>(rows);}
    public void emailFieldEditor(Canvas c,String t,SonyEditor e,String l,String r,boolean secret){record("field",t,l,r);body=secret?"********":e.text;}
    public void messageEditor(Canvas c,SonyEditor e,String l,String r){record("editor","",l,r);body=e.text;}
    public void messageMore(Canvas c,List<String> rows,int selected,String l,String r){record("more","",l,r);this.rows=new ArrayList<>(rows);}
    public void symbolPalette(Canvas c,int selected,String l,String r){record("symbols","",l,r);}
    public void messageExit(Canvas c,int selected,String l,String r){record("exit","",l,r);}
    public void message(Canvas c,String t,String body,int scroll,String l,String r){record("message",t,l,r);this.body=body;}
    public void title(Canvas c,String t){title=t;}
    public void text(Canvas c,String t,int x,int y,int size,int color){body=t;}
    public void softkeys(Canvas c,String l,String r){left=l;right=r;}
}
