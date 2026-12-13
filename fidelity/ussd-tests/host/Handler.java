package android.os;

public class Handler {
    public static Runnable timer;
    public static long delay;
    public Handler(Looper looper){}
    public boolean postDelayed(Runnable action,long ms){
        if(timer!=null)throw new AssertionError("Previous timer still active");
        timer=action;delay=ms;return true;
    }
    public void removeCallbacks(Runnable action){if(timer==action)timer=null;}
}
