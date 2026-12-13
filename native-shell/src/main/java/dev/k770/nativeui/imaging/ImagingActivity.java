package dev.k770.nativeui.imaging;

import android.app.Activity;
import android.graphics.*;
import android.os.Bundle;
import android.view.*;
import android.widget.FrameLayout;
import dev.k770.nativeui.*;
import dev.k770.nativeui.keypad.HardwareKeys;
import java.io.IOException;

/** Original LCD chrome around native rendering surfaces. No Android action bar/widgets. */
abstract class ImagingActivity extends Activity {
    SonyUi ui;
    FrameLayout stage;
    private View lcd;
    View engine;
    Rect viewport=new Rect(0,63,240,290);
    boolean showEngine;
    private boolean engineTouch;
    @Override public void onCreate(Bundle state){
        super.onCreate(state);requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN,WindowManager.LayoutParams.FLAG_FULLSCREEN);
        try{
            NativeArtwork artwork=new NativeArtwork(this);
            NativeChrome chrome=new NativeChrome(this,artwork);
            ui=new SonyUi(this,artwork,chrome,()->{if(lcd!=null)lcd.invalidate();},this::finish,(id,args)->{});
        }catch(IOException missing){finish();return;}
        stage=new FrameLayout(this){
            @Override protected void onMeasure(int ws,int hs){
                super.onMeasure(ws,hs);float s=Math.min(getMeasuredWidth()/240f,getMeasuredHeight()/320f);
                if(engine!=null)engine.measure(MeasureSpec.makeMeasureSpec(Math.max(1,Math.round(viewport.width()*s)),MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(Math.max(1,Math.round(viewport.height()*s)),MeasureSpec.EXACTLY));
            }
            @Override protected void onLayout(boolean changed,int l,int t,int r,int b){
                super.onLayout(changed,l,t,r,b);float s=Math.min(getWidth()/240f,getHeight()/320f);
                if(engine!=null){int x=Math.round((getWidth()-240*s)/2+viewport.left*s),y=Math.round((getHeight()-320*s)/2+viewport.top*s);engine.layout(x,y,x+Math.round(viewport.width()*s),y+Math.round(viewport.height()*s));}
            }
        };
        stage.setBackgroundColor(Color.BLACK);
        lcd=new View(this){
            final Bitmap frame=Bitmap.createBitmap(240,320,Bitmap.Config.ARGB_8888);
            final Canvas frameCanvas=new Canvas(frame);
            final Paint pixels=new Paint(),clear=new Paint();
            final RectF target=new RectF();
            float clickX=120,clickY=160;
            {clear.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));pixels.setFilterBitmap(false);}
            @Override protected void onDraw(Canvas screen){
                Canvas c=frameCanvas;c.drawColor(Color.TRANSPARENT,PorterDuff.Mode.CLEAR);
                try{ui.background(c);if(showEngine)c.drawRect(viewport,clear);drawLcd(c);ui.chrome.drawStatus(c,false,System.currentTimeMillis());}
                catch(IOException unavailable){/* Original artwork failures never substitute Android UI. */}
                float s=Math.min(getWidth()/240f,getHeight()/320f);
                target.set((getWidth()-240*s)/2,(getHeight()-320*s)/2,(getWidth()+240*s)/2,(getHeight()+320*s)/2);
                screen.drawBitmap(frame,null,target,pixels);
            }
            @Override public boolean onTouchEvent(android.view.MotionEvent e){
                float s=Math.min(getWidth()/240f,getHeight()/320f);
                float x=(e.getX()-(getWidth()-240*s)/2)/s,y=(e.getY()-(getHeight()-320*s)/2)/s;
                if(e.getActionMasked()==MotionEvent.ACTION_DOWN)engineTouch=showEngine&&engine instanceof android.webkit.WebView&&viewport.contains((int)x,(int)y);
                if(engineTouch&&engine!=null){
                    MotionEvent forwarded=MotionEvent.obtain(e);forwarded.offsetLocation(-engine.getLeft(),-engine.getTop());engine.dispatchTouchEvent(forwarded);forwarded.recycle();
                    if(e.getActionMasked()==MotionEvent.ACTION_UP||e.getActionMasked()==MotionEvent.ACTION_CANCEL)engineTouch=false;return true;
                }
                if(e.getAction()!=MotionEvent.ACTION_UP)return true;
                clickX=x;clickY=y;performClick();return true;
            }
            @Override public boolean performClick(){super.performClick();if(clickY>=290)key(clickX<120?SonyApp.LSK:SonyApp.RSK,0,0);else touch(clickX,clickY);refresh();return true;}
        };
        stage.addView(lcd,new FrameLayout.LayoutParams(-1,-1));setContentView(stage);
    }
    void setEngine(View view){engine=view;stage.addView(view,0,new FrameLayout.LayoutParams(-1,-1));view.setFocusable(false);}
    void refresh(){if(lcd!=null)lcd.invalidate();if(engine!=null)engine.setVisibility(showEngine||engine instanceof TextureView?View.VISIBLE:View.INVISIBLE);}
    String label(String english){try{return ui.text(english);}catch(IOException missing){return english;}}
    String symbol(String key,String fallback){try{return ui.label(key);}catch(IOException missing){return label(fallback);}}
    abstract void drawLcd(Canvas c)throws IOException;
    abstract boolean key(int key,int unicode,int repeat);
    void touch(float x,float y){key(SonyApp.SELECT,0,0);}
    boolean extraKey(KeyEvent event){return false;}
    @Override public boolean dispatchKeyEvent(KeyEvent raw){
        KeyEvent event=HardwareKeys.normalize(this,raw);
        if(extraKey(event))return true;
        int code=event.getKeyCode(),mapped=0;
        switch(code){
            case KeyEvent.KEYCODE_DPAD_UP:mapped=SonyApp.UP;break;case KeyEvent.KEYCODE_DPAD_DOWN:mapped=SonyApp.DOWN;break;
            case KeyEvent.KEYCODE_DPAD_LEFT:mapped=SonyApp.LEFT;break;case KeyEvent.KEYCODE_DPAD_RIGHT:mapped=SonyApp.RIGHT;break;
            case KeyEvent.KEYCODE_DPAD_CENTER:case KeyEvent.KEYCODE_ENTER:case KeyEvent.KEYCODE_CAMERA:mapped=SonyApp.SELECT;break;
            case KeyEvent.KEYCODE_MENU:case KeyEvent.KEYCODE_SOFT_LEFT:mapped=SonyApp.LSK;break;
            case KeyEvent.KEYCODE_SOFT_RIGHT:mapped=SonyApp.RSK;break;
            case KeyEvent.KEYCODE_ESCAPE:mapped=SonyApp.BACK;break;
            case KeyEvent.KEYCODE_DEL:mapped=SonyApp.CLEAR;break;
            case KeyEvent.KEYCODE_ENDCALL:mapped=SonyApp.END;break;
        }
        int unicode=code==KeyEvent.KEYCODE_STAR?'*':code==KeyEvent.KEYCODE_POUND?'#':
                code==KeyEvent.KEYCODE_PLUS?'+':event.getUnicodeChar();
        if(mapped!=0||unicode!=0){
            if(event.getAction()!=KeyEvent.ACTION_DOWN||event.isCanceled())return true;
            if(event.getRepeatCount()!=0&&(mapped==SonyApp.SELECT||mapped==SonyApp.LSK||
                    mapped==SonyApp.RSK||mapped==SonyApp.BACK||mapped==SonyApp.END))return true;
            boolean used=key(mapped,unicode,event.getRepeatCount());refresh();return used;
        }
        return super.dispatchKeyEvent(event);
    }
    @Override public void onBackPressed(){key(SonyApp.BACK,0,0);refresh();}
}
