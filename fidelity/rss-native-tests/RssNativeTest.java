package dev.k770.nativeui.rss;

import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

public final class RssNativeTest {
    private static int checks;
    private interface Checked {void run()throws Exception;}
    private static void ok(boolean b,String label){checks++;if(!b)throw new AssertionError(label);}
    private static void fails(Checked c,String label)throws Exception{boolean failed=false;try{c.run();}catch(IOException expected){failed=true;}ok(failed,label);}
    private static RssParser.Result parse(String xml)throws IOException{return RssParser.parse(xml.getBytes(StandardCharsets.UTF_8),"https://example.test/news/feed.xml");}
    private static final String RSS="<?xml version='1.0'?><rss version='2.0' xmlns:content='http://purl.org/rss/1.0/modules/content/'><channel><title>Test &amp; feed</title><item><guid>entry-1</guid><title>First &amp; second</title><link>../story</link><pubDate>Sat, 12 Dec 2026 10:00:00 GMT</pubDate><description>Summary</description><content:encoded><![CDATA[<p>Full <b>story</b></p><script>bad()</script><p>End</p>]]></content:encoded></item></channel></rss>";
    private static final String ATOM="<feed xmlns='http://www.w3.org/2005/Atom'><title>Atom feed</title><entry><id>urn:item:1</id><title>Atom story</title><updated>2026-12-12T10:00:00Z</updated><link rel='self' href='/api'/><link rel='alternate' href='../atom-story'/><content type='xhtml'><div xmlns='http://www.w3.org/1999/xhtml'><p>Native</p><p>reader</p></div></content></entry></feed>";
    public static void main(String[] args)throws Exception {
        RssParser.Result rss=parse(RSS);ok(rss.title.equals("Test & feed"),"feed title");ok(rss.items.size()==1,"rss count");
        RssData.Item first=rss.items.get(0);ok(first.title.equals("First & second"),"entities");ok(first.body.equals("Full story\nEnd"),"content precedence/plain text");ok(first.link.equals("https://example.test/story"),"relative links");ok(first.id.equals("entry-1"),"guid");ok(first.date.contains("2026"),"rss date");
        RssParser.Result atom=parse(ATOM);ok(atom.title.equals("Atom feed"),"atom title");RssData.Item ai=atom.items.get(0);ok(ai.body.equals("Native\nreader"),"atom xhtml");ok(ai.link.equals("https://example.test/atom-story"),"atom alternate");ok(ai.date.equals("2026-12-12T10:00:00Z"),"atom date");
        byte[] latin="<?xml version='1.0' encoding='ISO-8859-1'?><rss version='2.0'><channel><item><title>Caf\u00e9</title></item></channel></rss>".getBytes("ISO-8859-1");
        ok(RssParser.parse(latin,"https://example.test/rss").items.get(0).title.equals("Caf\u00e9"),"XML declared encoding");
        fails(()->parse("<!DOCTYPE rss [<!ENTITY x 'boom'>]><rss version='2.0'><channel><title>&x;</title></channel></rss>"),"internal DTD rejected");
        fails(()->parse("<!DOCTYPE rss SYSTEM 'file:///must-not-read'><rss version='2.0'><channel/></rss>"),"external DTD rejected");
        fails(()->parse("<!DOCTYPE rss [<!ENTITY x SYSTEM 'http://127.0.0.1:1/leak'>]><rss version='2.0'><channel><title>&x;</title></channel></rss>"),"XXE rejected");
        fails(()->parse("<rss version='2.0'><channel>"),"malformed XML");fails(()->parse("<html><title>Not a feed</title></html>"),"HTML rejected");fails(()->parse("<feed><entry/></feed>"),"wrong Atom namespace");
        StringBuilder many=new StringBuilder("<rss version='2.0'><channel>");for(int i=0;i<80;i++)many.append("<item><guid>").append(i).append("</guid><title>T</title></item>");many.append("</channel></rss>");ok(parse(many.toString()).items.size()==RssData.MAX_ITEMS,"item cap");
        ok(parse("<rss version='2.0'><channel><item><guid>x</guid></item><item><guid>x</guid></item></channel></rss>").items.size()==1,"dedupe ids");
        String big=repeat('a',10000);RssData.Item capped=parse("<rss version='2.0'><channel><item><title>"+big+"</title><description>"+big+"</description></item></channel></rss>").items.get(0);ok(capped.title.length()==RssData.MAX_TITLE&&capped.body.length()==RssData.MAX_BODY,"field caps");
        fails(()->RssParser.parse(new byte[RssParser.MAX_DOCUMENT_BYTES+1],"https://example.test/rss"),"byte array cap");
        byte[] streamed=("<rss version='2.0'><channel>"+repeat(' ',RssParser.MAX_DOCUMENT_BYTES)+"</channel></rss>").getBytes(StandardCharsets.UTF_8);
        fails(()->RssParser.parse(new ByteArrayInputStream(streamed),"https://example.test/rss"),"stream byte cap");
        StringBuilder deep=new StringBuilder("<rss version='2.0'>");for(int i=0;i<40;i++)deep.append("<x>");for(int i=0;i<40;i++)deep.append("</x>");deep.append("</rss>");fails(()->parse(deep.toString()),"depth cap");
        StringBuilder nodes=new StringBuilder("<rss version='2.0'><channel>");for(int i=0;i<20001;i++)nodes.append("<x/>");nodes.append("</channel></rss>");fails(()->parse(nodes.toString()),"node cap");
        ok(RssUrls.require(" HTTPS://example.test/feed#part ").equals("https://example.test/feed"),"scheme/fragment normalization");
        ok(RssUrls.resolve("https://example.test/a/feed","../b").equals("https://example.test/b"),"redirect resolution");
        for(String bad:Arrays.asList("","file:///etc/passwd","javascript:alert(1)","content://x/a","ftp://example.test/feed","http:///missing","http://user:pass@example.test/feed","https://example.test:0/a","https://example.test:65536/a","https://example.test/\nheader","http://example.test\\@evil.test/rss", "https://example.test/"+repeat('a',2049)))fails(()->RssUrls.require(bad),"bad URL "+bad.substring(0,Math.min(50,bad.length())));
        fails(()->RssUrls.resolve("https://example.test/rss","file:///local"),"redirect revalidated");ok(RssUrls.optional("https://example.test/rss","javascript:bad()").isEmpty(),"unsafe article link discarded");
        RssData data=new RssData();RssData.Feed f=new RssData.Feed();f.url="https://example.test/rss";f.name="Saved feed";f.items.add(first.copy());f.items.get(0).read=true;f.refreshed=1234;data.feeds.add(f);
        RssData round=RssCodec.decode(RssCodec.encode(data));ok(round.feeds.get(0).items.get(0).read,"persist read state");ok(round.feeds.get(0).items.get(0).body.equals(first.body),"persist article");ok(round.feeds.get(0).refreshed==1234,"persist refresh time");
        round.feeds.get(0).replace(rss.items);ok(round.feeds.get(0).items.get(0).read,"refresh preserves read state");round.feeds.get(0).items.get(0).read=false;ok(data.feeds.get(0).items.get(0).read,"independent snapshot");
        byte[] encoded=RssCodec.encode(data);fails(()->RssCodec.decode(Arrays.copyOf(encoded,encoded.length-1)),"truncated cache");fails(()->RssCodec.decode(Arrays.copyOf(encoded,encoded.length+1)),"trailing cache");fails(()->RssCodec.decode(new byte[RssData.MAX_CACHE_BYTES+1]),"cache byte cap");
        ByteArrayOutputStream malicious=new ByteArrayOutputStream();DataOutputStream out=new DataOutputStream(malicious);out.writeInt(0x53525331);out.writeInt(Integer.MAX_VALUE);fails(()->RssCodec.decode(malicious.toByteArray()),"cache count cap");
        malicious.reset();out.writeInt(0x53525331);out.writeInt(1);out.writeInt(Integer.MAX_VALUE);fails(()->RssCodec.decode(malicious.toByteArray()),"cache field allocation cap");
        RssData tooMany=new RssData();for(int i=0;i<=RssData.MAX_FEEDS;i++)tooMany.feeds.add(f.copy());fails(()->RssCodec.encode(tooMany),"feed limit encode");
        localHttpChecks();System.out.println("PASS "+checks+" RSS parser, URL, cache and local HTTP checks");
    }
    private static String repeat(char ch,int count){char[] chars=new char[count];Arrays.fill(chars,ch);return new String(chars);}
    private static void localHttpChecks()throws Exception {
        HttpServer server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        server.createContext("/feed",exchange->{byte[] b=RSS.getBytes(StandardCharsets.UTF_8);exchange.getResponseHeaders().set("Content-Type","application/rss+xml");exchange.sendResponseHeaders(200,b.length);exchange.getResponseBody().write(b);exchange.close();});
        server.createContext("/redirect",exchange->{exchange.getResponseHeaders().set("Location","/feed");exchange.sendResponseHeaders(302,-1);exchange.close();});
        server.createContext("/loop",exchange->{exchange.getResponseHeaders().set("Location","/loop");exchange.sendResponseHeaders(302,-1);exchange.close();});
        server.createContext("/unsafe",exchange->{exchange.getResponseHeaders().set("Location","file:///private");exchange.sendResponseHeaders(302,-1);exchange.close();});
        server.createContext("/large",exchange->{exchange.sendResponseHeaders(200,RssParser.MAX_DOCUMENT_BYTES+1);exchange.close();});
        server.createContext("/error",exchange->{exchange.sendResponseHeaders(503,-1);exchange.close();});
        server.createContext("/gzip",exchange->{exchange.getResponseHeaders().set("Content-Encoding","gzip");exchange.sendResponseHeaders(200,-1);exchange.close();});
        server.start();String base="http://127.0.0.1:"+server.getAddress().getPort();
        try{
            ok(RssHttp.fetch(base+"/feed",new RssHttp.Cancellation()).items.size()==1,"real local HTTP fetch");
            ok(RssHttp.fetch(base+"/redirect",new RssHttp.Cancellation()).items.size()==1,"relative HTTP redirect");
            int[] hops={0};
            fails(()->RssHttp.fetch(base+"/redirect",new RssHttp.Cancellation(),System::nanoTime,url->{
                if(++hops[0]==2)throw new java.io.IOException("Roaming");
                return (java.net.HttpURLConnection)url.openConnection();
            }),"connection policy can reject redirected request");
            ok(hops[0]==2,"connection policy evaluated on both hops");
            fails(()->RssHttp.fetch(base+"/loop",new RssHttp.Cancellation()),"redirect count cap");fails(()->RssHttp.fetch(base+"/unsafe",new RssHttp.Cancellation()),"non HTTP redirect refused");
            fails(()->RssHttp.fetch(base+"/large",new RssHttp.Cancellation()),"HTTP declared byte cap");fails(()->RssHttp.fetch(base+"/error",new RssHttp.Cancellation()),"HTTP error");fails(()->RssHttp.fetch(base+"/gzip",new RssHttp.Cancellation()),"unsupported encoding");
            RssHttp.Cancellation c=new RssHttp.Cancellation();c.cancel();fails(()->RssHttp.fetch(base+"/feed",c),"pre-cancelled refresh");
            fails(()->RssHttp.remaining(()->1000000000L,999999999L,6000),"expired deadline");ok(RssHttp.remaining(()->0L,3000000L,6000)==3,"remaining timeout bound");
        }finally{server.stop(0);}
    }
}
