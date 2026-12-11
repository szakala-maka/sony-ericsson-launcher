package dev.k770.nativeui;

import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;

/** Short Back is RSK; holding Back navigates once, before the key is released. */
public final class HeldBackKey {
    public static final long HOLD_MS=650;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final Runnable shortPress,longPress;
    private boolean pressed,fired;
    private long started;
    private final Runnable held=()->fire();
    public HeldBackKey(Runnable shortPress,Runnable longPress){this.shortPress=shortPress;this.longPress=longPress;}
    private void fire(){if(pressed&&!fired){fired=true;longPress.run();}}
    public boolean dispatch(KeyEvent event){
        if(event.getKeyCode()!=KeyEvent.KEYCODE_BACK)return false;
        if(event.getAction()==KeyEvent.ACTION_DOWN){
            if(event.getRepeatCount()==0&&!pressed){pressed=true;fired=false;started=event.getEventTime();main.postDelayed(held,HOLD_MS);}
            else if(pressed&&(event.isLongPress()||event.getEventTime()-started>=HOLD_MS))fire();
        }else if(event.getAction()==KeyEvent.ACTION_UP){
            main.removeCallbacks(held);
            if(pressed&&!event.isCanceled()&&!fired){
                if(event.getEventTime()-started>=HOLD_MS)fire();else shortPress.run();
            }
            cancel();
        }
        return true;
    }
    public void cancel(){main.removeCallbacks(held);pressed=false;fired=false;}
}
