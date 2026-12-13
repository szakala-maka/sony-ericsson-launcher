package dev.k770.nativeui.activity;

import android.content.Intent;
import android.graphics.*;
import android.os.Bundle;
import dev.k770.nativeui.*;
import dev.k770.nativeui.imaging.NativeBrowserActivity;
import dev.k770.nativeui.media.SonyPlaybackService;
import java.io.IOException;
import java.util.*;
import static dev.k770.nativeui.SonyApp.*;

/** A foreground panel. The existing Sony application remains mounted underneath it. */
public final class ActivityMenu {
    private enum Page { CLOSED, TABS, MORE, MOVE, DELETE, PICKER, ANDROID, ALERT, NOTICE, ALERT_SETTINGS, RECENT }
    private static final String[] NAMES={"Bluetooth","Music player","RSS reader","TrackID™",
            "Demo tour","Calendar","Write new","Main menu"};
    private static final int[] ICONS={61016,61025,61077,61037,60111,58826,60510,61026};
    private static final String[] INTERNET={"Enter address","Search Internet","Bookmarks"};
    private static final int[] WEB_ICONS={61064,60234,58926};
    private static final int[] SELECTED={61049,61061,61054,61044};
    private static final int[] NORMAL={61046,61058,61051,61041};
    private static final int[] X={13,51,99,137};
    private final SonyUi ui;
    private final NativeLauncherActivity host;
    private final EventFeed feed;
    private final Paint paint=new Paint();
    private EventFeed.Snapshot events=new EventFeed.Snapshot(-1,0,-1,0);
    private final ShortcutList shortcuts;
    private final RecentApps recent;
    private AlertSettings settings;
    private final AppAlertService.Listener appListener=this::appEvents;
    private Map<String,Integer> counts=Collections.emptyMap();
    private final List<NativeAndroidBridge.App> eventApps=new ArrayList<>();
    private boolean listening;
    private int appTotal;
    private long focusTime;
    private String panning="";
    private final Map<String,String> defaults=new HashMap<>();
    private final Map<String,NativeAndroidBridge.App> apps=new LinkedHashMap<>();
    private NativeNavigation picker;
    private Page page=Page.CLOSED;
    private final int[] rows=new int[4];
    private int tab,option,destination,appIndex;
    private String notice="";
    private boolean running;
    public ActivityMenu(SonyUi ui){
        this.ui=ui;host=(NativeLauncherActivity)ui.activity;
        feed=new EventFeed(host,this::events);
        recent=new RecentApps(ui,()->{page=Page.TABS;ui.invalidate();},this::hide);
        shortcuts=new ShortcutList(SonyEventsApp.prefs(host));
        for(NativeNavigation.ProfileDecision d:host.navigation().profileDecisions())
            if(d.included&&Arrays.asList(ShortcutList.ORIGINAL).contains(d.entryId))
                defaults.putIfAbsent(d.entryId,"menu:"+d.entryPath);
    }
    public void start(){
        listening=true;feed.start();
        AppAlertService.subscribe(host,appListener);
        if(visible())refresh();
        if(page==Page.RECENT)recent.refresh();
        if(settings!=null)settings.resume();
    }
    public void stop(){
        listening=false;AppAlertService.unsubscribe(appListener);
        feed.stop();events=new EventFeed.Snapshot(-1,0,-1,0);
        eventApps.clear();counts=Collections.emptyMap();appTotal=0;
        panning="";
    }
    public void destroy(){stop();recent.close();feed.destroy();}
    public boolean visible(){return page!=Page.CLOSED;}
    public void hide(){
        page=Page.CLOSED;picker=null;settings=null;recent.close();
        apps.clear();panning="";ui.invalidate();
    }
    private void refresh(){
        running=SonyPlaybackService.running()&&!"media".equals(activeId());
        boolean load=page==Page.ANDROID;
        for(int i=0;i<shortcuts.size();i++)load|=shortcuts.get(i).startsWith("app:");
        if(load)loadApps();
        clamp();
    }
    private void loadApps(){
        apps.clear();for(NativeAndroidBridge.App app:host.shortcutApps())apps.put(app.componentId,app);
        appIndex=Math.max(0,Math.min(appIndex,apps.size()-1));
    }
    public void show(){
        settings=null;recent.close();tab=2;Arrays.fill(rows,0);page=Page.TABS;refresh();feed.read();ui.invalidate();
    }
    private void events(EventFeed.Snapshot value,boolean arrival){
        events(value,arrival,host.hasWindowFocus());
    }
    void events(EventFeed.Snapshot value,boolean arrival,boolean focused){
        String focus=eventFocus();
        events=value;
        updateEvents(focus,arrival,focused,false);
    }
    public int texts(){return Math.max(0,events.texts);}
    public int missed(){return Math.max(0,events.missed);}
    public int appAlerts(){return appTotal;}
    public int badge(String packageName){return counts.getOrDefault(packageName,0);}
    private int groups(){return (events.texts>0?1:0)+(events.missed>0?1:0);}
    private String eventFocus(){
        if(tab!=0||page!=Page.TABS||rows[0]>=count())return "";
        return eventId(rows[0]);
    }
    private String eventId(int row){
        return row<groups()?(sms(row)?"#sms":"#calls"):eventApps.get(row-groups()).componentId;
    }
    void appEvents(Map<String,Integer> incoming,boolean arrival){
        if(!listening)return;
        String focus=eventFocus();
        if(!incoming.keySet().equals(counts.keySet())){
            eventApps.clear();
            // The same package can expose several aliases. Use the same first
            // launchable component and label as the Android alerts chooser.
            Set<String> pending=new HashSet<>(incoming.keySet());
            if(!pending.isEmpty())for(NativeAndroidBridge.App app:host.shortcutApps()){
                if(pending.remove(app.packageName))eventApps.add(app);
            }
        }
        counts=incoming;
        appTotal=0;
        for(NativeAndroidBridge.App app:eventApps)appTotal+=badge(app.packageName);
        boolean interrupt=arrival&&appTotal>0&&SonyEventsApp.prefs(host).getBoolean("alert-interrupt",false);
        updateEvents(focus,interrupt,host.hasWindowFocus(),true);
    }
    private void updateEvents(String focus,boolean arrival,boolean focused,boolean android){
        if(!focus.isEmpty()){
            int index=0;
            while(index<count()&&!focus.equals(eventId(index)))index++;
            // Never redirect Select to a neighbour if the highlighted event vanishes.
            if(index<count())rows[0]=index;
            else if(count()>0)message("Events changed");
        }
        if(!visible()&&arrival&&focused&&host.eventsAllowed()&&host.activeApp()==null&&host.options()==null
                &&host.number().isEmpty()&&host.helpText().isEmpty()&&host.navigation().screen()==NativeNavigation.Screen.HOME
                &&!host.isFinishing()){
            show();tab=0;
            if(android||SonyEventsApp.popup(host))page=Page.ALERT;
        }
        if(visible()){
            clamp();
            if(page==Page.ALERT&&eventCount()==0)hide();
        }
        ui.invalidate();
    }
    private String activeId(){return host.activeApp()==null?"":host.activeApp().appId();}
    private int eventCount(){return texts()+missed()+appTotal;}
    private int count(){
        switch(tab){
            case 0:return groups()+eventApps.size();
            case 1:return (host.activeApp()==null?0:1)+(running?1:0);
            case 2:return shortcuts.size()+1;
            default:return INTERNET.length;
        }
    }
    private void clamp(){rows[tab]=Math.max(0,Math.min(rows[tab],count()-1));}
    private String title(){
        return tab==0?"New events("+eventCount()+")":tab==1?"Running apps":tab==2?"My shortcuts":"Internet";
    }
    private String label(OriginalMenu.Entry entry){
        if(entry!=null)try{return host.originalView.entryName(entry);}catch(IOException ignored){}
        return "Unavailable";
    }
    private OriginalMenu.Entry target(String key){
        return key.startsWith("menu:")?host.navigation().entryAtPath(key.substring(5)):null;
    }
    private int original(String key){return Arrays.asList(ShortcutList.ORIGINAL).indexOf(key);}
    private String shortcutLabel(String key){
        int n=original(key);if(n>=0)return NAMES[n];
        if(key.startsWith("app:")){
            NativeAndroidBridge.App app=apps.get(key.substring(4));
            return app==null?"Unavailable":app.label;
        }
        return label(target(key));
    }
    private Bitmap shortcutIcon(String key)throws IOException{
        OriginalMenu.Entry entry=target(key);
        if(entry!=null){
            if("MenuItem_SetTemporaryAlarm".equals(entry.id()))return ui.artwork.icon(58729);
            for(String position:new String[]{"shortcut","left"})for(OriginalMenu.Icon icon:entry.icons()){
                if(!position.equals(icon.position())||!"internal".equals(icon.source()))continue;
                Bitmap image=ui.artwork.icon(icon.identifier());
                if(image.getWidth()<=25&&image.getHeight()<=25)return image;
            }
        }
        int n=original(key);return ui.artwork.icon(n<0?61026:ICONS[n]);
    }
    private boolean sms(int i){return i==0&&events.texts>0;}
    private String activeLabel(){
        switch(activeId()){
            case "demo":return "Demo tour";
            case "media":return "Music player";
            case "files":return "File manager";
            case "events":return "New events";
            default:return activeId().substring(0,1).toUpperCase(Locale.ROOT)+activeId().substring(1);
        }
    }
    private String rowLabel(int i){
        switch(tab){
            case 0:return i>=groups()?eventApps.get(i-groups()).label:sms(i)?"Messages":"Missed calls";
            case 1:return i==0&&host.activeApp()!=null?activeLabel():"Music player";
            case 2:return i==shortcuts.size()?"New shortcut":shortcutLabel(shortcuts.get(i));
            default:return INTERNET[i];
        }
    }
    private void select(){
        int i=rows[tab];
        if(i>=count())return;
        if(tab==2){
            if(i==shortcuts.size()){
                picker=host.newShortcutPicker();picker.openMain();page=Page.PICKER;return;
            }
            String key=shortcuts.get(i);hide();host.openShortcut(defaults.getOrDefault(key,key));
        }else if(tab==3){
            Intent intent=new Intent(host,NativeBrowserActivity.class).putExtra("entry","InternetServices")
                    .putExtra("section",new String[]{"address","search","bookmarks"}[i]);
            try{host.startActivity(intent);hide();}catch(RuntimeException missing){message("Browser unavailable");}
        }else if(tab==1){
            hide();
            if(i==0&&host.activeApp()!=null)return;
            if(SonyPlaybackService.running()){
                Bundle args=new Bundle();args.putBoolean("nowPlaying",true);host.openSonyApp("MediaPlayer",args);
            }
        }else if(i>=groups()){
            NativeAndroidBridge.App app=eventApps.get(i-groups());
            if(app.launch())hide();else message("App unavailable");
        }else{
            hide();Bundle args=new Bundle();args.putBoolean("missed",true);
            host.openSonyApp(sms(i)?"Msg_Inbox":"Calls",args);
        }
    }
    private void message(String text){notice=text;page=Page.NOTICE;}
    private void add(String key){
        for(Map.Entry<String,String> item:defaults.entrySet())if(item.getValue().equals(key)){key=item.getKey();break;}
        int existing=shortcuts.find(key);
        if(existing>=0){rows[2]=existing;message("Shortcut already exists");}
        else if(shortcuts.add(key)){rows[2]=0;page=Page.TABS;}
        else message("Shortcut list full");
        picker=null;
    }
    public void key(int key,int unicode){
        boolean accept=key==LSK||key==SELECT;
        boolean vertical=key==UP||key==DOWN;
        boolean arrow=vertical||key==LEFT||key==RIGHT;
        int step=key==UP||key==LEFT?-1:1;
        switch(page){
            case CLOSED:return;
            case RECENT:recent.key(key);break;
            case ALERT_SETTINGS:
                if(!settings.key(key)){settings=null;page=Page.TABS;clamp();}
                break;
            case NOTICE:page=Page.TABS;break;
            case ALERT:
                if(accept&&eventCount()>0)page=Page.TABS;
                else hide();break;
            case DELETE:
                if(accept){shortcuts.remove(rows[2]);rows[2]=Math.max(0,Math.min(rows[2],shortcuts.size()-1));page=Page.TABS;}
                else if(key==BACK||key==RSK)page=Page.TABS;
                break;
            case MOVE:
                if(vertical)destination=Math.floorMod(destination+step,shortcuts.size());
                else if(accept){shortcuts.move(rows[2],destination);rows[2]=destination;page=Page.TABS;}
                else if(key==BACK||key==RSK)page=Page.TABS;
                break;
            case MORE:
                if(vertical)option=1-option;
                else if(accept){page=option==0?Page.DELETE:Page.MOVE;destination=rows[2];}
                else if(key==BACK||key==RSK)page=Page.TABS;
                break;
            case ANDROID:
                if(key==BACK||key==RSK)page=Page.TABS;
                else if(!apps.isEmpty()){
                    if(arrow)appIndex=Math.floorMod(appIndex+step*(vertical?1:7),apps.size());
                    if(accept)add("app:"+new ArrayList<>(apps.keySet()).get(appIndex));
                }
                break;
            case PICKER:
                boolean main=picker.screen()==NativeNavigation.Screen.MAIN;
                if(key==BACK){if(main)page=Page.TABS;else picker.back();}
                else if(arrow)picker.move(step*(main&&vertical?3:1));
                else if(main&&key==CLEAR&&shortcuts.find("main")<0)add("main");
                else if(main&&unicode>0&&"123456789*0#".indexOf(unicode)>=0)
                    picker.selectIndex("123456789*0#".indexOf(unicode));
                else if(accept&&picker.availableMenus().size()==1)picker.openChildMenu(0);
                else if((accept||key==RSK)&&picker.selectedEntry()!=null)add("menu:"+picker.selectedEntry().xml.path);
                break;
            case TABS:
                if(key==BACK)hide();
                else if(key==LEFT||key==RIGHT){tab=Math.floorMod(tab+step,4);clamp();}
                else if(vertical&&count()>0)rows[tab]=Math.floorMod(rows[tab]+step,count());
                else if(accept)select();
                else if(key==RSK&&tab==0){settings=new AlertSettings(ui);page=Page.ALERT_SETTINGS;}
                else if(key==RSK&&tab==1){recent.open();page=Page.RECENT;}
                else if(tab==2&&rows[2]<shortcuts.size()){
                    if(key==RSK){option=0;page=Page.MORE;}
                    else if(key==CLEAR)page=Page.DELETE;
                }else if(tab==2&&key==RSK){page=Page.ANDROID;appIndex=0;loadApps();}
                break;
        }
        ui.invalidate();
    }
    public Bundle save(){
        Bundle out=new Bundle();out.putInt("tab",tab);out.putIntArray("rows",rows.clone());
        out.putString("page",page.name());out.putInt("option",option);out.putInt("destination",destination);
        if(page==Page.ALERT_SETTINGS)out.putBundle("alert-settings",settings.save());
        if(page==Page.PICKER)out.putString("picker",picker.saveState());
        if(page==Page.ANDROID&&!apps.isEmpty())out.putString("component",new ArrayList<>(apps.keySet()).get(appIndex));
        return out;
    }
    public void restore(Bundle state){
        show();tab=state.getInt("tab");int[] saved=state.getIntArray("rows");
        if(saved!=null&&saved.length==4)System.arraycopy(saved,0,rows,0,4);
        page=Page.valueOf(state.getString("page","TABS"));
        option=state.getInt("option");destination=state.getInt("destination");
        if(page==Page.RECENT)recent.open();
        if(page==Page.ALERT_SETTINGS){
            settings=new AlertSettings(ui);settings.restore(state.getBundle("alert-settings"));
        }
        if(page==Page.PICKER){picker=host.newShortcutPicker();picker.restoreState(state.getString("picker"));}
        if(page==Page.ANDROID){loadApps();appIndex=Math.max(0,new ArrayList<>(apps.keySet()).indexOf(state.getString("component")));}
        if(page==Page.NOTICE||page==Page.ALERT||page==Page.DELETE||page==Page.MOVE||page==Page.MORE)page=Page.TABS;
        clamp();
    }
    private void bitmap(Canvas c,String key,int x,int y,int w,int h)throws IOException{
        c.drawBitmap(ui.firmwareSized(key,w,h),x,y,null);
    }
    private void line(Canvas c,int x,int y,int w,int color){
        paint.setColor(color);c.drawRect(x,y,x+w,y+1,paint);
    }
    private void drawTabs(Canvas c)throws IOException{
        Bitmap window=ui.artwork.themeImage("Home_screen_image");
        // Some THMs supply the whole content plane including transparent margins.
        // Centre that plane between the bars once. VanillaGlow supplies the window alone.
        boolean full=window.getWidth()==240&&(window.getHeight()==266||window.getHeight()==262);
        int clip=c.save();
        c.clipRect(0,28,240,290);
        int tint=ui.artwork.themedColor("Popup_dim",0xffffffff);
        c.drawColor(tint==0xffffffff?0x65d8e8d8:0x65000000|(tint&0x00ffffff));
        if(full)c.drawBitmap(window,0,28+(262-window.getHeight())/2,null);
        else bitmap(c,"Home_screen_image",13,40,213,235);
        c.restoreToCount(clip);
        bitmap(c,"Home_screen_tab_image",19,44,203,68);
        for(int i=0;i<4;i++)if(i!=tab){
            if(full)bitmap(c,"Home_screen_tab_unselected_image",11+48*i,44,48,33);
            else bitmap(c,"Home_screen_tab_unselected_image",13+48*i,46,48,30);
            c.drawBitmap(ui.artwork.icon(NORMAL[i]),15+48*i,46,null);
        }
        if(full)bitmap(c,"Home_screen_tab_selected_image",X[tab]-2,44,69,39);
        else bitmap(c,"Home_screen_tab_selected_image",X[tab],46,68,34);
        c.drawBitmap(ui.artwork.icon(SELECTED[tab]),X[tab]+1,46,null);
        ui.centered(c,title(),102,23,ui.artwork.color("Home_screen_tab_text"));
        int n=count(),selected=rows[tab],ink=ui.artwork.color("Home_screen_text");
        if(n==0){
            if(tab==0)line(c,71,129,118,ink);
            else ui.text(c,"No running apps",25,142,25,ink);
            ui.softkeys(c,"",tab==0?"Android":"Recent");return;
        }
        boolean add=tab==2&&selected==shortcuts.size();
        int first=Math.max(0,selected-(add?2:tab==2?3:4)),x=tab==3&&!full?9:18;
        for(int i=first;i<Math.min(n,first+5);i++){
            int y=118+(i-first)*31;
            boolean last=tab==2&&i==shortcuts.size(),focus=selected==i;
            if(last&&!add){line(c,64,y+16,104,ink);break;}
            if(last){line(c,64,y+16,104,ink);y+=31;line(c,64,y+47,104,ink);}
            if(focus)bitmap(c,"Home_screen_highlight_small_image",full?18:x+9,y,full?197:176,33);
            int color=focus?ui.artwork.color("Home_screen_highlight_text"):ink;
            if(last){ui.text(c,"New shortcut",46,y+24,25,color);break;}
            int activeIcon="demo".equals(activeId())?60111:"messages".equals(activeId())?60510:"media".equals(activeId())?61025:61026;
            int id=tab==3?WEB_ICONS[i]:tab==1?(i==0&&host.activeApp()!=null?activeIcon:61025):i>=groups()?61026:sms(i)?60836:58866;
            c.drawBitmap(tab==2?shortcutIcon(shortcuts.get(i)):ui.artwork.icon(id),x,y+4,null);
            int edge=217, size=25;
            if(tab==0){
                // Counts stay readable when the selected app name scrolls.
                size=22;edge=full?211:200;
                int value=i>=groups()?badge(eventApps.get(i-groups()).packageName):sms(i)?texts():missed();
                String suffix="("+value+")";
                paint.setTypeface(ui.artwork.regular);paint.setTextSize(size);
                edge-=(int)Math.ceil(paint.measureText(suffix));
                ui.text(c,suffix,edge,y+24,size,color);edge-=4;
            }
            int save=c.save();c.clipRect(x+27,y,edge,y+32);
            String label=rowLabel(i);
            int pan=0;
            if(focus){
                String token=tab+"-"+i+"-"+label;
                long now=ui.motionTime();
                if(!token.equals(panning)){panning=token;focusTime=now;}
                paint.setTypeface(ui.artwork.regular);paint.setTextSize(size);
                int extra=(int)Math.ceil(paint.measureText(label))-(edge-x-27);
                if(extra>0&&now>=0&&focusTime>=0){
                    long cycle=Math.max(0,now-focusTime)%(2000+extra*30);
                    pan=Math.min(extra,(int)Math.max(0,cycle-1000)/30);
                }
            }
            ui.text(c,label,x+27-pan,y+24,size,color);c.restoreToCount(save);
        }
        if(tab==3)line(c,55,227,104,ink);
        if(n>5){
            paint.setColor(ui.artwork.color("Home_screen_scrollbar_background"));
            c.drawRect(217,113,226,271,paint);
            int height=Math.max(10,156*5/(n+1)),top=114+(156-height)*selected/(n-1);
            paint.setColor(ui.artwork.color("Home_screen_scrollbar_slider"));c.drawRect(218,top,225,top+height,paint);
        }
        ui.softkeys(c,add?"Add":"Select",tab==0?"Android":tab==1?"Recent":tab!=2?"":add?"Android":"More");
    }
    private void move(Canvas c)throws IOException{
        bitmap(c,"Popup_image",13,41,214,234);
        bitmap(c,"Popup_title_image",23,44,195,36);
        ui.centered(c,"Move shortcut",68,23,ui.artwork.color("Popup_title_text"));
        List<String> order=new ArrayList<>();
        for(int i=0;i<shortcuts.size();i++)order.add(shortcuts.get(i));
        order.add(destination,order.remove(rows[2]));
        int first=Math.max(0,destination-5);
        for(int i=first;i<Math.min(order.size(),first+6);i++){
            int y=86+(i-first)*31;
            if(i==destination)bitmap(c,"Popup_highlight_image",27,y,176,33);
            c.drawBitmap(shortcutIcon(order.get(i)),18,y+4,null);
            int save=c.save();c.clipRect(45,y,217,y+32);
            ui.text(c,shortcutLabel(order.get(i)),45,y+24,25,ui.artwork.color(i==destination?"Popup_highlight_text":"Popup_text"));
            c.restoreToCount(save);
        }
        if(order.size()>6){
            paint.setColor(ui.artwork.color("Popup_scrollbar_background"));c.drawRect(217,81,226,272,paint);
            int h=189*6/order.size(),y=82+(189-h)*first/(order.size()-6);
            paint.setColor(ui.artwork.color("Popup_scrollbar_slider"));c.drawRect(218,y,225,y+h,paint);
        }
        ui.softkeys(c,"OK","");
    }
    public void draw(Canvas c)throws IOException{
        if(page==Page.RECENT||page==Page.ALERT_SETTINGS){
            int saved=c.save();
            try{
                c.clipRect(0,28,240,320);
                if(page==Page.RECENT)recent.draw(c);
                else{ui.background(c);settings.draw(c);}
            }finally{c.restoreToCount(saved);}
        }else if(page==Page.PICKER){
            if(picker.screen()==NativeNavigation.Screen.MAIN){
                host.originalView.drawShortcutDesktop(c,picker);
                if(shortcuts.find("main")<0){
                    paint.setColor(ui.artwork.themedColor("Popup",0xffeeebf7));c.drawRect(25,255,215,287,paint);
                    ui.centered(c,"C  Main menu",279,22,ui.artwork.color("Popup_text"));
                }
            }
            else{
                List<String> names=new ArrayList<>();
                for(OriginalMenu.Entry e:picker.entries())names.add(label(e));
                ui.background(c);ui.list(c,label(picker.currentOwner()),names,picker.selectedIndex(),"Select","Shortcut");
            }
        }else if(page==Page.ANDROID){
            List<String> names=new ArrayList<>();
            for(NativeAndroidBridge.App app:apps.values())names.add(app.label);
            ui.background(c);ui.list(c,"Android apps",names,appIndex,"Shortcut","Back");
        }else if(page==Page.DELETE)ui.areaDelete(c,shortcutLabel(shortcuts.get(rows[2])));
        else if(page==Page.MOVE)move(c);
        else if(page==Page.NOTICE||page==Page.ALERT){
            bitmap(c,"Popup_image",13,41,214,234);
            ui.centered(c,page==Page.ALERT?"New events("+eventCount()+")":notice,156,19,ui.artwork.color("Popup_text"));
            ui.softkeys(c,page==Page.ALERT?"View":"OK",page==Page.ALERT?"Later":"");
        }else{
            drawTabs(c);
            if(page==Page.MORE){
                c.drawColor(0x60808080);paint.setColor(ui.artwork.color("Morelist_frame"));c.drawRect(28,219,240,290,paint);
                paint.setColor(ui.artwork.color("Morelist"));c.drawRect(29,220,239,289,paint);
                bitmap(c,"Morelist_highlight_image",41,225+31*option,176,33);
                for(int i=0;i<2;i++)ui.text(c,i==0?"Delete":"Move",33,249+31*i,25,
                        ui.artwork.color(i==option?"Morelist_highlight_text":"Morelist_text"));
                ui.softkeys(c,"Select","");
            }
        }
    }
}
