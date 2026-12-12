package dev.k770.nativeui.display;

import android.content.SharedPreferences;
import android.graphics.*;
import android.os.*;
import android.service.wallpaper.WallpaperService;
import android.view.SurfaceHolder;
import java.io.IOException;
import java.util.concurrent.*;

/** Optional Android live wallpaper, enabled through the system's confirmation screen. */
public final class SonyWallpaperService extends WallpaperService {
    @Override public Engine onCreateEngine(){return new Live();}
    private final class Live extends Engine implements SharedPreferences.OnSharedPreferenceChangeListener {
        private final Handler ui=new Handler(Looper.getMainLooper());
        private final ThemeStore store=new ThemeStore(SonyWallpaperService.this);
        private final ExecutorService worker=Executors.newSingleThreadExecutor();
        private final Paint paint=new Paint(Paint.FILTER_BITMAP_FLAG);
        private final Bitmap lcd=Bitmap.createBitmap(240,320,Bitmap.Config.ARGB_8888);
        private final Canvas buffer=new Canvas(lcd);
        private final Runnable tick=this::draw;
        private WallpaperArt art;
        private long start;
        private int generation;
        private boolean visible,surface,closed;
        @Override public void onCreate(SurfaceHolder holder){
            super.onCreate(holder);
            store.prefs.registerOnSharedPreferenceChangeListener(this);
            reload();
        }
        @Override public void onSharedPreferenceChanged(SharedPreferences prefs,String key){
            if(!closed&&"revision".equals(key))reload();
        }
        private void reload(){
            int request=++generation;
            worker.execute(()->{
                try{
                    WallpaperArt next=store.currentWallpaper();
                    ui.post(()->{if(!closed&&generation==request){art=next;start=SystemClock.uptimeMillis();draw();}});
                }catch(IOException|RuntimeException e){android.util.Log.w("K770Wallpaper","Cannot load wallpaper",e);}
            });
        }
        @Override public void onVisibilityChanged(boolean v){visible=v;draw();}
        @Override public void onSurfaceChanged(SurfaceHolder h,int format,int w,int height){
            super.onSurfaceChanged(h,format,w,height);surface=true;draw();
        }
        @Override public void onSurfaceDestroyed(SurfaceHolder h){
            surface=false;ui.removeCallbacks(tick);super.onSurfaceDestroyed(h);
        }
        private void draw(){
            ui.removeCallbacks(tick);
            if(!visible||!surface||closed||art==null)return;
            SurfaceHolder holder=getSurfaceHolder();
            Canvas c=null;
            try{
                c=holder.lockCanvas();
                if(c!=null){
                    art.draw(buffer,SystemClock.uptimeMillis()-start);
                    c.drawBitmap(lcd,null,WallpaperArt.cover(240,320,c.getWidth(),c.getHeight()),paint);
                }
            }finally{if(c!=null)holder.unlockCanvasAndPost(c);}
            if(art.animated())ui.postDelayed(tick,50);
        }
        @Override public void onDestroy(){
            closed=true;ui.removeCallbacks(tick);worker.shutdownNow();
            store.prefs.unregisterOnSharedPreferenceChangeListener(this);
            super.onDestroy();
        }
    }
}
