package android.graphics;
public final class Bitmap {
    private final int w,h;
    Bitmap(int w,int h){this.w=w;this.h=h;}
    public int getWidth(){return w;}
    public int getHeight(){return h;}
    public static Bitmap createScaledBitmap(Bitmap image,int w,int h,boolean filter){
        assert w>0&&h>0&&w<=54&&h<=54;
        return new Bitmap(w,h);
    }
}
