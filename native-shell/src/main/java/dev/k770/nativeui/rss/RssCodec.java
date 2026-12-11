package dev.k770.nativeui.rss;

import java.io.*;
import java.nio.charset.StandardCharsets;

/** Length-checked persistent format; no Java deserialization, no unbounded allocations. */
public final class RssCodec {
    private static final int MAGIC=0x53525331;
    private RssCodec(){}
    public static byte[] encode(RssData data)throws IOException {
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();DataOutputStream out=new DataOutputStream(bytes);
        if(data.feeds.size()>RssData.MAX_FEEDS)throw new IOException("Subscription limit reached.");
        out.writeInt(MAGIC);out.writeInt(data.feeds.size());
        for(RssData.Feed f:data.feeds){
            string(out,RssUrls.require(f.url),RssData.MAX_URL);string(out,f.name,RssData.MAX_TITLE);out.writeLong(f.refreshed);
            if(f.items.size()>RssData.MAX_ITEMS)throw new IOException("Item limit exceeded.");out.writeInt(f.items.size());
            for(RssData.Item i:f.items){
                string(out,i.id,RssData.MAX_ID);string(out,i.title,RssData.MAX_TITLE);string(out,i.body,RssData.MAX_BODY);
                string(out,i.link,RssData.MAX_URL);string(out,i.date,RssData.MAX_DATE);out.writeBoolean(i.read);
                if(bytes.size()>RssData.MAX_CACHE_BYTES)throw new IOException("RSS cache is full. Delete an unused subscription.");
            }
        }
        out.flush();if(bytes.size()>RssData.MAX_CACHE_BYTES)throw new IOException("RSS cache is full.");return bytes.toByteArray();
    }
    public static RssData decode(byte[] bytes)throws IOException {
        if(bytes.length>RssData.MAX_CACHE_BYTES)throw new IOException("RSS cache is too large.");
        DataInputStream in=new DataInputStream(new ByteArrayInputStream(bytes));RssData data=new RssData();
        if(in.readInt()!=MAGIC)throw new IOException("Invalid RSS cache.");int count=count(in,RssData.MAX_FEEDS);
        for(int f=0;f<count;f++){
            RssData.Feed feed=new RssData.Feed();feed.url=RssUrls.require(string(in,RssData.MAX_URL));feed.name=string(in,RssData.MAX_TITLE);feed.refreshed=in.readLong();
            int items=count(in,RssData.MAX_ITEMS);for(int j=0;j<items;j++){
                RssData.Item i=new RssData.Item();i.id=string(in,RssData.MAX_ID);i.title=string(in,RssData.MAX_TITLE);i.body=string(in,RssData.MAX_BODY);
                String link=string(in,RssData.MAX_URL);i.link=link.isEmpty()?"":RssUrls.optional(feed.url,link);i.date=string(in,RssData.MAX_DATE);i.read=in.readBoolean();feed.items.add(i);
            }data.feeds.add(feed);
        }
        if(in.available()!=0)throw new IOException("Trailing cache data.");return data;
    }
    private static int count(DataInputStream in,int max)throws IOException{int count=in.readInt();if(count<0||count>max)throw new IOException("Invalid cache count.");return count;}
    private static void string(DataOutputStream out,String value,int max)throws IOException {
        if(value==null||value.length()>max)throw new IOException("Invalid cache field.");byte[] bytes=value.getBytes(StandardCharsets.UTF_8);out.writeInt(bytes.length);out.write(bytes);
    }
    private static String string(DataInputStream in,int max)throws IOException {
        int length=in.readInt();if(length<0||length>max*4||length>in.available())throw new IOException("Invalid cache field size.");byte[] bytes=new byte[length];in.readFully(bytes);
        String value=new String(bytes,StandardCharsets.UTF_8);if(value.length()>max)throw new IOException("Cache field too long.");return value;
    }
}
