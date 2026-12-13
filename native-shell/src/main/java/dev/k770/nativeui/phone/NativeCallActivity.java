package dev.k770.nativeui.phone;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Bundle;
import android.os.Build;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Toast;
import dev.k770.nativeui.NativeArtwork;
import dev.k770.nativeui.NativeChrome;
import dev.k770.nativeui.SonyApp;
import dev.k770.nativeui.SonyUi;
import dev.k770.nativeui.keypad.HardwareKeys;
import java.io.IOException;

/** Independent Telecom call surface: works even if the home launcher is stopped. */
public final class NativeCallActivity extends Activity {
    public static final String EXTRA_IN_CALL="dev.k770.nativeui.phone.IN_CALL";
    private SonyPhoneApp phone;
    private LcdView lcd;
    private boolean resumed,closed;
    private Bundle restored;
    @Override public void onCreate(Bundle state){super.onCreate(state);restored=state;
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN,WindowManager.LayoutParams.FLAG_FULLSCREEN);
        immersive();
        PhoneCallActionReceiver.consumeActivityAction(getIntent());updateLockscreen();
        View waiting=new View(this);waiting.setBackgroundColor(Color.BLACK);setContentView(waiting);
        // Decode the original resources without blocking call-service callbacks.
        new Thread(()->{
            try{NativeArtwork art=new NativeArtwork(this);runOnUiThread(()->{
                if(closed)return;
                try{NativeChrome chrome=new NativeChrome(this,art);lcd=new LcdView();
                    SonyUi ui=new SonyUi(this,art,chrome,()->{updateLockscreen();if(lcd!=null)lcd.invalidate();},this::finish,
                            (id,args)->{
                                if("Msg_WriteNew".equals(id)){
                                    startActivity(dev.k770.nativeui.messages.MessagesContract.launch(this,id,args));
                                }else if(phone!=null)phone.open(id,args);
                            });
                    lcd.ui=ui;phone=new SonyPhoneApp(ui);setContentView(lcd);openIntent(getIntent());
                    if(restored!=null)phone.restore(restored.getBundle("phone"));
                    if(resumed)phone.resume();lcd.requestFocus();
                }catch(IOException ex){resourceFailure();}
            });}catch(IOException|RuntimeException ex){runOnUiThread(this::resourceFailure);}
        },"Sony-call-resources").start();
    }
    private void resourceFailure(){if(closed)return;Toast.makeText(this,"Original Sony phone resources are unavailable",Toast.LENGTH_LONG).show();finish();}
    private void updateLockscreen(){
        // An external DIAL intent cannot display arbitrary number entry over a lock screen.
        boolean inCall=SonyInCallService.hasCalls();
        android.app.KeyguardManager keyguard=getSystemService(android.app.KeyguardManager.class);
        boolean locked=inCall&&keyguard!=null&&keyguard.isKeyguardLocked();
        if(Build.VERSION.SDK_INT>=27){setShowWhenLocked(locked);setTurnScreenOn(inCall);}
        else{
            if(locked)getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED);
            else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED);
            if(inCall)getWindow().addFlags(WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
            else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
        }
        if(inCall)getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }
    private void openIntent(Intent intent){
        if(phone==null)return;Bundle args=new Bundle();
        // URI input is only prefill. Only an authenticated notification action
        // handled above can answer; ordinary DIAL/VIEW intents never change calls.
        if(intent!=null&&intent.getData()!=null&&"tel".equals(intent.getData().getScheme()))args.putString("number",intent.getData().getSchemeSpecificPart());
        phone.open("Dial",args);
    }
    @Override protected void onNewIntent(Intent intent){super.onNewIntent(intent);setIntent(intent);PhoneCallActionReceiver.consumeActivityAction(intent);openIntent(intent);updateLockscreen();}
    private void immersive(){getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY|View.SYSTEM_UI_FLAG_LAYOUT_STABLE|View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);}
    @Override public void onWindowFocusChanged(boolean focused){super.onWindowFocusChanged(focused);if(focused)immersive();else if(phone!=null)phone.interruptForeground();}
    @Override protected void onResume(){super.onResume();resumed=true;immersive();if(phone!=null)phone.resume();updateLockscreen();}
    @Override protected void onPause(){resumed=false;if(phone!=null)phone.pause();super.onPause();}
    @Override protected void onDestroy(){closed=true;if(phone!=null)phone.destroy();super.onDestroy();}
    @Override protected void onSaveInstanceState(Bundle out){super.onSaveInstanceState(out);if(phone!=null)out.putBundle("phone",phone.save());}
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] grants){super.onRequestPermissionsResult(code,permissions,grants);if(phone!=null)phone.permissionResult(code,permissions,grants);}
    @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(phone!=null)phone.activityResult(request,result,data);}
    @Override public void onBackPressed(){if(phone!=null)phone.key(SonyApp.BACK,0,0);else finish();}
    @Override public boolean dispatchKeyEvent(KeyEvent raw){
        KeyEvent event=HardwareKeys.normalize(this,raw);
        int code=event.getKeyCode();
        if(code==KeyEvent.KEYCODE_BACK)return super.dispatchKeyEvent(event);
        if(event.isCanceled())return true;
        if(code==KeyEvent.KEYCODE_VOLUME_UP||code==KeyEvent.KEYCODE_VOLUME_DOWN){
            if(phone!=null&&event.getAction()==KeyEvent.ACTION_DOWN&&phone.ringerKey(code,event.getRepeatCount()))return true;
            return super.dispatchKeyEvent(event);
        }
        int logical=logical(code);
        int unicode=code==KeyEvent.KEYCODE_STAR?'*':code==KeyEvent.KEYCODE_POUND?'#':
                code==KeyEvent.KEYCODE_PLUS?'+':event.getUnicodeChar();
        if(phone==null&&event.getAction()==KeyEvent.ACTION_DOWN&&SonyInCallService.hasCalls()){
            // Hardware call controls must remain responsive while original fonts decode.
            if(event.getRepeatCount()==0){
                android.telecom.Call target=SonyInCallService.primary();
                boolean incoming=target!=null&&target.getState()==android.telecom.Call.STATE_RINGING;
                if(incoming&&(logical==SonyApp.CALL||logical==SonyApp.LSK||logical==SonyApp.SELECT||InCallPanel.anyAnswer(this,logical,unicode)))
                    SonyInCallService.answer();
                else if(logical==SonyApp.END||incoming&&logical==SonyApp.RSK)SonyInCallService.end();
                else if(incoming&&unicode=='#')VoiceCall.Telecom.silence(this);
            }
            if(logical!=0||unicode>=32)return true;
        }
        if(event.getAction()==KeyEvent.ACTION_DOWN&&phone!=null&&phone.key(logical,unicode,event.getRepeatCount()))return true;
        if(event.getAction()==KeyEvent.ACTION_UP&&(logical!=0||unicode>=32))return true;
        return super.dispatchKeyEvent(event);
    }
    private int logical(int code){switch(code){
        case KeyEvent.KEYCODE_ESCAPE:return SonyApp.BACK;
        case KeyEvent.KEYCODE_DPAD_UP:return SonyApp.UP;case KeyEvent.KEYCODE_DPAD_DOWN:return SonyApp.DOWN;
        case KeyEvent.KEYCODE_DPAD_LEFT:return SonyApp.LEFT;case KeyEvent.KEYCODE_DPAD_RIGHT:return SonyApp.RIGHT;
        case KeyEvent.KEYCODE_DPAD_CENTER:case KeyEvent.KEYCODE_ENTER:case KeyEvent.KEYCODE_NUMPAD_ENTER:return SonyApp.SELECT;
        case KeyEvent.KEYCODE_MENU:case KeyEvent.KEYCODE_SOFT_LEFT:return SonyApp.LSK;
        case KeyEvent.KEYCODE_SOFT_RIGHT:return SonyApp.RSK;
        case KeyEvent.KEYCODE_ENDCALL:return SonyApp.END;case KeyEvent.KEYCODE_CALL:return SonyApp.CALL;
        case KeyEvent.KEYCODE_CLEAR:case KeyEvent.KEYCODE_DEL:return SonyApp.CLEAR;default:return 0;
    }}
    private final class LcdView extends View {
        SonyUi ui;final Bitmap frame=Bitmap.createBitmap(240,320,Bitmap.Config.ARGB_8888);
        final Canvas nativeCanvas=new Canvas(frame);final Paint pixels=new Paint();
        LcdView(){super(NativeCallActivity.this);setFocusable(true);setFocusableInTouchMode(true);pixels.setFilterBitmap(false);}
        @Override protected void onDraw(Canvas canvas){super.onDraw(canvas);canvas.drawColor(Color.BLACK);if(ui==null||phone==null)return;
            try{ui.background(nativeCanvas);if(!phone.drawsOverStatus())ui.chrome.drawStatus(nativeCanvas,false,System.currentTimeMillis());phone.draw(nativeCanvas);}
            catch(IOException ex){resourceFailure();return;}
            float scale=Math.min(getWidth()/240f,getHeight()/320f);if(scale<=0)return;
            float left=(getWidth()-240*scale)/2,top=(getHeight()-320*scale)/2;
            canvas.drawBitmap(frame,null,new RectF(left,top,left+240*scale,top+320*scale),pixels);
        }
        @Override public boolean onTouchEvent(MotionEvent event){
            if(event.getAction()!=MotionEvent.ACTION_UP)return true;
            float scale=Math.min(getWidth()/240f,getHeight()/320f);if(scale<=0)return true;
            float x=(event.getX()-(getWidth()-240*scale)/2)/scale,y=(event.getY()-(getHeight()-320*scale)/2)/scale;
            if(x>=0&&x<240&&y>=0&&y<320&&phone!=null)phone.touch(x,y);performClick();return true;
        }
        @Override public boolean performClick(){super.performClick();return true;}
    }
}
