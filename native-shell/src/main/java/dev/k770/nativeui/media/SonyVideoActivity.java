package dev.k770.nativeui.media;

import android.app.Activity;
import android.graphics.Canvas;
import android.graphics.RectF;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.FrameLayout;
import android.widget.VideoView;
import dev.k770.nativeui.NativeArtwork;
import dev.k770.nativeui.HeldBackKey;
import dev.k770.nativeui.NativeChrome;
import dev.k770.nativeui.SonyApp;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Local video surface; no ACTION_VIEW, external player, MediaController or Android player UI. */
public final class SonyVideoActivity extends Activity {
    private final Handler main=new Handler(Looper.getMainLooper());
    private final HeldBackKey heldBack=new HeldBackKey(()->logicalKey(SonyApp.RSK),()->logicalKey(SonyApp.BACK));
    private final ExecutorService loader=Executors.newSingleThreadExecutor();
    private VideoView video;
    private VideoLayout layout;
    private SonyUi ui;
    private String title="Video player",status="Loading…";
    private boolean prepared,closed,wantPlay,resumed,restored;
    private int savedPosition;
    @Override public void onCreate(Bundle state){
        super.onCreate(state);getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);immersive();
        restored=state!=null;if(state!=null)savedPosition=state.getInt("position");
        String supplied=getIntent().getStringExtra("title");if(supplied!=null)title=supplied;
        // Resource and source loading never block the activity's main thread.
        loader.execute(()->{try{NativeArtwork art=new NativeArtwork(getApplicationContext());NativeChrome chrome=new NativeChrome(getApplicationContext(),art);
                main.post(()->{if(closed||isFinishing()||isDestroyed())return;attach(art,chrome);});
            }catch(IOException|RuntimeException failure){main.post(()->{if(!closed)finish();});}});
    }
    private void immersive(){getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY|View.SYSTEM_UI_FLAG_LAYOUT_STABLE|View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);}
    private void attach(NativeArtwork art,NativeChrome chrome){
        Uri uri=getIntent().getData();if(uri==null||!("content".equals(uri.getScheme())||"file".equals(uri.getScheme()))){finish();return;}
        ui=new SonyUi(this,art,chrome,()->{if(layout!=null)layout.invalidate();},this::finish,(id,args)->{});
        layout=new VideoLayout();video=new VideoView(this);layout.addView(video);setContentView(layout);layout.requestFocus();
        video.setOnPreparedListener(player->{
            prepared=true;status="";if(savedPosition>0)video.seekTo(savedPosition);
            // Opening a selected video is the explicit play action; restoring stays paused.
            if(wantPlay)video.start();layout.invalidate();
        });
        video.setOnCompletionListener(player->{wantPlay=false;status="Finished";layout.invalidate();});
        video.setOnErrorListener((player,what,extra)->{prepared=false;wantPlay=false;status="Cannot play this video ("+what+"/"+extra+")";layout.invalidate();return true;});
        wantPlay=resumed&&!restored;
        video.setVideoURI(uri);main.post(tick);
    }
    private final Runnable tick=new Runnable(){@Override public void run(){if(closed||layout==null)return;layout.invalidate();main.postDelayed(this,500);}};
    private final class VideoLayout extends FrameLayout {
        private final View chrome;
        private final RectF lcd=new RectF();
        VideoLayout(){
            super(SonyVideoActivity.this);setBackgroundColor(android.graphics.Color.BLACK);setWillNotDraw(false);setFocusable(true);setFocusableInTouchMode(true);
            chrome=new View(SonyVideoActivity.this){@Override protected void onDraw(Canvas canvas){drawChrome(canvas);}};
        }
        @Override public void addView(View child){super.addView(child);super.addView(chrome);}
        @Override protected void onMeasure(int widthSpec,int heightSpec){
            int width=MeasureSpec.getSize(widthSpec),height=MeasureSpec.getSize(heightSpec);setMeasuredDimension(width,height);
            float scale=Math.min(width/240f,height/320f);lcd.set((width-240*scale)/2,(height-320*scale)/2,(width+240*scale)/2,(height+320*scale)/2);
            if(video!=null)video.measure(MeasureSpec.makeMeasureSpec((int)lcd.width(),MeasureSpec.AT_MOST),MeasureSpec.makeMeasureSpec((int)(lcd.height()*190/320),MeasureSpec.AT_MOST));
            chrome.measure(MeasureSpec.makeMeasureSpec(width,MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(height,MeasureSpec.EXACTLY));
        }
        @Override protected void onLayout(boolean changed,int l,int t,int r,int b){
            float scale=lcd.width()/240f;
            if(video!=null){int width=video.getMeasuredWidth(),height=video.getMeasuredHeight();int x=(int)(lcd.centerX()-width/2f),y=(int)(lcd.top+66*scale+(190*scale-height)/2);video.layout(x,y,x+width,y+height);}
            chrome.layout(0,0,r-l,b-t);
        }
        @Override protected void onDraw(Canvas canvas){
            super.onDraw(canvas);if(ui==null)return;int save=canvas.save();canvas.translate(lcd.left,lcd.top);canvas.scale(lcd.width()/240,lcd.height()/320);
            try{ui.background(canvas);}catch(IOException failure){status="Original theme unavailable";}canvas.restoreToCount(save);
        }
        private void drawChrome(Canvas canvas){
            if(ui==null)return;int save=canvas.save();canvas.translate(lcd.left,lcd.top);canvas.scale(lcd.width()/240,lcd.height()/320);canvas.clipOutRect(0,64,240,258);
            try{
                ui.background(canvas);ui.chrome.drawStatus(canvas,false,System.currentTimeMillis());ui.title(canvas,title);
                String elapsed=prepared?time(video.getCurrentPosition())+" / "+time(video.getDuration()):status;
                ui.centered(canvas,elapsed,282,17,ui.artwork.color("Text"));ui.softkeys(canvas,prepared&&video.isPlaying()?"Pause":"Play","Back");
            }catch(IOException failure){status="Original theme unavailable";}
            canvas.restoreToCount(save);
            // Unsupported codecs and errors are rendered over the empty surface in the original font.
            if(!status.isEmpty()){
                save=canvas.save();canvas.translate(lcd.left,lcd.top);canvas.scale(lcd.width()/240,lcd.height()/320);
                try{java.util.List<String> lines=ui.wrap(status,19,228);for(int i=0;i<Math.min(lines.size(),5);i++)ui.centered(canvas,lines.get(i),130+i*23,19,ui.artwork.color("Text"));}catch(IOException ignored){}
                canvas.restoreToCount(save);
            }
        }
        @Override public void invalidate(){super.invalidate();if(chrome!=null)chrome.invalidate();}
        @Override public boolean onTouchEvent(android.view.MotionEvent event){
            if(event.getAction()==android.view.MotionEvent.ACTION_UP){float x=(event.getX()-lcd.left)*240/lcd.width(),y=(event.getY()-lcd.top)*320/lcd.height();
                if(y>=290&&x>160)logicalKey(SonyApp.BACK);else logicalKey(SonyApp.SELECT);return true;}return true;
        }
    }
    private void logicalKey(int key){
        if(key==SonyApp.BACK||key==SonyApp.RSK||key==SonyApp.END){finish();return;}
        if(!prepared||video==null)return;
        if(key==SonyApp.SELECT||key==SonyApp.LSK){if(video.isPlaying()){wantPlay=false;video.pause();}else{wantPlay=true;status="";video.start();}}
        else if(key==SonyApp.LEFT||key==SonyApp.RIGHT)video.seekTo(Math.max(0,Math.min(video.getDuration(),video.getCurrentPosition()+(key==SonyApp.RIGHT?5000:-5000))));
        if(layout!=null)layout.invalidate();
    }
    @Override public boolean dispatchKeyEvent(KeyEvent event){
        if(heldBack.dispatch(event))return true;
        int key;
        switch(event.getKeyCode()){
            case KeyEvent.KEYCODE_BACK:case KeyEvent.KEYCODE_ESCAPE:key=SonyApp.BACK;break;
            case KeyEvent.KEYCODE_SOFT_LEFT:key=SonyApp.LSK;break;case KeyEvent.KEYCODE_SOFT_RIGHT:key=SonyApp.RSK;break;
            case KeyEvent.KEYCODE_DPAD_CENTER:case KeyEvent.KEYCODE_ENTER:case KeyEvent.KEYCODE_SPACE:case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:key=SonyApp.SELECT;break;
            case KeyEvent.KEYCODE_DPAD_LEFT:key=SonyApp.LEFT;break;case KeyEvent.KEYCODE_DPAD_RIGHT:key=SonyApp.RIGHT;break;
            default:return super.dispatchKeyEvent(event);
        }
        if(event.getAction()==KeyEvent.ACTION_DOWN)logicalKey(key);return true;
    }
    private static String time(int millis){int seconds=Math.max(0,millis)/1000;return String.format(java.util.Locale.ROOT,"%d:%02d",seconds/60,seconds%60);}
    @Override public void onWindowFocusChanged(boolean focused){super.onWindowFocusChanged(focused);if(!focused)heldBack.cancel();}
    @Override protected void onPause(){heldBack.cancel();resumed=false;wantPlay=false;if(video!=null&&prepared){savedPosition=video.getCurrentPosition();video.pause();}main.removeCallbacks(tick);super.onPause();}
    @Override protected void onResume(){super.onResume();resumed=true;immersive();if(layout!=null){main.removeCallbacks(tick);main.post(tick);}}
    @Override protected void onSaveInstanceState(Bundle state){if(video!=null&&prepared)state.putInt("position",video.getCurrentPosition());super.onSaveInstanceState(state);}
    @Override protected void onDestroy(){closed=true;main.removeCallbacks(tick);if(video!=null)video.stopPlayback();loader.shutdown();super.onDestroy();}
}
