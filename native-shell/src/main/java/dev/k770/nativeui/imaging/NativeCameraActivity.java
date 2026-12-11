package dev.k770.nativeui.imaging;

import android.Manifest;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.hardware.camera2.*;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.media.Image;
import android.media.ImageReader;
import android.os.*;
import android.util.Size;
import android.view.*;
import dev.k770.nativeui.SonyApp;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.*;

/** Camera2 photo engine inside original 240x320 Sony chrome; no capture Intent. */
public final class NativeCameraActivity extends ImagingActivity {
    private static final int CAMERA_PERMISSION=7790,WRITE_PERMISSION=7791;
    private TextureView texture;
    private HandlerThread worker;
    private Handler cameraHandler;
    private CameraDevice camera;
    private CameraCaptureSession session;
    private ImageReader jpeg;
    private Surface previewSurface;
    private CaptureRequest.Builder preview;
    private CameraCharacteristics characteristics;
    private boolean resumed,opening,busy;
    private volatile int generation;
    private float zoom=1,maxZoom=1;
    private String status="",cameraId;
    private Size previewSize;
    private Rect sensor;
    private final Paint pixels=new Paint();
    @Override public void onCreate(Bundle state){
        super.onCreate(state);if(ui==null)return;texture=new TextureView(this);setEngine(texture);showEngine=false;
        texture.setSurfaceTextureListener(new TextureView.SurfaceTextureListener(){
            @Override public void onSurfaceTextureAvailable(SurfaceTexture surface,int width,int height){openCamera();}
            @Override public void onSurfaceTextureSizeChanged(SurfaceTexture surface,int width,int height){transform();}
            @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture surface){closeCamera();return true;}
            @Override public void onSurfaceTextureUpdated(SurfaceTexture surface){}
        });
    }
    private boolean allowed(String permission){return checkSelfPermission(permission)==PackageManager.PERMISSION_GRANTED;}
    @Override protected void onResume(){super.onResume();resumed=true;worker=new HandlerThread("Sony Camera2");worker.start();cameraHandler=new Handler(worker.getLooper());if(texture!=null&&texture.isAvailable())openCamera();refresh();}
    @Override protected void onPause(){resumed=false;closeCamera();if(worker!=null){worker.quitSafely();worker=null;cameraHandler=null;}super.onPause();}
    private void report(String text){runOnUiThread(()->{status=text;refresh();});}
    private void openCamera(){
        if(!resumed||texture==null||!texture.isAvailable()||camera!=null||opening)return;
        if(checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED){status="Camera permission required";refresh();return;}
        final int token=++generation;
        try{
            CameraManager manager=(CameraManager)getSystemService(CAMERA_SERVICE);cameraId=null;
            for(String id:manager.getCameraIdList()){CameraCharacteristics item=manager.getCameraCharacteristics(id);if(cameraId==null)cameraId=id;if(Integer.valueOf(CameraCharacteristics.LENS_FACING_BACK).equals(item.get(CameraCharacteristics.LENS_FACING))){cameraId=id;break;}}
            if(cameraId==null){report("Camera unavailable");return;}
            characteristics=manager.getCameraCharacteristics(cameraId);sensor=characteristics.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE);
            Float maximum=characteristics.get(CameraCharacteristics.SCALER_AVAILABLE_MAX_DIGITAL_ZOOM);maxZoom=maximum==null?1:Math.min(8,maximum);
            StreamConfigurationMap map=characteristics.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);if(map==null)throw new IOException("No camera streams");
            Size photo=choose(map.getOutputSizes(ImageFormat.JPEG),1920*1080);previewSize=choose(map.getOutputSizes(SurfaceTexture.class),1280*720);
            jpeg=ImageReader.newInstance(photo.getWidth(),photo.getHeight(),ImageFormat.JPEG,2);
            jpeg.setOnImageAvailableListener(reader->{
                try(Image image=reader.acquireLatestImage()){
                    if(image==null)return;ByteBuffer buffer=image.getPlanes()[0].getBuffer();byte[] bytes=new byte[buffer.remaining()];buffer.get(bytes);
                    ImagingStore.save(this,"DSC_",output->output.write(bytes));report("Saved to Pictures");
                }catch(IOException|RuntimeException failure){report("Photo could not be saved");}
                finally{runOnUiThread(()->{busy=false;refresh();});}
            },cameraHandler);
            opening=true;
            manager.openCamera(cameraId,new CameraDevice.StateCallback(){
                @Override public void onOpened(CameraDevice device){if(token!=generation||!resumed){device.close();return;}camera=device;opening=false;startPreview(token);}
                @Override public void onDisconnected(CameraDevice device){device.close();if(token==generation){camera=null;opening=false;report("Camera disconnected");}}
                @Override public void onError(CameraDevice device,int error){device.close();if(token==generation){camera=null;opening=false;report("Camera unavailable ("+error+")");}}
            },new Handler(getMainLooper()));
        }catch(SecurityException denied){closeCamera();report("Camera permission denied");}
        catch(CameraAccessException|IOException|RuntimeException unavailable){closeCamera();report("Camera unavailable");}
    }
    private static Size choose(Size[] sizes,int maximum)throws IOException{
        if(sizes==null||sizes.length==0)throw new IOException("No camera size");Size selected=null;
        for(Size size:sizes){long area=(long)size.getWidth()*size.getHeight();if(area<=maximum&&(selected==null||area>(long)selected.getWidth()*selected.getHeight()))selected=size;}
        if(selected==null){selected=sizes[0];for(Size size:sizes)if((long)size.getWidth()*size.getHeight()<(long)selected.getWidth()*selected.getHeight())selected=size;}return selected;
    }
    private void startPreview(int token){
        try{
            SurfaceTexture surface=texture.getSurfaceTexture();if(surface==null||camera==null||jpeg==null)return;
            surface.setDefaultBufferSize(previewSize.getWidth(),previewSize.getHeight());previewSurface=new Surface(surface);
            preview=camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);preview.addTarget(previewSurface);setControls(preview);
            camera.createCaptureSession(Arrays.asList(previewSurface,jpeg.getSurface()),new CameraCaptureSession.StateCallback(){
                @Override public void onConfigured(CameraCaptureSession value){if(token!=generation||camera==null){value.close();return;}session=value;try{value.setRepeatingRequest(preview.build(),null,cameraHandler);showEngine=true;status="";transform();refresh();}catch(CameraAccessException|RuntimeException failure){report("Preview unavailable");}}
                @Override public void onConfigureFailed(CameraCaptureSession value){value.close();report("Preview unavailable");}
            },new Handler(getMainLooper()));
        }catch(CameraAccessException|RuntimeException unavailable){report("Preview unavailable");}
    }
    private int rotation(){switch(getWindowManager().getDefaultDisplay().getRotation()){case Surface.ROTATION_90:return 90;case Surface.ROTATION_180:return 180;case Surface.ROTATION_270:return 270;default:return 0;}}
    private int orientation(){Integer angle=characteristics.get(CameraCharacteristics.SENSOR_ORIENTATION);Integer facing=characteristics.get(CameraCharacteristics.LENS_FACING);int device=rotation();return ((angle==null?0:angle)+(Integer.valueOf(CameraCharacteristics.LENS_FACING_FRONT).equals(facing)?device:-device)+360)%360;}
    private void transform(){
        if(texture==null||previewSize==null||characteristics==null)return;int w=texture.getWidth(),h=texture.getHeight();if(w==0||h==0)return;
        int angle=orientation();boolean swap=angle%180!=0;float pw=swap?previewSize.getHeight():previewSize.getWidth(),ph=swap?previewSize.getWidth():previewSize.getHeight();
        Matrix matrix=new Matrix();matrix.setRectToRect(new RectF(0,0,w,h),new RectF(0,0,previewSize.getWidth(),previewSize.getHeight()),Matrix.ScaleToFit.FILL);
        matrix.postTranslate(-previewSize.getWidth()/2f,-previewSize.getHeight()/2f);matrix.postRotate(angle);float scale=Math.max(w/pw,h/ph);matrix.postScale(scale,scale);matrix.postTranslate(w/2f,h/2f);texture.setTransform(matrix);
    }
    private void setControls(CaptureRequest.Builder builder){
        builder.set(CaptureRequest.CONTROL_MODE,CaptureRequest.CONTROL_MODE_AUTO);
        int[] modes=characteristics.get(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES);int mode=CaptureRequest.CONTROL_AF_MODE_OFF;
        if(modes!=null)for(int available:modes){if(available==CaptureRequest.CONTROL_AF_MODE_AUTO)mode=available;if(available==CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE){mode=available;break;}}
        builder.set(CaptureRequest.CONTROL_AF_MODE,mode);
        if(sensor!=null){int width=Math.max(1,(int)(sensor.width()/zoom)),height=Math.max(1,(int)(sensor.height()/zoom));builder.set(CaptureRequest.SCALER_CROP_REGION,new Rect(sensor.centerX()-width/2,sensor.centerY()-height/2,sensor.centerX()+width/2,sensor.centerY()+height/2));}
    }
    private void capture(){
        if(!allowed(Manifest.permission.CAMERA)){requestPermissions(new String[]{Manifest.permission.CAMERA},CAMERA_PERMISSION);return;}
        if(Build.VERSION.SDK_INT<=28&&!allowed(Manifest.permission.WRITE_EXTERNAL_STORAGE)){requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE},WRITE_PERMISSION);return;}
        if(session==null||camera==null||jpeg==null){openCamera();return;}if(busy)return;
        try{busy=true;status="Saving...";CaptureRequest.Builder still=camera.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE);still.addTarget(jpeg.getSurface());setControls(still);still.set(CaptureRequest.JPEG_ORIENTATION,orientation());
            session.capture(still.build(),new CameraCaptureSession.CaptureCallback(){@Override public void onCaptureFailed(CameraCaptureSession value,CaptureRequest request,CaptureFailure failure){busy=false;report("Capture failed");}},cameraHandler);
        }catch(CameraAccessException|RuntimeException failure){busy=false;report("Capture failed");}refresh();
    }
    private void focus(){if(session==null||preview==null)return;try{preview.set(CaptureRequest.CONTROL_AF_TRIGGER,CaptureRequest.CONTROL_AF_TRIGGER_START);session.capture(preview.build(),null,cameraHandler);preview.set(CaptureRequest.CONTROL_AF_TRIGGER,CaptureRequest.CONTROL_AF_TRIGGER_IDLE);session.setRepeatingRequest(preview.build(),null,cameraHandler);status="Focus";}catch(CameraAccessException|RuntimeException failure){status="Focus unavailable";}}
    private void closeCamera(){generation++;opening=false;busy=false;showEngine=false;if(session!=null){session.close();session=null;}if(camera!=null){camera.close();camera=null;}if(jpeg!=null){jpeg.close();jpeg=null;}if(previewSurface!=null){previewSurface.release();previewSurface=null;}preview=null;}
    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] grants){super.onRequestPermissionsResult(request,permissions,grants);if(request==CAMERA_PERMISSION){if(allowed(Manifest.permission.CAMERA))openCamera();else status="Camera permission denied";}else if(request==WRITE_PERMISSION)status=allowed(Manifest.permission.WRITE_EXTERNAL_STORAGE)?"Press Capture to save a photo":"Storage permission denied";refresh();}
    @Override void drawLcd(Canvas c)throws IOException{
        String title=symbol("MENU_CYBERSHOT_TXT","Camera");
        ui.title(c,title);if(!showEngine){ui.message(c,title,status.isEmpty()?"Press Allow to use the camera":status,0,"","");Bitmap icon=ui.artwork.icon("DESKTOP_CAMERA_ICN");c.drawBitmap(icon,(240-icon.getWidth())/2f,180,pixels);}
        if(showEngine){Paint bar=new Paint();bar.setColor(0x99000000);c.drawRect(0,252,240,290,bar);ui.text(c,String.format(Locale.ROOT,"%.1fx  %s",zoom,status),3,269,15,Color.WHITE);ui.text(c,"Up/Down: zoom  Left/Right: focus",3,286,13,Color.WHITE);}
        ui.softkeys(c,label(allowed(Manifest.permission.CAMERA)?"Capture":"Allow"),label("Back"));
    }
    @Override boolean key(int key,int unicode,int repeat){
        if(key==SonyApp.BACK||key==SonyApp.RSK||key==SonyApp.END){finish();return true;}
        if(key==SonyApp.SELECT||key==SonyApp.LSK){if(repeat==0)capture();return true;}
        if(key==SonyApp.LEFT||key==SonyApp.RIGHT){focus();refresh();return true;}
        if(key==SonyApp.UP||key==SonyApp.DOWN){zoom=Math.max(1,Math.min(maxZoom,zoom+(key==SonyApp.UP?.25f:-.25f)));if(session!=null&&preview!=null)try{setControls(preview);session.setRepeatingRequest(preview.build(),null,cameraHandler);}catch(CameraAccessException|RuntimeException failure){status="Zoom unavailable";}refresh();return true;}return false;
    }
    @Override void touch(float x,float y){if(y>63&&y<290){focus();refresh();}}
}
