package dev.k770.nativeui.videodj;

import android.app.Activity;
import android.graphics.*;
import android.os.*;
import android.view.*;
import dev.k770.nativeui.*;
import java.io.*;
import java.util.concurrent.*;

/** Explicit silent preview; starts paused, stops on background, never records or opens audio. */
public final class VideoDjPreviewActivity extends Activity {
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final HeldBackKey back=new HeldBackKey(this::finish,this::finish);
    private VideoDjTimeline timeline;
    private VideoDjRenderer renderer;
    private SonyUi ui;
    private View view;
    private Bitmap frame;
    private int position,generation;
    private boolean playing,decoding,closed;
    private String error="";
    @Override public void onCreate(Bundle state){
        super.onCreate(state);immersive();
        view=new View(this){final Paint pixels=new Paint(Paint.FILTER_BITMAP_FLAG);@Override protected void onDraw(Canvas canvas){
            canvas.drawColor(Color.BLACK);if(ui==null)return;float scale=Math.min(getWidth()/240f,getHeight()/320f);int save=canvas.save();canvas.translate((getWidth()-240*scale)/2,(getHeight()-320*scale)/2);canvas.scale(scale,scale);
            try{canvas.drawBitmap(ui.artwork.icon(62283),0,0,pixels);if(frame!=null)canvas.drawBitmap(frame,null,new Rect(6,6,234,192),pixels);ui.text(canvas,VideoDjTimeline.time(position)+" / "+VideoDjTimeline.time(timeline.frames()),6,217,20,Color.WHITE);if(!error.isEmpty()){for(int i=0;i<ui.wrap(error,18,224).size()&&i<3;i++)ui.text(canvas,ui.wrap(error,18,224).get(i),6,240+i*20,18,Color.WHITE);}ui.softkeys(canvas,playing?"Pause":"Play","Back");}catch(IOException failure){error=failure.getMessage();}canvas.restoreToCount(save);
        }@Override public boolean onTouchEvent(MotionEvent event){if(event.getAction()==MotionEvent.ACTION_UP){float scale=Math.min(getWidth()/240f,getHeight()/320f),x=(event.getX()-(getWidth()-240*scale)/2)/scale,y=(event.getY()-(getHeight()-320*scale)/2)/scale;if(y>=290&&x>=160)finish();else toggle();}return true;}};
        setContentView(view);byte[] bytes=getIntent().getByteArrayExtra("project");
        try{timeline=VideoDjProjectCodec.decode(bytes);if(timeline.size()==0)throw new IOException("Empty preview");if(state!=null)position=Math.max(0,Math.min(timeline.frames()-1,state.getInt("frame")));}
        catch(IOException failure){finish();return;}
        worker.execute(()->{try{
            NativeArtwork artwork=new NativeArtwork(getApplicationContext());NativeChrome chrome=new NativeChrome(getApplicationContext(),artwork);renderer=new VideoDjRenderer(new VideoDjStore(getApplicationContext()),artwork.bold);
            main.post(()->{if(closed)return;ui=new SonyUi(this,artwork,chrome,view::invalidate,this::finish,(id,args)->{});requestFrame();});
        }catch(IOException|RuntimeException failure){main.post(()->{if(!closed)finish();});}});
    }
    private void immersive(){getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);}
    private void toggle(){if(closed||ui==null||!error.isEmpty())return;playing=!playing;if(playing&&position>=timeline.frames()-1){position=0;requestFrame();}main.removeCallbacks(tick);if(playing)main.post(tick);view.invalidate();}
    private final Runnable tick=new Runnable(){@Override public void run(){if(closed||!playing)return;if(!decoding){if(position<timeline.frames()-1){position++;requestFrame();}else playing=false;}if(playing)main.postDelayed(this,1000/VideoDjTimeline.FPS);view.invalidate();}};
    private void requestFrame(){
        if(decoding||closed||ui==null)return;decoding=true;int target=position,version=generation;
        worker.execute(()->{try{Bitmap result=renderer.frame(timeline,target).copy(Bitmap.Config.ARGB_8888,false);main.post(()->{decoding=false;if(closed||version!=generation){result.recycle();return;}if(frame!=null)frame.recycle();frame=result;view.invalidate();});}
            catch(IOException|RuntimeException failure){main.post(()->{decoding=false;if(closed||version!=generation)return;playing=false;main.removeCallbacks(tick);error="Preview failed: "+failure.getMessage();view.invalidate();});}});
    }
    @Override public boolean dispatchKeyEvent(KeyEvent event){
        if(back.dispatch(event))return true;int key=event.getKeyCode();
        if(key==KeyEvent.KEYCODE_ESCAPE||key==KeyEvent.KEYCODE_SOFT_RIGHT){if(event.getAction()==KeyEvent.ACTION_UP)finish();return true;}
        if(key==KeyEvent.KEYCODE_DPAD_CENTER||key==KeyEvent.KEYCODE_ENTER||key==KeyEvent.KEYCODE_MENU||key==KeyEvent.KEYCODE_SOFT_LEFT||key==KeyEvent.KEYCODE_SPACE){if(event.getAction()==KeyEvent.ACTION_UP)toggle();return true;}
        if(key==KeyEvent.KEYCODE_DPAD_LEFT||key==KeyEvent.KEYCODE_DPAD_RIGHT){if(event.getAction()==KeyEvent.ACTION_UP&&ui!=null&&!decoding){playing=false;position=Math.max(0,Math.min(timeline.frames()-1,position+(key==KeyEvent.KEYCODE_DPAD_RIGHT?15:-15)));requestFrame();}return true;}
        return super.dispatchKeyEvent(event);
    }
    @Override protected void onPause(){back.cancel();playing=false;main.removeCallbacks(tick);super.onPause();}
    @Override protected void onResume(){super.onResume();immersive();}
    @Override public void onWindowFocusChanged(boolean focused){super.onWindowFocusChanged(focused);if(!focused){back.cancel();playing=false;main.removeCallbacks(tick);}}
    @Override protected void onSaveInstanceState(Bundle state){state.putInt("frame",position);super.onSaveInstanceState(state);}
    @Override protected void onDestroy(){closed=true;generation++;back.cancel();main.removeCallbacks(tick);if(frame!=null)frame.recycle();frame=null;worker.execute(()->{if(renderer!=null)renderer.close();});worker.shutdown();super.onDestroy();}
}
