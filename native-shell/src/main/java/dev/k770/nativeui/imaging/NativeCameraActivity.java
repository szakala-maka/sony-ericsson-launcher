package dev.k770.nativeui.imaging;

import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.util.Size;
import android.view.*;
import dev.k770.nativeui.media.SonyVideoActivity;
import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Sony finder and review with a Camera2 texture underneath the LCD overlay. */
public final class NativeCameraActivity extends ImagingActivity implements CameraPanel.Host,TextureView.SurfaceTextureListener {
    private static final int ACCESS=71;
    private final ExecutorService previews=Executors.newSingleThreadExecutor();
    private final Handler main=new Handler(Looper.getMainLooper());
    private final Runnable tick=()->advance();
    private CameraSession camera;
    private CameraPanel panel;
    private TextureView texture;
    private boolean resumed;
    private void advance(){panel.tick(SystemClock.elapsedRealtime());}

    @Override public void onCreate(Bundle state){
        super.onCreate(state);if(ui==null)return;
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        boolean mms=getIntent().getBooleanExtra("mms-photo",false);
        viewport.set(0,28,240,290);
        panel=new CameraPanel(ui,this,getSharedPreferences("camera",MODE_PRIVATE),mms);
        texture=new TextureView(this);
        camera=new CameraSession(this,texture,panel);
        texture.setSurfaceTextureListener(this);setEngine(texture);
        if(state!=null&&state.getString("review")!=null)
            panel.restore(Uri.parse(state.getString("review")),state.getBoolean("movie"));
    }
    @Override protected void onSaveInstanceState(Bundle state){
        super.onSaveInstanceState(state);
        if(panel!=null&&panel.result()!=null){
            state.putString("review",panel.result().toString());state.putBoolean("movie",panel.video());
        }
    }
    @Override protected void onResume(){
        super.onResume();resumed=true;
        if(texture!=null&&texture.isAvailable())panel.resume();
    }
    @Override protected void onPause(){
        resumed=false;main.removeCallbacks(tick);
        if(panel!=null)panel.pause();
        super.onPause();
    }
    @Override protected void onDestroy(){
        if(camera!=null)camera.close();
        previews.shutdownNow();super.onDestroy();
    }
    @Override public void onSurfaceTextureAvailable(SurfaceTexture surface,int w,int h){if(resumed)panel.resume();}
    @Override public void onSurfaceTextureSizeChanged(SurfaceTexture surface,int w,int h){camera.transform();}
    @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture surface){
        main.removeCallbacks(tick);panel.pause();return true;
    }
    @Override public void onSurfaceTextureUpdated(SurfaceTexture surface){}
    @Override public boolean allowed(String permission){return checkSelfPermission(permission)==PackageManager.PERMISSION_GRANTED;}
    @Override public void request(String permission){requestPermissions(new String[]{permission},ACCESS);}
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] grants){
        super.onRequestPermissionsResult(code,permissions,grants);
        if(code==ACCESS&&panel!=null)panel.permissionResult();
    }
    @Override public void open(CameraConfig config){camera.open(config);}
    @Override public void close(){camera.close();}
    @Override public void update(CameraConfig config){camera.update(config);}
    @Override public void focus(){camera.focus();}
    @Override public void capture(){camera.capture();}
    @Override public void startVideo(){camera.startVideo();}
    @Override public void stopVideo(){camera.stopVideo();}
    @Override public void exit(){finish();}
    @Override public void invalidate(){
        showEngine=panel.live();refresh();
        main.removeCallbacks(tick);
        if(resumed&&panel.ticking())main.postDelayed(tick,160);
    }
    @Override void drawLcd(Canvas c)throws IOException{panel.draw(c);}
    @Override boolean key(int key,int unicode,int repeat){return panel!=null&&panel.key(key,unicode,repeat);}
    @Override boolean extraKey(KeyEvent event){
        int code=event.getKeyCode();
        if(code!=KeyEvent.KEYCODE_VOLUME_UP&&code!=KeyEvent.KEYCODE_VOLUME_DOWN&&code!=KeyEvent.KEYCODE_FOCUS)return false;
        if(panel==null||!panel.live())return false;
        if(event.getAction()==KeyEvent.ACTION_DOWN&&!event.isCanceled())
            key(0,code==KeyEvent.KEYCODE_FOCUS?'4':code==KeyEvent.KEYCODE_VOLUME_UP?'9':'7',event.getRepeatCount());
        return true;
    }
    @Override public boolean action(CameraOption option,Uri uri,boolean video){
        try{
            switch(option){
                case USE:
                    if(video||!getIntent().getBooleanExtra("mms-photo",false))return false;
                    setResult(RESULT_OK,new Intent().setData(uri));finish();break;
                case EDIT:startActivity(new Intent(this,NativePhotoActivity.class).putExtra("uri",uri.toString()));break;
                case PLAY:startActivity(new Intent(this,SonyVideoActivity.class).setData(uri).putExtra("title",label("Video")));break;
                case SEND:
                    Intent send=new Intent(Intent.ACTION_SEND).setType(video?"video/mp4":"image/jpeg")
                            .putExtra(Intent.EXTRA_STREAM,uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    startActivity(Intent.createChooser(send,label("Send")));break;
                case ALBUM:
                    try{startActivity(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN,Intent.CATEGORY_APP_GALLERY));}
                    catch(android.content.ActivityNotFoundException missing){
                        startActivity(new Intent(Intent.ACTION_VIEW,video?MediaStore.Video.Media.EXTERNAL_CONTENT_URI:
                                MediaStore.Images.Media.EXTERNAL_CONTENT_URI));
                    }
                    break;
                default:return false;
            }
            return true;
        }catch(RuntimeException unavailable){return false;}
    }
    @Override public void review(Uri uri,boolean video){
        previews.execute(()->{
            Bitmap result=thumbnail(uri,video);
            main.post(()->{if(!isDestroyed()&&!isFinishing())panel.preview(uri,result);});
        });
    }
    private Bitmap thumbnail(Uri uri,boolean video){
        try{
            if(Build.VERSION.SDK_INT>=29)return getContentResolver().loadThumbnail(uri,new Size(480,454),null);
            if(video){
                MediaMetadataRetriever reader=new MediaMetadataRetriever();
                try{
                    reader.setDataSource(this,uri);
                    return reader.getFrameAtTime(0,MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
                }finally{reader.release();}
            }
            BitmapFactory.Options options=new BitmapFactory.Options();
            options.inSampleSize=2;
            try(InputStream input=getContentResolver().openInputStream(uri)){
                return BitmapFactory.decodeStream(input,null,options);
            }
        }catch(IOException|RuntimeException unavailable){return null;}
    }
}
