package dev.k770.nativeui.imaging;

import android.content.Intent;
import android.graphics.Canvas;
import android.os.Bundle;
import dev.k770.nativeui.*;
import java.io.IOException;

/** Routes original application identities exclusively into Sony native shells. */
public final class SonyImagingApp implements SonyApp {
    private final SonyUi ui;
    private String entry="Camera",notice="";
    public SonyImagingApp(SonyUi ui){this.ui=ui;}
    @Override public String appId(){return "imaging";}
    @Override public boolean open(String id,Bundle args){
        if(!("Camera".equals(id)||"InternetServices".equals(id)||"PlayNow".equals(id)||"RSS_Reader".equals(id)||"PhotoDJ".equals(id)||"PictureEditor".equals(id)||"MusicRecognition".equals(id)||"TrackID".equals(id)))return false;
        entry=id;launch(args);return true;
    }
    private void launch(Bundle args){
        Class<?> target="Camera".equals(entry)?NativeCameraActivity.class:("PhotoDJ".equals(entry)||"PictureEditor".equals(entry))?NativePhotoActivity.class:NativeBrowserActivity.class;
        Intent intent=new Intent(ui.activity,target);intent.putExtra("entry",entry);
        if(args!=null&&args.getString("uri")!=null)intent.putExtra("uri",args.getString("uri"));
        try{ui.activity.startActivity(intent);notice="Press Open to return to the application.";}catch(RuntimeException unavailable){notice="Application unavailable.";}
        ui.invalidate();
    }
    @Override public void draw(Canvas canvas)throws IOException{ui.background(canvas);ui.message(canvas,entry,notice,0,ui.text("Open"),ui.text("Back"));}
    @Override public boolean key(int key,int unicode,int repeat){if(key==BACK||key==RSK||key==END){ui.exit();return true;}if(key==SELECT||key==LSK){launch(null);return true;}return false;}
    @Override public Bundle save(){Bundle b=new Bundle();b.putString("entry",entry);return b;}
    @Override public void restore(Bundle state){if(state!=null)entry=state.getString("entry","Camera");}
}
