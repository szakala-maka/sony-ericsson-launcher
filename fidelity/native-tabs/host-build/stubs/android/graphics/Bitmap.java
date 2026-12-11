package android.graphics;
public class Bitmap {
 public final String name; private final int w,h;
 public Bitmap(String n,int w,int h){name=n;this.w=w;this.h=h;}
 public int getWidth(){return w;} public int getHeight(){return h;}
}