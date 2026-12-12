package dev.k770.nativeui;
import android.app.Activity;import android.graphics.Canvas;import android.os.Bundle;import java.io.IOException;import java.util.*;
/** Signature-only compile seam. Parent builds against the real shared UI. */
public final class SonyUi {
 public void title(Canvas c,String title){}
 public Activity activity;public NativeArtwork artwork;
 public void invalidate(){}public void exit(){}public void open(String id,Bundle b){}
 public String text(String s)throws IOException{return s;}public void background(Canvas c)throws IOException{}
 public void text(Canvas c,String s,float x,float y,int size,int color){}public void centered(Canvas c,String s,float y,int size,int color){}
 public void softkeys(Canvas c,String a,String b){}public void list(Canvas c,String t,List<String> rows,int r,String a,String b)throws IOException{}
 public void message(Canvas c,String t,String s,int r,String a,String b)throws IOException{}public void popup(Canvas c,String t,List<String> rows,int r,int[] icons,String a,String b)throws IOException{}
 public void messageEditor(Canvas c,SonyEditor e,String a,String b)throws IOException{}public void smallEditor(Canvas c,String t,String s,SonyEditor e,String a,String b)throws IOException{}
 public void smallEditor(Canvas c,String t,String s,SonyEditor e,String a,String b,int icon)throws IOException{}public void messageReview(Canvas c,String to,String a,String b)throws IOException{}public void messageExit(Canvas c,int r,String a,String b)throws IOException{}
 public List<String> wrap(String s,int size,int width){return Arrays.asList(s.split("\n",-1));}
}
