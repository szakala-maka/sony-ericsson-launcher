package dev.k770.nativeui.organizer;

import android.app.Activity;
import android.content.Intent;
import android.graphics.*;
import android.os.Bundle;
import android.view.*;
import dev.k770.nativeui.*;
import java.io.IOException;

/** Original-font Canvas alarm display; notification owns audio until dismiss/snooze. */
public final class AlarmActivity extends Activity {
    private int id;private long at;private String label;private SonyUi ui;private View face;
    private AlarmFace presentation;
    private String picture="";
    private long started;
    private OrganizerAlarms alarms;private String error="";
    @Override public void onCreate(Bundle state){super.onCreate(state);if(android.os.Build.VERSION.SDK_INT>=27){setShowWhenLocked(true);setTurnScreenOn(true);}
        else getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED|WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);alarms=new OrganizerAlarms(this);
        presentation=new AlarmFace(new dev.k770.nativeui.idle.AlarmPictures(this));readIntent();
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        face=new View(this){
            @Override protected void onDraw(Canvas canvas){canvas.drawColor(Color.BLACK);if(ui==null)return;
                float scale=Math.min(getWidth()/240f,getHeight()/320f);if(scale<=0)return;
                int saved=canvas.save();canvas.translate((getWidth()-240*scale)/2,(getHeight()-320*scale)/2);canvas.scale(scale,scale);
                try{ui.background(canvas);ui.chrome.drawStatus(canvas,false,System.currentTimeMillis());
                    boolean locked=getSystemService(android.app.KeyguardManager.class).isKeyguardLocked();
                    if(presentation.draw(canvas,ui,original("Alarm"),label+(error.isEmpty()?"":"\n"+error),
                            picture,locked,android.os.SystemClock.uptimeMillis()-started,original("Snooze"),original("Turn off")))
                        postInvalidateDelayed(50);
                    else if(dev.k770.nativeui.idle.AlarmPictures.custom(picture))postInvalidateDelayed(250);
                }
                catch(IOException ex){throw new IllegalStateException("Original alarm resources unavailable",ex);}finally{canvas.restoreToCount(saved);}}
            @Override public boolean onTouchEvent(android.view.MotionEvent e){if(e.getAction()!=MotionEvent.ACTION_UP)return true;
                float scale=Math.min(getWidth()/240f,getHeight()/320f);float y=(e.getY()-(getHeight()-320*scale)/2)/scale;
                if(y>=290)finishAlarm(e.getX()<getWidth()/2f);return true;}
        };face.setFocusable(true);setContentView(face);face.requestFocus();
        // Original resource decompression must not block first window publication.
        final android.content.Context app=getApplicationContext();new Thread(()->{
            try{NativeArtwork art=new NativeArtwork(app);NativeChrome chrome=new NativeChrome(app,art);runOnUiThread(()->{if(isDestroyed())return;ui=new SonyUi(this,art,chrome,()->face.invalidate(),()->finishAlarm(false),(entry,args)->{});face.invalidate();});}
            catch(IOException|RuntimeException ex){runOnUiThread(()->{if(!isDestroyed()){error="Original resources unavailable";finish();}});}
        },"SonyAlarmArtwork").start();
    }
    private String original(String value){try{return ui.text(value);}catch(IOException missing){return value;}}
    private void readIntent(){started=android.os.SystemClock.uptimeMillis();picture="";id=getIntent().getIntExtra("id",0);at=getIntent().getLongExtra("at",0);label=getIntent().getStringExtra("label");if(label==null)label="Alarm";}
    @Override protected void onNewIntent(Intent intent){super.onNewIntent(intent);setIntent(intent);readIntent();error="";refreshOccurrence();}
    @Override protected void onResume(){super.onResume();refreshOccurrence();}
    private void refreshOccurrence(){
        try{
            OrganizerData.State state=new OrganizerStore(this).read();
            boolean current=false;
            for(OrganizerData.Ring r:state.rings)if(r.id==id&&r.at==at){current=true;label=r.label;break;}
            if(!current){finish();return;}
            OrganizerData.Alarm alarm=state.alarm(id);
            picture=alarm==null?"":alarm.picture;
            if(dev.k770.nativeui.idle.AlarmPictures.custom(picture))
                getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        }catch(IOException ex){error="Cannot read alarm data";}
        if(face!=null)face.invalidate();
    }
    private void finishAlarm(boolean snooze){try{alarms.finish(id,at,snooze);finish();}catch(IOException ex){error="Could not save. Try again.";face.invalidate();}}
    @Override public boolean onKeyDown(int key,KeyEvent e){if(e.getRepeatCount()!=0)return true;
        if(key==KeyEvent.KEYCODE_SOFT_LEFT||key==KeyEvent.KEYCODE_DPAD_CENTER||key==KeyEvent.KEYCODE_ENTER){finishAlarm(true);return true;}
        if(key==KeyEvent.KEYCODE_SOFT_RIGHT||key==KeyEvent.KEYCODE_BACK||key==KeyEvent.KEYCODE_ENDCALL){finishAlarm(false);return true;}return super.onKeyDown(key,e);}
}
