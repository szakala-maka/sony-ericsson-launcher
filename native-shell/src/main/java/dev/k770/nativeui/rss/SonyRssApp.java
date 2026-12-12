package dev.k770.nativeui.rss;

import android.content.Intent;
import android.graphics.Canvas;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import dev.k770.nativeui.SonyApp;
import dev.k770.nativeui.SonyEditor;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** Native RSS_Reader surface. Only Refresh performs network access. */
public final class SonyRssApp implements SonyApp {
    private enum Page {FEEDS, OPTIONS, ITEMS, ITEM, ITEM_OPTIONS, NAME, URL, SYMBOLS, DELETE, INFORMATION, SETTINGS, NETWORK, NOTICE, BUSY}
    private static final List<String> SYMBOLS=Arrays.asList("/",":",".","-","_","?","=","&","%","+","#","~","*");
    private final SonyUi ui;
    private final SonyEditor editor=new SonyEditor();
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ThreadPoolExecutor worker=new ThreadPoolExecutor(1,1,0,TimeUnit.MILLISECONDS,new ArrayBlockingQueue<Runnable>(1),r->{Thread t=new Thread(r,"sony-rss");t.setDaemon(true);return t;});
    private RssStore store; // Only accessed by the single worker.
    private RssData data=new RssData();
    private Page page=Page.FEEDS,busyReturn=Page.FEEDS,noticeReturn=Page.FEEDS;
    private int feedRow,itemRow,option,scroll,editing=-1,epoch;
    private String draftName="",draftUrl="",notice="";
    private boolean active,destroyed,readOnly;
    private Future<?> pending;
    private RssHttp.Cancellation cancellation;

    public SonyRssApp(SonyUi ui){this.ui=ui;}
    @Override public String appId(){return "rss";}
    @Override public boolean open(String originalEntryId,Bundle arguments){
        if(!"RSS_Reader".equals(originalEntryId))return false;
        cancel();active=true;page=Page.FEEDS;feedRow=itemRow=option=scroll=0;editing=-1;editor.set("");load(Page.FEEDS);return true;
    }
    @Override public void resume(){if(!active&&!destroyed){active=true;load(page==Page.BUSY?busyReturn:page);}}
    @Override public void pause(){active=false;cancel();if(page==Page.BUSY)page=busyReturn;}
    @Override public void destroy(){destroyed=true;pause();worker.shutdownNow();main.removeCallbacksAndMessages(null);}
    private void leave(){pause();ui.exit();}
    private void cancel(){epoch++;if(cancellation!=null)cancellation.cancel();cancellation=null;if(pending!=null)pending.cancel(true);pending=null;worker.purge();}
    private String t(String english){try{return ui.text(english);}catch(IOException missing){return english;}}
    private String title(){try{String s=ui.label("RSS_READER_MENU_TXT");return s==null||s.isEmpty()?"RSS reader":s;}catch(IOException missing){return "RSS reader";}}
    private int feedIndex(){return feedRow-1;}
    private RssData.Feed feed(){int index=feedIndex();return index<0||index>=data.feeds.size()?null:data.feeds.get(index);}
    private RssData.Item item(){RssData.Feed f=feed();int index=itemRow-1;return f==null||index<0||index>=f.items.size()?null:f.items.get(index);}
    private void clamp(){
        if(page==Page.BUSY)return;
        feedRow=data.feeds.isEmpty()?0:Math.max(1,Math.min(feedRow,data.feeds.size()));RssData.Feed f=feed();itemRow=Math.max(0,Math.min(itemRow,f==null?0:f.items.size()));
        if((page==Page.INFORMATION||page==Page.ITEMS||page==Page.ITEM||page==Page.ITEM_OPTIONS||page==Page.DELETE)&&f==null)page=Page.FEEDS;
        if((page==Page.ITEM||page==Page.ITEM_OPTIONS)&&item()==null)page=f==null?Page.FEEDS:Page.ITEMS;
        if(page==Page.NETWORK)option=Math.min(option,1);
        if(page==Page.OPTIONS)option=Math.min(option,options().size()-1);
        if(page==Page.ITEM_OPTIONS)option=Math.min(option,itemOptions().size()-1);
        if(page==Page.SYMBOLS)option=Math.min(option,SYMBOLS.size()-1);
        if((page==Page.NAME||page==Page.URL||page==Page.SYMBOLS)&&editing>=data.feeds.size()){page=Page.FEEDS;editing=-1;}
    }
    private static final List<String> NETWORKS=Arrays.asList("Home network","Any network");
    private List<String> options(){
        return feed()==null?Arrays.asList("New feed","Settings"):
            Arrays.asList("Update now","Schedule update","Delete","Information","New feed","Update all","Settings","Edit subscription");
    }
    private android.content.SharedPreferences preferences(){
        return ui.activity.getSharedPreferences("rss-settings",0);
    }
    private boolean anyNetwork(){return preferences().getBoolean("allow-roaming",false);}
    private String information(){
        RssData.Feed f=feed();
        String date=f.refreshed==0?t("Update not available"):
            new java.text.SimpleDateFormat("dd-MMM-yyyy HH:mm",java.util.Locale.ENGLISH).format(new java.util.Date(f.refreshed));
        long bytes=0;
        for(RssData.Item i:f.items)bytes+=(i.title+i.body).getBytes(java.nio.charset.StandardCharsets.UTF_8).length;
        return t("Title")+": "+f.name+"\n"+t("Address")+":\n"+f.url+"\n"+t("Last updated")+": "+date+"\n"+t("Size")+": "+((bytes+1023)/1024)+"kb";
    }
    private void drawFeeds(Canvas c)throws IOException{
        List<String> rows=new ArrayList<>();
        for(RssData.Feed f:data.feeds){
            int unread=0;for(RssData.Item i:f.items)if(!i.read)unread++;
            rows.add(f.name+(unread==0?"":" ("+unread+")"));
        }
        if(rows.isEmpty())ui.list(c,title(),Arrays.asList(t("New feed")),0,t("Add"),t("More"));
        else ui.rssFeeds(c,title(),rows,feedIndex(),feed().refreshed==0?t("Update not available"):
            java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT,java.text.DateFormat.SHORT).format(new java.util.Date(feed().refreshed)),
            t("Update"),t("More"));
    }
    private List<String> itemOptions(){return item()!=null&&!item().link.isEmpty()?Arrays.asList("Open link","Mark unread"):Arrays.asList("Mark unread");}
    private List<String> translated(List<String> labels){List<String> out=new ArrayList<>();for(String s:labels)out.add(t(s));return out;}
    @Override public void draw(Canvas c)throws IOException {
        clamp();
        switch(page){
            case BUSY:ui.message(c,title(),t("Please wait"),0,"",t("Cancel"));break;
            case FEEDS:drawFeeds(c);break;
            case OPTIONS:drawFeeds(c);ui.messageMore(c,translated(options()),option,t("Select"),"");break;
            case INFORMATION:ui.message(c,t("Information"),information(),scroll,t("OK"),"");break;
            case SETTINGS:ui.settingsPairs(c,t("Settings"),Arrays.asList(t("Allow connection")),
                    Arrays.asList(t(NETWORKS.get(anyNetwork()?1:0))),0,t("Select"),t("Info"));break;
            case NETWORK:ui.rssNetworks(c,t("Settings"),translated(NETWORKS),option,anyNetwork()?1:0,t("Select"));break;
            case ITEMS:{
                List<String> rows=new ArrayList<>();rows.add(t("Refresh"));for(RssData.Item i:feed().items)rows.add((i.read?"":"* ")+i.title);
                ui.list(c,feed().name,rows,itemRow,t(itemRow==0?"Refresh":"Read"),t("Back"));
                if(feed().items.isEmpty())ui.text(c,t("No cached items"),4,270,18,ui.artwork.color("Text"));break;
            }
            case ITEM:ui.message(c,item().title,article(),scroll,t("More"),t("Back"));break;
            case ITEM_OPTIONS:ui.list(c,t("More"),translated(itemOptions()),option,t("Select"),t("Back"));break;
            case NAME:ui.editor(c,t("Subscription name"),editor,t(editing<0?"Save":"Continue"),t("Cancel"));break;
            case URL:drawFeeds(c);ui.rssAddress(c,editor,t(editing<0?"Go to":"Save"),t("More"));break;
            case SYMBOLS:ui.list(c,t("Insert symbol"),SYMBOLS,option,t("Insert"),t("Back"));break;
            case DELETE:ui.message(c,title(),t("Delete subscription?")+"\n"+feed().name,0,t("Yes"),t("No"));break;
            case NOTICE:ui.message(c,title(),notice,scroll,t("OK"),t("Back"));break;
        }
    }
    private String article(){RssData.Item i=item();if(i==null)return "";return (i.date.isEmpty()?"":i.date+"\n\n")+(i.body.isEmpty()?t("No article text in this feed."):i.body)+(i.link.isEmpty()?"":"\n\n"+i.link);}
    private void moveScroll(int key,String text){if(key==UP)scroll=Math.max(0,scroll-1);else if(key==DOWN)scroll=Math.min(Math.max(0,ui.wrap(text,20,230).size()-9),scroll+1);}
    private void showNotice(String message,Page back){notice=RssData.bound(message,600);noticeReturn=back;page=Page.NOTICE;scroll=0;}
    private void more(){page=Page.OPTIONS;option=0;}
    @Override public boolean key(int key,int unicode,int repeat){
        if(destroyed)return true;if(key==END){leave();return true;}if(!active)return true;clamp();
        if(page==Page.BUSY){if(key==BACK||key==RSK){Page back=busyReturn;cancel();page=back;load(back);}return true;}
        boolean accept=key==LSK||key==SELECT,back=key==BACK||key==RSK;
        switch(page){
            case NOTICE:if(accept||back){page=noticeReturn;scroll=0;clamp();}else moveScroll(key,notice);break;
            case NAME:case URL:
                if(back&&!(page==Page.URL&&key==RSK)){editor.set("");page=Page.FEEDS;editing=-1;}
                else if(page==Page.URL&&(key==RSK||key==MENU||unicode=='*'&&repeat==0)){page=Page.SYMBOLS;option=0;}
                else if(accept&&repeat==0)acceptEditor();else editor.key(key,unicode,repeat);break;
            case SYMBOLS:
                if(key==UP)option=Math.max(0,option-1);else if(key==DOWN)option=Math.min(SYMBOLS.size()-1,option+1);
                else if(back)page=Page.URL;else if(accept){editor.key(0,SYMBOLS.get(option).charAt(0),0);page=Page.URL;}break;
            case FEEDS:
                if(key==UP)feedRow=Math.max(0,feedRow-1);else if(key==DOWN)feedRow=Math.min(data.feeds.size(),feedRow+1);
                else if(key==BACK)leave();else if(key==RSK||key==MENU)more();
                else if(key==CLEAR&&feed()!=null)page=Page.DELETE;
                else if(accept&&repeat==0){if(feedRow==0)edit(-1);else if(key==LSK)refresh(false);else {page=Page.ITEMS;itemRow=0;}}break;
            case OPTIONS:
                if(key==UP)option=Math.max(0,option-1);else if(key==DOWN)option=Math.min(options().size()-1,option+1);
                else if(back)page=Page.FEEDS;
                else if(accept&&repeat==0)switch(options().get(option)){
                    case "Update now":refresh(false);break;
                    case "Schedule update":showNotice("Scheduled updates are unavailable. Use Update now or Update all.",Page.OPTIONS);break;
                    case "Delete":page=Page.DELETE;break;
                    case "Information":scroll=0;page=Page.INFORMATION;break;
                    case "New feed":edit(-1);break;
                    case "Update all":refresh(true);break;
                    case "Settings":page=Page.SETTINGS;break;
                    case "Edit subscription":edit(feedIndex());break;
                }break;
            case INFORMATION:
                if(back||accept){page=Page.FEEDS;scroll=0;}else moveScroll(key,information());break;
            case SETTINGS:
                if(key==BACK)page=Page.FEEDS;
                else if(key==RSK)showNotice("Home network blocks feed updates while roaming. Any network allows roaming data charges.",Page.SETTINGS);
                else if(accept&&repeat==0){option=anyNetwork()?1:0;page=Page.NETWORK;}break;
            case NETWORK:
                if(back)page=Page.SETTINGS;
                else if(key==UP||key==DOWN)option=1-option;
                else if(accept&&repeat==0){preferences().edit().putBoolean("allow-roaming",option==1).apply();page=Page.SETTINGS;}break;
            case ITEMS:
                if(key==UP)itemRow=Math.max(0,itemRow-1);else if(key==DOWN)itemRow=Math.min(feed().items.size(),itemRow+1);
                else if(back)page=Page.FEEDS;else if(key==MENU)more();else if(accept&&repeat==0){if(itemRow==0)refresh(false);else openItem();}break;
            case ITEM:
                if(back){page=Page.ITEMS;scroll=0;}else if(accept||key==MENU){page=Page.ITEM_OPTIONS;option=0;}else moveScroll(key,article());break;
            case ITEM_OPTIONS:
                if(key==UP)option=Math.max(0,option-1);else if(key==DOWN)option=Math.min(itemOptions().size()-1,option+1);
                else if(back)page=Page.ITEM;else if(accept){if(itemOptions().get(option).equals("Open link"))openLink();else markUnread();}break;
            case DELETE:
                if(back)page=Page.FEEDS;else if(accept&&writable()){RssData next=data.copy();next.feeds.remove(feedIndex());save(next,Page.FEEDS);}break;
            default:break;
        }
        ui.invalidate();return true;
    }
    private boolean writable(){if(!readOnly)return true;showNotice("Stored RSS data could not be read. It has been preserved; no changes were saved.",Page.FEEDS);return false;}
    private void edit(int index){
        if(!writable())return;if(index<0&&data.feeds.size()>=RssData.MAX_FEEDS){showNotice("Subscription limit reached (10). Delete an unused subscription.",Page.FEEDS);return;}
        editing=index;draftName="";draftUrl="";
        if(index<0){editor.maximum=RssData.MAX_URL;editor.numeric=false;editor.set("www.");page=Page.URL;return;}
        editor.maximum=RssData.MAX_TITLE;editor.numeric=false;editor.set(index<0?"":data.feeds.get(index).name);page=Page.NAME;
    }
    private void acceptEditor(){
        editor.commit();
        if(page==Page.NAME){
            String name=RssParser.plain(editor.text);if(name.isEmpty()){showNotice("Enter a subscription name.",Page.NAME);return;}
            draftName=RssData.bound(name,RssData.MAX_TITLE);
            if(editing<0){storeFeed(draftUrl);return;}
            editor.maximum=RssData.MAX_URL;editor.set(editing<0?"https://":data.feeds.get(editing).url);page=Page.URL;return;
        }
        try{
            String address=editor.text.trim();
            if(address.equalsIgnoreCase("www.")||address.isEmpty())throw new IOException("Enter a feed address.");
            String url=RssUrls.require(address.contains("://")?address:"https://"+address);for(int i=0;i<data.feeds.size();i++)if(i!=editing&&data.feeds.get(i).url.equals(url)){showNotice("This address is already subscribed.",Page.URL);return;}
            if(editing<0){
                draftUrl=url;editor.maximum=RssData.MAX_TITLE;
                editor.set(RssData.bound(java.net.URI.create(url).getHost(),RssData.MAX_TITLE));page=Page.NAME;return;
            }
            storeFeed(url);
        }catch(IOException invalid){showNotice(invalid.getMessage(),Page.URL);}
    }
    private void storeFeed(String url){
            if(url.isEmpty()){showNotice("Enter a feed address.",Page.FEEDS);return;}
            RssData next=data.copy();RssData.Feed f;
            if(editing<0){f=new RssData.Feed();next.feeds.add(f);feedRow=next.feeds.size();}
            else {f=next.feeds.get(editing);if(!f.url.equals(url)){f.items.clear();f.refreshed=0;}feedRow=editing+1;}
            f.name=draftName;f.url=url;itemRow=0;save(next,Page.ITEMS);
    }
    private void openItem(){
        if(item()==null)return;scroll=0;if(item().read){page=Page.ITEM;return;}
        if(!writable())return;RssData next=data.copy();next.feeds.get(feedIndex()).items.get(itemRow-1).read=true;save(next,Page.ITEM);
    }
    private void markUnread(){if(!writable()||item()==null)return;RssData next=data.copy();next.feeds.get(feedIndex()).items.get(itemRow-1).read=false;save(next,Page.ITEMS);}
    @SuppressWarnings("deprecation")
    private java.net.HttpURLConnection connect(java.net.URL url)throws IOException{
        android.net.ConnectivityManager cm=ui.activity.getSystemService(android.net.ConnectivityManager.class);
        android.net.Network network=cm==null?null:cm.getActiveNetwork();
        if(network==null)throw new IOException("No network available.");
        if(!anyNetwork()){
            boolean home;
            if(android.os.Build.VERSION.SDK_INT>=28){
                android.net.NetworkCapabilities caps=cm.getNetworkCapabilities(network);
                home=caps!=null&&caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_NOT_ROAMING);
            }else{
                android.net.NetworkInfo info=cm.getNetworkInfo(network);
                home=info!=null&&!info.isRoaming();
            }
            if(!home)throw new IOException("Home network required. Check Allow connection in RSS settings.");
        }
        return (java.net.HttpURLConnection)network.openConnection(url);
    }
    private void refresh(boolean all){
        if(feed()==null||!writable())return;
        final int index=feedIndex();final RssData next=data.copy();itemRow=0;
        submit((s,c)->{
            for(int i=0;i<next.feeds.size();i++){
                if(!all&&i!=index)continue;
                c.check();RssData.Feed f=next.feeds.get(i);
                RssParser.Result fetched=RssHttp.fetch(f.url,c,System::nanoTime,this::connect);
                c.check();f.replace(fetched.items);f.refreshed=System.currentTimeMillis();
            }
            c.check();s.save(next);return next;
        },all?Page.FEEDS:Page.ITEMS,page==Page.ITEMS?Page.ITEMS:Page.FEEDS,false);
    }
    private void openLink(){
        if(item()==null)return;
        try{
            String url=RssUrls.require(item().link);
            Intent intent=new Intent();intent.setClassName(ui.activity,"dev.k770.nativeui.imaging.NativeBrowserActivity");intent.putExtra("entry","InternetServices");intent.putExtra("url",url);
            page=Page.ITEM;ui.activity.startActivity(intent);
        }catch(IOException|RuntimeException unavailable){showNotice("This link could not be opened.",Page.ITEM);}
    }
    private interface Job{RssData run(RssStore store,RssHttp.Cancellation token)throws IOException;}
    private void load(Page destination){submit((s,c)->s.load(),destination,Page.FEEDS,true);}
    private void save(RssData next,Page destination){if(writable())submit((s,c)->{c.check();s.save(next);return next;},destination,page,false);}
    private void submit(Job job,Page destination,Page failureReturn,boolean loading){
        if(destroyed||!active)return;cancel();final int generation=epoch;final RssHttp.Cancellation token=new RssHttp.Cancellation();cancellation=token;
        busyReturn=failureReturn==Page.BUSY?Page.FEEDS:failureReturn;page=Page.BUSY;ui.invalidate();
        try{
            pending=worker.submit(()->{
                RssData result=null;String error=null;
                try{token.check();if(store==null)store=new RssStore(ui.activity.getApplicationContext());result=job.run(store,token);token.check();}
                catch(IOException bad){error=bad.getMessage()==null?"RSS operation failed.":bad.getMessage();}
                catch(RuntimeException bad){error="RSS operation failed. Existing data has been preserved.";}
                final RssData completed=result;final String failure=error;
                main.post(()->{
                    if(destroyed||!active||generation!=epoch)return;pending=null;cancellation=null;
                    if(failure!=null){if(loading)readOnly=true;showNotice(loading?"Stored RSS data could not be read. It has been preserved.":failure,failureReturn);}
                    else {data=completed;if(loading)readOnly=false;page=destination;clamp();}
                    ui.invalidate();
                });
            });
        }catch(java.util.concurrent.RejectedExecutionException busy){showNotice("RSS worker is busy. Try again.",failureReturn);ui.invalidate();}
    }
    @Override public Bundle save(){
        Bundle b=new Bundle();b.putString("page",(page==Page.BUSY?busyReturn:page).name());b.putString("noticeReturn",noticeReturn.name());b.putString("notice",notice);
        b.putInt("feed",feedRow);b.putInt("item",itemRow);b.putInt("option",option);b.putInt("scroll",scroll);b.putInt("editing",editing);b.putString("draftName",draftName);b.putString("draftUrl",draftUrl);b.putBundle("editor",editor.save());return b;
    }
    @Override public void restore(Bundle b){
        pause();if(b==null)return;page=parsePage(b.getString("page","FEEDS"));noticeReturn=parsePage(b.getString("noticeReturn","FEEDS"));notice=RssData.bound(b.getString("notice",""),600);
        feedRow=Math.max(0,b.getInt("feed"));itemRow=Math.max(0,b.getInt("item"));option=Math.max(0,Math.min(SYMBOLS.size()-1,b.getInt("option")));scroll=Math.max(0,Math.min(2000,b.getInt("scroll")));editing=Math.max(-1,Math.min(RssData.MAX_FEEDS-1,b.getInt("editing",-1)));
        draftUrl=RssData.bound(b.getString("draftUrl",""),RssData.MAX_URL);draftName=RssData.bound(b.getString("draftName",""),RssData.MAX_TITLE);editor.restore(b.getBundle("editor"));editor.maximum=page==Page.NAME?RssData.MAX_TITLE:RssData.MAX_URL;editor.numeric=false;if(editor.text.length()>editor.maximum)editor.set(RssData.bound(editor.text,editor.maximum));
    }
    private static Page parsePage(String name){try{Page p=Page.valueOf(name);return p==Page.BUSY?Page.FEEDS:p;}catch(IllegalArgumentException|NullPointerException invalid){return Page.FEEDS;}}
}
