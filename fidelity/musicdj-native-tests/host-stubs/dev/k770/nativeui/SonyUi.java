package dev.k770.nativeui;
import android.app.Activity;
import android.graphics.*;
import java.io.IOException;
import java.util.*;
/** Interface-compatible host spy; no claim of Android rendering qualification. */
public final class SonyUi {
 public final Activity activity;public final Art artwork=new Art();public int exits,redraws;public String left="",right="",body="";public List<String> rows=new ArrayList<>();
 public SonyUi(Activity activity){this.activity=activity;}
 public static final class Art {public Bitmap icon(int id)throws IOException{return null;}public Bitmap themeImage(String name)throws IOException{return null;}public int color(String name){return 0;}}
 public void invalidate(){redraws++;}public void exit(){exits++;}public String text(String s)throws IOException{return s;}public String label(String s)throws IOException{return "MusicDJ™";}
 public void title(Canvas c,String title){}public void text(Canvas c,String s,float x,float y,int size,int color){}public void centered(Canvas c,String s,float y,int size,int color){}
 public void softkeys(Canvas c,String left,String right){this.left=left;this.right=right;}
 public void editor(Canvas c,String title,SonyEditor e,String left,String right){softkeys(c,left,right);}
 public void emailFieldEditor(Canvas c,String label,SonyEditor e,String left,String right,boolean secret){softkeys(c,left,right);}
 public void smallEditor(Canvas c,String title,String field,SonyEditor e,String left,String right,int id){softkeys(c,left,right);}
 public void list(Canvas c,String title,List<String> rows,int selected,String left,String right){this.rows=rows;softkeys(c,left,right);}
 public void message(Canvas c,String title,String body,int scroll,String left,String right){this.body=body;softkeys(c,left,right);}
}
