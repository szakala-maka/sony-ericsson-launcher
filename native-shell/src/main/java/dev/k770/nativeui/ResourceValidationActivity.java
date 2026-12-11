package dev.k770.nativeui;

import android.app.Activity;
import android.os.Bundle;
import android.view.View;
import java.io.*;
import java.util.Collections;

/** Test-only native resource stage, not a purported complete Sony launcher. */
public final class ResourceValidationActivity extends Activity {
    public OriginalCanvasView originalCanvas;
    public OriginalTheme originalTheme;
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        try(InputStream theme=getAssets().open("sony/fs/tpa/user/theme/Clarity.thm")){
            originalTheme=OriginalTheme.read(theme);
            OriginalCanvasView.ImageLayer original=new OriginalCanvasView.ImageLayer(originalTheme.image("Standby_image"),
                    "/tpa/user/theme/Clarity.thm:Theme.xml/Standby_image",0,0);
            originalCanvas=new OriginalCanvasView(this);
            originalCanvas.setScene(originalTheme.rgb("Background"),Collections.singletonList(original));
            setContentView(originalCanvas);
        }catch(IOException failure){throw new IllegalStateException("Original K770 resource stage failed",failure);}
    }
}
