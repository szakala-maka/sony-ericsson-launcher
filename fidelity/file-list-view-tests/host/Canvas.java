package android.graphics;

import java.util.ArrayList;
import java.util.List;

public final class Canvas {
    public final List<String> events=new ArrayList<>();
    public int depth;
    public int save(){return ++depth;}
    public void restoreToCount(int count){assert depth==count;depth--;}
    public void clipRect(int x,int y,int r,int b){
        assert x<r&&y<b&&b<=290;
        events.add("clip "+x+" "+y+" "+r+" "+b);
    }
    public void drawRect(int x,int y,int r,int b,Paint paint){
        assert x<r&&y<b&&b<=290;
        events.add("rect "+x+" "+y+" "+r+" "+b);
    }
    public void drawBitmap(Bitmap image,int x,int y,Paint paint){events.add(image.name+" "+x+" "+y);}
    public void drawBitmap(Bitmap image,Rect source,Rect dest,Paint paint){
        assert source==null;
        events.add(image.name+" "+dest.left+" "+dest.top+" "+dest.right+" "+dest.bottom);
    }
}
