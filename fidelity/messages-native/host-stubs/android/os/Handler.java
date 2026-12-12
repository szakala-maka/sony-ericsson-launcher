package android.os;
public final class Handler {
    public Handler(Looper looper){}
    public boolean post(Runnable work){work.run();return true;}
    public boolean postDelayed(Runnable work,long delay){return true;}
    public void removeCallbacks(Runnable work){}
}
