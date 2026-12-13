package android.graphics;

import java.util.ArrayList;
import java.util.List;

/** Record grid draw calls in LCD coordinates. No text or viewer rasterization. */
public final class Canvas {
    public static final class Image {
        public final Bitmap bitmap;
        public final Rect box;
        Image(Bitmap bitmap,Rect box){this.bitmap=bitmap;this.box=box;}
    }
    public final List<Image> images=new ArrayList<>();
    public final int[][] pixels=new int[320][240];
    public String caption,keys;
    public void drawRect(float l,float t,float r,float b,Paint paint){
        int left=(int)l,top=(int)t,right=(int)Math.ceil(r),bottom=(int)Math.ceil(b);
        for(int y=top;y<bottom;y++)for(int x=left;x<right;x++)
            if(paint.style==Paint.Style.FILL||x==left||y==top||x==right-1||y==bottom-1)
                pixels[y][x]=paint.color;
    }
    public void drawBitmap(Bitmap b,int x,int y,Paint p){
        images.add(new Image(b,new Rect(x,y,x+b.width,y+b.height)));
    }
    public void drawBitmap(Bitmap b,Rect source,Rect dest,Paint p){images.add(new Image(b,dest));}
    public int save(){return 1;}
    public void restoreToCount(int count){}
    public void clipRect(int x,int y,int r,int b){}
    public void drawColor(int color){}
    public void translate(int x,int y){}
    public void rotate(int angle){}
    public void drawText(String label,int x,int y,Paint paint){}
}
