package android.os;
public final class Looper {
    private static final Thread owner=Thread.currentThread();
    private static final Looper main=new Looper();
    public static Looper myLooper(){return Thread.currentThread()==owner?main:null;}
    public static Looper getMainLooper(){return main;}
}
