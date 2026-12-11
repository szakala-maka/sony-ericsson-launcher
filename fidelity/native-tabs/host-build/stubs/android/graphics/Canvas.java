package android.graphics;
public class Canvas {
 public final java.util.List<String> calls=new java.util.ArrayList<String>();
 public int save(){return 1;} public void restoreToCount(int n){}
 public void clipRect(int a,int b,int c,int d){} public void translate(float x,float y){}
 public void drawBitmap(Bitmap b,float x,float y,Paint p){calls.add(b.name+"@"+(int)x+","+(int)y);}
 public void drawBitmap(Bitmap b,Rect s,Rect d,Paint p){}
 public void drawText(String s,float x,float y,Paint p){}
 public void drawRect(float a,float b,float c,float d,Paint p){}
}