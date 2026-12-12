package dev.k770.nativeui.jme.midp.lcdui;
import android.graphics.*;
import java.io.*;
import dev.k770.nativeui.jme.JmeRuntime;
public final class Image {
    public final Bitmap bitmap;
    private final boolean mutable;
    public Image(Bitmap b, boolean m){if(b==null)throw new IllegalArgumentException("Invalid image");bitmap=b;mutable=m;}
    public static Image createImage(int w,int h){Bitmap b=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888); b.eraseColor(-1); return new Image(b,true);}
    public static Image createImage(String path)throws IOException{try(InputStream in=JmeRuntime.current.resource(path)){return createImage(in);}}
    public static Image createImage(InputStream in)throws IOException{Bitmap b=BitmapFactory.decodeStream(in);if(b==null)throw new IOException("Unsupported image");return new Image(b,false);}
    public static Image createImage(byte[] b,int o,int n){return new Image(BitmapFactory.decodeByteArray(b,o,n),false);}
    public static Image createImage(Image src){return new Image(src.bitmap.copy(Bitmap.Config.ARGB_8888,false),false);}
    public static Image createRGBImage(int[] pixels,int w,int h,boolean alpha){
        if(!alpha){pixels=pixels.clone();for(int i=0;i<pixels.length;i++)pixels[i]|=0xff000000;}
        return new Image(Bitmap.createBitmap(pixels,w,h,Bitmap.Config.ARGB_8888),false);
    }
    public int getWidth(){return bitmap.getWidth();} public int getHeight(){return bitmap.getHeight();}
    public boolean isMutable(){return mutable;}
    public Graphics getGraphics(){if(!mutable)throw new IllegalStateException("Immutable image");return new Graphics(bitmap);}
    public void getRGB(int[] a,int o,int scan,int x,int y,int w,int h){bitmap.getPixels(a,o,scan,x,y,w,h);}
}
