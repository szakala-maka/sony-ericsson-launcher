package dev.k770.nativeui;
import android.graphics.*;
class NativeArtwork {
 public Object regular=new Object();
 public OriginalMenu.OriginalResources resources=new OriginalMenu.OriginalResources(){
  public OriginalMenu.ResourceData findText(String s){return new OriginalMenu.ResourceData(new byte[]{1},"HOST TEST DOUBLE",s);}
  public OriginalMenu.ResourceData findIcon(String s,String i,String p){throw new UnsupportedOperationException();}
 };
 public int color(String s){return 0;}
 public Bitmap icon(String s){boolean inactive=s.contains("INACTIVE");return new Bitmap(s,inactive?44:65,inactive?29:35);}
 public Bitmap themeImage(String s){
  if(s.equals("Tab_selected_image"))return new Bitmap(s,69,39);
  if(s.equals("Tab_unselected_image"))return new Bitmap(s,48,33);
  return new Bitmap(s,240,71);
 }
}
class NativeChrome {
 public static final int SOFTKEY_TOP=290;
 public void drawTitle(Canvas c,String s){} public void drawSoftkeys(Canvas c,String a,String b,String d){}
 public String text(String s){return s;}
}