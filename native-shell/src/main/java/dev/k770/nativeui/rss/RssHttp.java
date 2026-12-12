package dev.k770.nativeui.rss;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/** One explicit refresh, four revalidated redirects and a cooperative 25-second budget. */
public final class RssHttp {
    public static final int CONNECT_MS=6000, READ_MS=6000, TOTAL_MS=25000, MAX_REDIRECTS=4;
    public interface Clock {long nanos();}
    private RssHttp(){}
    public static final class Cancellation {
        private volatile boolean cancelled;
        private HttpURLConnection connection;
        public synchronized void cancel(){cancelled=true;if(connection!=null)connection.disconnect();}
        synchronized void attach(HttpURLConnection c)throws IOException{check();connection=c;}
        synchronized void detach(HttpURLConnection c){if(connection==c)connection=null;}
        void check()throws IOException{if(cancelled||Thread.currentThread().isInterrupted())throw new IOException("Refresh cancelled.");}
    }
    public static RssParser.Result fetch(String address,Cancellation cancellation)throws IOException {
        return fetch(address,cancellation,System::nanoTime);
    }
    static RssParser.Result fetch(String address,Cancellation cancellation,Clock clock)throws IOException {
        return fetch(address,cancellation,clock,url->(HttpURLConnection)url.openConnection());
    }
    interface Opener {HttpURLConnection open(URL url)throws IOException;}
    static RssParser.Result fetch(String address,Cancellation cancellation,Clock clock,Opener opener)throws IOException {
        String current=RssUrls.require(address);long deadline=clock.nanos()+TOTAL_MS*1000000L;
        for(int redirects=0;;redirects++){
            check(cancellation,clock,deadline);
            HttpURLConnection connection=opener.open(new URL(current));
            cancellation.attach(connection);
            try{
                connection.setInstanceFollowRedirects(false);connection.setConnectTimeout(remaining(clock,deadline,CONNECT_MS));connection.setReadTimeout(remaining(clock,deadline,READ_MS));
                connection.setUseCaches(false);connection.setRequestProperty("Accept","application/atom+xml, application/rss+xml, application/xml, text/xml;q=0.9");
                connection.setRequestProperty("Accept-Encoding","identity");connection.setRequestProperty("User-Agent","SonyNativeRss/1");
                int status=connection.getResponseCode();check(cancellation,clock,deadline);
                if(status==301||status==302||status==303||status==307||status==308){
                    if(redirects>=MAX_REDIRECTS)throw new IOException("Too many redirects.");
                    String next=RssUrls.resolve(current,connection.getHeaderField("Location"));
                    if(current.startsWith("https:")&&next.startsWith("http:"))throw new IOException("Insecure redirect refused.");current=next;continue;
                }
                if(status<200||status>=300)throw new IOException("Feed server returned HTTP "+status+".");
                String encoding=connection.getContentEncoding();if(encoding!=null&&!encoding.equalsIgnoreCase("identity"))throw new IOException("Compressed feeds are unsupported.");
                if(connection.getContentLengthLong()>RssParser.MAX_DOCUMENT_BYTES)throw new IOException("Feed exceeds 1 MiB.");
                ByteArrayOutputStream bytes=new ByteArrayOutputStream();
                try(InputStream input=connection.getInputStream()){
                    byte[] buffer=new byte[8192];int count;
                    while(true){
                        check(cancellation,clock,deadline);connection.setReadTimeout(remaining(clock,deadline,READ_MS));
                        count=input.read(buffer);if(count<0)break;
                        if(bytes.size()+count>RssParser.MAX_DOCUMENT_BYTES)throw new IOException("Feed exceeds 1 MiB.");bytes.write(buffer,0,count);
                    }
                }
                check(cancellation,clock,deadline);return RssParser.parse(bytes.toByteArray(),current);
            }finally{cancellation.detach(connection);connection.disconnect();}
        }
    }
    static int remaining(Clock clock,long deadline,int maximum)throws IOException {
        long millis=(deadline-clock.nanos())/1000000L;if(millis<=0)throw new IOException("Refresh timed out.");return (int)Math.max(1,Math.min(maximum,millis));
    }
    private static void check(Cancellation c,Clock clock,long deadline)throws IOException {c.check();remaining(clock,deadline,TOTAL_MS);}
}
