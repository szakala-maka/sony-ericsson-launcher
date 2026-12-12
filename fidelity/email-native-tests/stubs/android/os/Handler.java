package android.os;
import java.util.concurrent.ConcurrentLinkedQueue;
public final class Handler {
    private final ConcurrentLinkedQueue<Runnable> queue=new ConcurrentLinkedQueue<>();
    public Handler(Looper looper){}
    public boolean post(Runnable work){queue.add(work);return true;}
    public void removeCallbacksAndMessages(Object token){queue.clear();}
    public void drain(){Runnable r;while((r=queue.poll())!=null)r.run();}
    public boolean hasWork(){return !queue.isEmpty();}
}
