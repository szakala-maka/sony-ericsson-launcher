package dev.k770.nativeui.display;

import android.graphics.*;
import android.media.ExifInterface;
import dev.k770.nativeui.OriginalGif;
import dev.k770.nativeui.swf.StandbyMovie;
import java.io.*;

/** Prepared wallpaper. The caller owns animation time and a single drawing thread. */
public final class WallpaperArt {
    private final Bitmap image;
    private final OriginalGif gif;
    private final StandbyMovie movie;
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final RectF target;
    private final int[] pixels;
    private int index = -1;

    private WallpaperArt(Bitmap image, OriginalGif gif, StandbyMovie movie) {
        this.image=image;
        this.gif=gif;
        this.movie=movie;
        pixels=gif==null?null:new int[gif.width*gif.height];
        target=image==null?null:cover(image.getWidth(),image.getHeight(),240,320);
    }
    static RectF cover(int sw, int sh, int width, int height) {
        float s=Math.max(width/(float)sw,height/(float)sh);
        float x=(width-sw*s)/2, y=(height-sh*s)/2;
        return new RectF(x,y,width-x,height-y);
    }
    public static WallpaperArt solid(int color) {
        Bitmap b=Bitmap.createBitmap(1,1,Bitmap.Config.ARGB_8888);
        b.eraseColor(color);
        return new WallpaperArt(b,null,null);
    }
    static WallpaperArt decode(byte[] bytes) throws IOException {
        if(bytes.length<4)throw new IOException("Empty picture");
        if(bytes[0]=='F'&&bytes[1]=='W'&&bytes[2]=='S')
            return new WallpaperArt(null,null,StandbyMovie.decode(bytes));
        if(bytes[0]=='G'&&bytes[1]=='I'&&bytes[2]=='F'){
            OriginalGif gif=OriginalGif.decode(bytes,5*1024*1024);
            return new WallpaperArt(Bitmap.createBitmap(gif.width,gif.height,Bitmap.Config.ARGB_8888),gif,null);
        }
        Bitmap b=bitmap(bytes,2048);
        if((bytes[0]&255)==255 && (bytes[1]&255)==216){
            int orientation=new ExifInterface(new ByteArrayInputStream(bytes))
                    .getAttributeInt(ExifInterface.TAG_ORIENTATION,ExifInterface.ORIENTATION_NORMAL);
            Matrix m=new Matrix();
            switch(orientation){
                case 2:m.setScale(-1,1);break;
                case 3:m.setRotate(180);break;
                case 4:m.setScale(1,-1);break;
                case 5:m.setRotate(90);m.postScale(-1,1);break;
                case 6:m.setRotate(90);break;
                case 7:m.setRotate(270);m.postScale(-1,1);break;
                case 8:m.setRotate(270);break;
            }
            if(!m.isIdentity())b=Bitmap.createBitmap(b,0,0,b.getWidth(),b.getHeight(),m,true);
        }
        return new WallpaperArt(b,null,null);
    }
    static Bitmap bitmap(byte[] data,int limit)throws IOException{
        BitmapFactory.Options options=new BitmapFactory.Options();
        options.inJustDecodeBounds=true;
        BitmapFactory.decodeByteArray(data,0,data.length,options);
        if(options.outWidth<1||options.outHeight<1||(long)options.outWidth*options.outHeight>100_000_000L)
            throw new IOException("Unsupported or oversized picture");
        options.inJustDecodeBounds=false;
        options.inSampleSize=1;
        while(Math.max(options.outWidth,options.outHeight)>limit*options.inSampleSize)options.inSampleSize*=2;
        Bitmap b=BitmapFactory.decodeByteArray(data,0,data.length,options);
        if(b==null)throw new IOException("Cannot decode picture");
        b.setDensity(Bitmap.DENSITY_NONE);
        return b;
    }
    public boolean animated(){return movie!=null || gif!=null&&gif.frameCount()>1;}
    public void draw(Canvas c,long elapsed){
        c.drawColor(Color.BLACK);
        if(movie!=null){movie.draw(c,elapsed);return;}
        if(gif!=null){
            int next=gif.frameIndex(elapsed,50);
            if(next!=index){
                gif.copyArgb(next,pixels);
                image.setPixels(pixels,0,gif.width,0,0,gif.width,gif.height);
                index=next;
            }
        }
        c.drawBitmap(image,null,target,paint);
    }
    Bitmap systemFrame(){
        if(image!=null&&gif==null&&image.getWidth()>1){
            if(!image.hasAlpha())return image;
            Bitmap opaque=Bitmap.createBitmap(image.getWidth(),image.getHeight(),Bitmap.Config.ARGB_8888);
            Canvas target=new Canvas(opaque);target.drawColor(Color.BLACK);target.drawBitmap(image,0,0,null);
            return opaque;
        }
        Bitmap out=Bitmap.createBitmap(240,320,Bitmap.Config.ARGB_8888);
        draw(new Canvas(out),movie==null?0:1000);
        return out;
    }
}
