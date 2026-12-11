package dev.k770.nativeui.rss;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Bounded native feed cache. No Android or network dependency. */
public final class RssData {
    public static final int MAX_FEEDS=10, MAX_ITEMS=30, MAX_TITLE=160, MAX_BODY=4000,
        MAX_URL=2048, MAX_ID=512, MAX_DATE=96, MAX_CACHE_BYTES=4*1024*1024;
    public final List<Feed> feeds=new ArrayList<>();
    public static final class Feed {
        public String url="", name="";
        public long refreshed;
        public final List<Item> items=new ArrayList<>();
        public Feed copy(){Feed f=new Feed();f.url=url;f.name=name;f.refreshed=refreshed;for(Item i:items)f.items.add(i.copy());return f;}
        public void replace(List<Item> incoming){
            Map<String,Boolean> seen=new HashMap<>();for(Item i:items)seen.put(i.id,i.read);
            items.clear();for(Item i:incoming){if(items.size()>=MAX_ITEMS)break;Item n=i.copy();n.read=Boolean.TRUE.equals(seen.get(n.id));items.add(n);}
        }
    }
    public static final class Item {
        public String id="",title="",body="",link="",date="";
        public boolean read;
        public Item copy(){Item i=new Item();i.id=id;i.title=title;i.body=body;i.link=link;i.date=date;i.read=read;return i;}
    }
    public RssData copy(){RssData d=new RssData();for(Feed f:feeds)d.feeds.add(f.copy());return d;}
    public static String bound(String value,int maximum){
        if(value==null)return "";int end=Math.min(value.length(),maximum);
        if(end>0&&end<value.length()&&Character.isHighSurrogate(value.charAt(end-1)))end--;
        return value.substring(0,end);
    }
}
