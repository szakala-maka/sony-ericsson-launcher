package android.os;
import java.util.concurrent.ConcurrentLinkedQueue;
public final class Handler {
    private static final ConcurrentLinkedQueue<Runnable> main=new ConcurrentLinkedQueue<>();
    public Handler(Looper looper){}
    public boolean post(Runnable work){main.add(work);return true;}
    public static void drain(){Runnable next;while((next=main.poll())!=null)next.run();}
}
