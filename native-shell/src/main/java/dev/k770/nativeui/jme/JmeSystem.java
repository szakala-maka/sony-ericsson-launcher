package dev.k770.nativeui.jme;
public final class JmeSystem {
    public static String getProperty(String key) {
        if("microedition.platform".equals(key))return "SonyEricssonK770/R8BC004";
        if("microedition.locale".equals(key))return "en-GB";
        if("microedition.encoding".equals(key))return "UTF-8";
        if("microedition.configuration".equals(key))return "CLDC-1.1";
        if("microedition.profiles".equals(key))return "MIDP-2.0";
        if("fileconn.dir.photos".equals(key))return "file:///c:/pictures/";
        if("fileconn.dir.memorycard".equals(key))return "file:///e:/";
        if("fileconn.dir.private".equals(key))return "file:///javaapp:/";
        if(key.startsWith("supports."))return "false";
        return System.getProperty(key);
    }
    public static long currentTimeMillis(){return System.currentTimeMillis();}
    public static long nanoTime(){return System.nanoTime();}
    public static void arraycopy(Object a,int b,Object c,int d,int n){System.arraycopy(a,b,c,d,n);}
    public static void gc(){System.gc();}
    public static final java.io.PrintStream out=System.out, err=System.err;
    public static void exit(int code){JmeRuntime.current.host.ended();}
}
