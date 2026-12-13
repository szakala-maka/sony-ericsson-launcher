package dev.k770.nativeui;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.provider.Settings;
import dev.k770.nativeui.settings.SonyClock;
import android.view.MotionEvent;
import android.view.View;
import java.io.IOException;
import java.util.*;

/** Original LCD-coordinate native UI. No Android widgets or firmware execution in Sony screens. */
public final class NativeLauncherView extends View {
    public interface Host {
        default dev.k770.nativeui.idle.SonyIdleApp idle(){return null;}
        NativeNavigation navigation();
        List<NativeAndroidBridge.App> apps();
        int appSelection();
        String appFilter();
        default boolean appGrid(){return false;}
        default String appFolder(){return "";}
        default boolean appOptionsVisible(){return false;}
        default boolean favourite(String id){return false;}
        default boolean favouritesOnly(){return false;}
        List<String> options();
        int optionSelection();
        String number();
        SonyApp activeApp();
        String helpText();String helpTitle();int helpScroll();
        void left(); void right(); void activate(); void back();
        void touchEntry(int index);
    }
    public final NativeArtwork artwork;
    public final NativeChrome chrome;
    private final Host host;
    private final Bitmap frame=Bitmap.createBitmap(240,320,Bitmap.Config.ARGB_8888);
    private final Canvas lcd=new Canvas(frame);
    final Paint pixels=new Paint(),text=new Paint();
    private final int[] quantized=new int[240*320];
    private final long started=SystemClock.uptimeMillis();
    private int skinRevision=-1;
    private long skinStart;
    private long menuStart=-1,standbyStart=-1;
    private boolean flashDesktop;
    final MenuMotion motion=new MenuMotion();
    private final Paint badge=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint moving=new Paint(Paint.FILTER_BITMAP_FLAG);
    private final RectF targetBox=new RectF();
    private long frozenAnimation=-1, frozenTime=-1;
    private boolean running;
    private String renderError;
    private float scale=1,left,top;
    private int firstRow;
    private final Runnable tick=()->{if(running)invalidate();};

    public NativeLauncherView(Context context,Host host)throws IOException{
        this(context,host,new NativeArtwork(context),null);
    }
    public NativeLauncherView(Context context,Host host,NativeArtwork artwork,NativeChrome chrome)throws IOException{
        super(context);this.host=host;this.artwork=artwork;this.chrome=chrome==null?new NativeChrome(context,artwork):chrome;
        pixels.setFilterBitmap(false);pixels.setDither(false);text.setTypeface(artwork.regular);
        text.setAntiAlias(true);text.setSubpixelText(false);text.setDither(false);
        text.setFontFeatureSettings("kern=0,liga=0");
        setFocusable(true);setFocusableInTouchMode(true);setContentDescription("Sony Ericsson native launcher");
    }
    public void start(){running=true;removeCallbacks(tick);post(tick);}
    public void stop(){motion.reset();running=false;removeCallbacks(tick);}
    /** Development comparison hook; normal operation uses actual Android time and original GIF. */
    public void freezeComparison(long nowMillis,long animationMillis){chrome.freezeStatus(nowMillis>=0);frozenTime=nowMillis;frozenAnimation=animationMillis;invalidate();}
    public String renderError(){return renderError;}
    /** Settled comparison, independent of in-flight decorative motion. */
    public Bitmap copyNativeFrame(){compose(-1);return frame.copy(Bitmap.Config.ARGB_8888,false);}
    Bitmap copyMotionFrame(long millis){compose(millis);return frame.copy(Bitmap.Config.ARGB_8888,false);}
    public String original(String exact)throws IOException{return chrome.text(exact);}
    public String entryName(OriginalMenu.Entry entry)throws IOException{
        for(OriginalMenu.Label label:entry.labels())if("name".equals(label.type()))return artwork.language.label(label);
        throw new IOException("Original named entry is unavailable: "+entry.id());
    }
    String title()throws IOException{
        NativeNavigation nav=host.navigation();
        if(nav.screen()==NativeNavigation.Screen.MAIN)return entryName(nav.selectedEntry());
        String symbol=nav.currentTitleSymbol();if(symbol!=null&&!symbol.isEmpty())return artwork.language.title(symbol);
        if(nav.currentOwner()!=null)return entryName(nav.currentOwner());
        return "";
    }
    private void font(int size,int color,Paint.Align align){text.setTextSize(size);text.setColor(color);text.setTextAlign(align);text.setStyle(Paint.Style.FILL);text.clearShadowLayer();}
    private void centered(String value,float y,int size,int color){font(size,color,Paint.Align.CENTER);lcd.drawText(value,120,y,text);}
    private void compose(long motionTime){
        motion.begin(motionTime);
        long now=frozenTime>=0?frozenTime:System.currentTimeMillis();
        long elapsed=frozenAnimation>=0?frozenAnimation:SystemClock.uptimeMillis()-started;
        NativeNavigation nav=host.navigation();
        NativeLauncherActivity stage=host instanceof NativeLauncherActivity?(NativeLauncherActivity)host:null;
        boolean dialing=stage!=null&&!host.number().isEmpty()&&host.activeApp()==null&&host.options()==null;
        boolean emptyCalls=host.activeApp() instanceof dev.k770.nativeui.phone.SonyPhoneApp
                &&((dev.k770.nativeui.phone.SonyPhoneApp)host.activeApp()).emptyCallList()
                &&nav.screen()==NativeNavigation.Screen.HOME&&host.options()==null;
        boolean standby=host.activeApp()==null&&nav.screen()==NativeNavigation.Screen.HOME&&host.options()==null&&host.number().isEmpty();
        renderError=null;
        try{
            lcd.drawColor(Color.BLACK,PorterDuff.Mode.SRC);
            boolean mainMenu=nav.screen()==NativeNavigation.Screen.MAIN&&host.activeApp()==null&&host.options()==null&&host.number().isEmpty();
            menuStart=mainMenu?(frozenAnimation>=0?0:menuStart<0?elapsed:menuStart):-1;
            standbyStart=standby?(frozenAnimation>=0?0:standbyStart<0?elapsed:standbyStart):-1;
            flashDesktop=mainMenu&&artwork.skin()!=null&&artwork.skin().desktop!=null;
            if(skinRevision!=artwork.revision()){
                skinRevision=artwork.revision();
                skinStart=SystemClock.uptimeMillis()-started;
            }
            if(artwork.skin()!=null)artwork.skin().advance(frozenAnimation>=0?elapsed:elapsed-skinStart);
            if(dialing||emptyCalls)artwork.drawBackground(lcd,true,elapsed);
            else if(flashDesktop)artwork.skin().desktop.draw(lcd,elapsed-menuStart,nav.selectedIndex());
            else if(host.activeApp()!=null||nav.screen()==NativeNavigation.Screen.LIST||nav.screen()==NativeNavigation.Screen.APPS||host.options()!=null||!host.number().isEmpty())
                lcd.drawBitmap(artwork.themeImage("Background_image"),0,0,pixels);
            else artwork.drawBackground(lcd,standby,standby&&artwork.skin()!=null?elapsed-standbyStart:elapsed);
            if(!standby&&!dialing)artwork.overlay(lcd,"Softkey_image",0,290);
            // VideoDJ owns the entire LCD: original bank 62283 starts its preview
            // at y6, above the status strip used by ordinary Sony applications.
            boolean fullScreenApp=host.activeApp()!=null&&host.activeApp().drawsOverStatus()&&host.options()==null;
            long uptime=SystemClock.uptimeMillis();
            if(stage!=null&&frozenTime<0)stage.tickGuard(running&&hasWindowFocus(),uptime);
            boolean locked=standby&&stage!=null&&stage.guard.locked();
            dev.k770.nativeui.activity.ActivityMenu panel=stage==null?null:stage.activityMenu();
            boolean showing=panel!=null&&panel.visible();
            if(!fullScreenApp){
                int indicators=locked?NativeChrome.LOCK:0;
                if(stage!=null&&stage.screening(false))indicators|=NativeChrome.SCREENING;
                if(stage!=null&&stage.organizer!=null&&stage.organizer.watchInBackground())indicators|=NativeChrome.WATCH;
                if(panel!=null){
                    if(panel.missed()>0)indicators|=NativeChrome.MISSED;
                    if(panel.texts()>0)indicators|=NativeChrome.SMS;
                    if(panel.appAlerts()>0)indicators|=NativeChrome.APP_ALERT;
                }
                // settings-final-01 steps 041-045 keep the clock above the Activity window.
                chrome.drawStatus(lcd,(standby||dialing)&&!showing,now,indicators);
            }
            boolean overlay=host.idle()!=null&&host.idle().drawOverlay(lcd,
                    !showing&&standby&&host.helpText().isEmpty()&&running&&frozenTime<0&&hasWindowFocus(),now);
            if(overlay){ /* Idle renderer owns the LCD until the next key. */ }
            else if(stage!=null&&stage.keySetup.visible()){
                int clip=lcd.save();
                try{lcd.clipRect(0,28,240,320);stage.keySetup.draw(lcd);}
                finally{lcd.restoreToCount(clip);}
            }
            else if(host.options()!=null)drawOptions();
            else if(host.activeApp()!=null){
                if(emptyCalls){
                    int homeClip=lcd.save();lcd.clipRect(0,28,240,290);
                    drawHome(lcd,now);lcd.restoreToCount(homeClip);
                }
                int appClip=lcd.save();
                try{lcd.clipRect(0,fullScreenApp?0:28,240,320);host.activeApp().draw(lcd);}
                finally{lcd.restoreToCount(appClip);}
            }
            else if(!host.helpText().isEmpty())drawHelp();
            else if(dialing){
                drawStandbyTime(lcd,now);
                stage.standbyDial.draw(lcd,host.number());
            }
            else if(!host.number().isEmpty())drawNumber();
            else switch(nav.screen()){
                case HOME:
                    drawHome(lcd,now);
                    // Never draw private notes in theme samples or under the keypad lock.
                    if(!locked&&!showing&&stage!=null&&stage.organizer!=null)stage.organizer.drawStandby(lcd);
                    break;
                case MAIN:drawMain();break;
                case LIST:drawOriginalList();break;
                case APPS:drawApps();break;
            }
            if(locked&&!overlay)drawKeyguard(stage.guard,uptime);
            if(showing)panel.draw(lcd);
            // Same RGB565 integer expansion used by the original LCD reference.
            frame.getPixels(quantized,0,240,0,0,240,320);
            for(int i=0;i<quantized.length;i++){
                int p=quantized[i];quantized[i]=0xff000000|(((p>>>19)&31)*255/31<<16)|(((p>>>10)&63)*255/63<<8)|((p>>>3)&31)*255/31;
            }
            frame.setPixels(quantized,0,240,0,0,240,320);
        }catch(IOException failure){
            renderError=failure.getMessage();
            android.util.Log.e("K770Native","Original resource rendering failed",failure);
            lcd.drawColor(0xff09000d);centered("Resource error",130,22,Color.WHITE);
            centered("See Android app info",160,18,Color.WHITE);
        }
    }
    void drawHome(Canvas lcd,long now)throws IOException{
        String operator;
        if(Settings.Global.getInt(getContext().getContentResolver(),Settings.Global.AIRPLANE_MODE_ON,0)!=0)operator=original("Flight mode");
        else{
            android.telephony.TelephonyManager phone=(android.telephony.TelephonyManager)getContext().getSystemService(Context.TELEPHONY_SERVICE);
            operator=phone==null?"":phone.getNetworkOperatorName();
        }
        font(24,artwork.color("Standby_operatorname_text"),Paint.Align.CENTER);
        text.setShadowLayer(1,1,1,artwork.color("Standby_operatorname_outline"));
        lcd.drawText(operator,120,54,text);text.clearShadowLayer();
        if(host.idle()!=null)host.idle().drawLineTag(lcd);
        drawStandbyTime(lcd,now);
        if(!(host instanceof NativeLauncherActivity)||!((NativeLauncherActivity)host).guard.locked())
            chrome.drawSoftkeys(lcd,original("Calls"),null,original("Menu"));
    }
    private void drawStandbyTime(Canvas lcd,long now)throws IOException{
        font(22,artwork.color("Standby_time"),Paint.Align.RIGHT);
        String formattedTime=SonyClock.time(getContext(),now,false);
        if(host.idle()==null||!host.idle().drawLargeClock(lcd,formattedTime)){
            text.setShadowLayer(1,1,1,artwork.themedColor("Standby_time_outline",0));
            lcd.drawText(SonyClock.time(getContext(),now,true),235,255,text);text.clearShadowLayer();
        }
        font(18,artwork.color("Standby_time"),Paint.Align.RIGHT);
        if(artwork.skin()!=null)text.setShadowLayer(1,1,1,artwork.themedColor("Standby_time_outline",0xff000000));
        lcd.drawText(SonyClock.date(getContext(),now),235,281,text);
    }
    private void drawKeyguard(dev.k770.nativeui.keypad.KeyGuard lock,long uptime)throws IOException{
        if(!lock.prompt(uptime)&&!lock.notice(uptime))return;
        int saved=lcd.save();lcd.clipRect(0,28,240,290);
        lcd.drawColor(0x58dddddd);
        lcd.drawBitmap(artwork.themeImage("Popup_image"),13,41,pixels);
        if(lock.notice(uptime))lcd.drawBitmap(artwork.icon(60921),22,109,pixels);
        else centered(original("Now press Unlock"),166,25,artwork.color("Popup_text"));
        lcd.restoreToCount(saved);
        if(lock.prompt(uptime))chrome.drawSoftkeys(lcd,null,null,original("Unlock"));
    }
    private Bitmap entryIcon(OriginalMenu.Entry entry,String pos)throws IOException{
        for(OriginalMenu.Icon icon:entry.icons())if(pos.equals(icon.position()))return artwork.icon(icon.identifier());
        return null;
    }
    private void drawMain()throws IOException{
        drawDesktop(lcd,host.navigation(),flashDesktop,motion.enabled());
        chrome.drawSoftkeys(lcd,original("Select"),null,null);
    }
    public void drawShortcutDesktop(Canvas canvas,NativeNavigation nav)throws IOException{
        int save=canvas.save();canvas.clipRect(0,28,240,320);
        canvas.drawBitmap(artwork.themeImage("Desktop_image"),0,0,pixels);
        canvas.restoreToCount(save);
        drawDesktop(canvas,nav,false);
        artwork.overlay(canvas,"Softkey_image",0,290);
        chrome.drawSoftkeys(canvas,"Select",null,"Shortcut");
    }
    void drawDesktop(Canvas canvas,NativeNavigation nav,boolean flash)throws IOException{
        drawDesktop(canvas,nav,flash,false);
    }
    private void drawDesktop(Canvas canvas,NativeNavigation nav,boolean flash,boolean animate)throws IOException{
        if(!flash||nav.selectedIndex()!=3){
            font(22,artwork.color("Desktop_title_text"),Paint.Align.CENTER);
            canvas.drawText(entryName(nav.selectedEntry()),120,52,text);
        }
        if(flash)return;
        if(animate){
            motion.grid.sample(nav.selectedIndex());
            if(motion.animating()){drawMovingGrid(canvas,nav);return;}
        }
        for(int i=0;i<nav.entries().size();i++)if(i!=nav.selectedIndex())drawDesktopIcon(canvas,nav,i,false);
        OriginalDesktopGeometry.Box selection=OriginalDesktopGeometry.selectedBox(nav.selectedIndex());
        canvas.drawBitmap(artwork.themeImage("Desktop_higlight_image"),selection.left,selection.top,pixels);
        drawDesktopIcon(canvas,nav,nav.selectedIndex(),true);
    }
    private void drawMovingGrid(Canvas c,NativeNavigation nav)throws IOException{
        MenuMotion.Grid m=motion.grid;
        int selected=nav.selectedIndex();
        for(int i=0;i<nav.entries().size();i++){
            if(i==selected||i==m.previous&&m.blend<1)continue;
            OriginalDesktopGeometry.Box r=OriginalDesktopGeometry.normal(i);
            float x=r.left+36.5f,y=r.top+26.5f;
            float dx=(120-x)*(1-m.spread),dy=(173-y)*(1-m.spread);
            Bitmap icon=entryIcon(nav.entries().get(i),"unselected");
            moving.setAlpha(Math.round(255*m.alpha));
            OriginalDesktopGeometry.Box position=OriginalDesktopGeometry.artwork(i,false,icon.getWidth(),icon.getHeight());
            c.drawBitmap(icon,Math.round(position.left+dx),Math.round(position.top+dy),moving);
        }
        if(m.previous>=0&&m.blend<1)changeIcon(c,nav,m.previous,1-m.blend,1);
        scaled(c,artwork.themeImage("Desktop_higlight_image"),m.x+45.5f,m.y+34.5f,m.focusScale,1);
        changeIcon(c,nav,selected,m.blend,m.iconScale);
    }
    private void changeIcon(Canvas c,NativeNavigation nav,int index,float amount,float scale)throws IOException{
        OriginalDesktopGeometry.Box r=OriginalDesktopGeometry.normal(index);
        float x=r.left+36.5f,y=r.top+26.5f;
        if(amount<1)scaled(c,entryIcon(nav.entries().get(index),"unselected"),x,y,1-.28f*amount,1-amount);
        if(amount>0)scaled(c,entryIcon(nav.entries().get(index),"selected"),x,y,
                (.68f+.32f*amount)*scale,amount*motion.grid.alpha);
    }
    private void scaled(Canvas c,Bitmap image,float cx,float cy,float scale,float alpha){
        float w=image.getWidth()*scale/2,h=image.getHeight()*scale/2;
        targetBox.set(cx-w,cy-h,cx+w,cy+h);
        moving.setAlpha(Math.round(alpha*255));
        c.drawBitmap(image,null,targetBox,moving);
    }
    private void drawDesktopIcon(Canvas canvas,NativeNavigation nav,int index,boolean selected)throws IOException{
        Bitmap icon=entryIcon(nav.entries().get(index),selected?"selected":"unselected");
        if(icon==null)throw new IOException("Original desktop icon missing");
        OriginalDesktopGeometry.Box rect=OriginalDesktopGeometry.artwork(index,selected,icon.getWidth(),icon.getHeight());
        canvas.drawBitmap(icon,rect.left,rect.top,pixels);
    }
    private void drawOriginalList()throws IOException{
        drawOriginalMenu(lcd,motion.enabled()?motion:null);
    }
    /** Original navigation remains visible behind firmware-style application popups. */
    public void drawOriginalMenu(Canvas target)throws IOException{drawOriginalMenu(target,null);}
    private void drawOriginalMenu(Canvas target,MenuMotion animator)throws IOException{
        NativeNavigation nav=host.navigation();
        if(host instanceof NativeLauncherActivity){
            NativeTabs tabs=((NativeLauncherActivity)host).tabs;
            if(tabs!=null&&tabs.isTabPage(nav)){tabs.drawMotion(target,nav,animator);return;}
        }
        if(NestedSettingsView.supports(nav)){
            firstRow=Math.max(0,nav.selectedIndex()-6);
            boolean empty=host instanceof NativeLauncherActivity&&((NativeLauncherActivity)host).voiceEmpty();
            NestedSettingsView.draw(target,nav,this,animator,empty);
            return;
        }
        chrome.drawMenuTitle(target,title());
        int selected=nav.selectedIndex(),count=nav.entries().size();firstRow=Math.max(0,selected-6);
        int saved=target.save();target.clipRect(0,62,240,290);
        MenuMotion.Rows effect=animator==null?null:animator.list;
        int focus=64+31*(selected-firstRow);
        if(effect!=null)effect.sample(nav.currentMenu(),0,1,focus,Math.min(count,7));
        if(count>0){
            int y=effect==null?focus:effect.y;
            pixels.setAlpha(effect==null?255:effect.alpha(selected-firstRow));
            target.drawBitmap(artwork.themeImage("Highlight_small_image"),null,new Rect((nav.securityMenu()||nav.languageMenu()||nav.setupMenu()||nav.countersMenu())?15:0,y,(nav.securityMenu()||nav.languageMenu()||nav.setupMenu()||nav.countersMenu())?215:231,y+32),pixels);
            pixels.setAlpha(255);
        }
        for(int row=0;row<7&&row+firstRow<count;row++){
            int index=firstRow+row;OriginalMenu.Entry entry=nav.entries().get(index);int y=64+row*31;
            int alpha=effect==null?255:effect.alpha(row);
            if(alpha==0)continue;
            if(effect!=null)y-=effect.rise(row);
            int layer=alpha==255?-1:target.saveLayerAlpha(0,y,231,y+33,alpha);
            Bitmap icon=entryIcon(entry,"left");int x=4;
            if(icon!=null){target.drawBitmap(icon,4,y+(33-icon.getHeight())/2,pixels);x=Math.max(30,icon.getWidth()+8);}
            if(nav.emailMenu())x=30;
            font(nav.emailMenu()||nav.securityMenu()||nav.languageMenu()||nav.setupMenu()||nav.countersMenu()?25:22,artwork.color(index==selected?"Highlight_text":"Text"),Paint.Align.LEFT);
            int clip=target.save();target.clipRect(x,y,232,y+32);
            String title=entryName(entry);
            int pan=effect!=null&&index==selected?effect.pan(index,title,text.measureText(title)+x-232):0;
            target.drawText(title,x-pan,y+24,text);target.restoreToCount(clip);
            if(layer>=0)target.restoreToCount(layer);
        }
        if(nav.securityMenu()||nav.languageMenu()||nav.setupMenu()||nav.countersMenu()){
            int end=80+31*count;
            pixels.setColor(artwork.color("Text"));target.drawRect(57,end,175,end+1,pixels);
        }
        target.restoreToCount(saved);
        if(nav.languageMenu())chrome.drawSoftkeys(target,original("Select"),null,selected==1?original("Info"):null);
        else if(nav.setupMenu()){
            boolean carrier=selected==0;
            chrome.drawSoftkeys(target,carrier?original("Info"):original("Select"),null,carrier?original("More"):null);
        }else if(nav.countersMenu())chrome.drawSoftkeys(target,original("Select"),null,null);
        else chrome.drawSoftkeys(target,original("Select"),null,original(nav.emailMenu()||nav.securityMenu()?"Info":"Back"));
    }
    private void selection(int y,int height)throws IOException{
        Bitmap highlight=artwork.themeImage("Highlight_small_image");
        // Original source art retained; list-type row metrics still require recovery.
        lcd.drawBitmap(highlight,null,new Rect(0,y,highlight.getWidth(),y+height),pixels);
    }
    // Keep only visible and recently used icons. Refresh invalidates them after a package change.
    private final android.util.LruCache<String,Drawable> appIcons=new android.util.LruCache<>(24);
    void resetAppIcons(){appIcons.evictAll();}
    private void androidIcon(NativeAndroidBridge.App app,int x,int y,int size){
        Drawable icon=appIcons.get(app.componentId);
        if(icon==null){
            icon=app.icon();
            if(icon==null)return;
            appIcons.put(app.componentId,icon);
        }
        int saved=lcd.save();
        try{
            lcd.clipRect(x,y,x+size,y+size);
            icon.setBounds(x,y,x+size,y+size);icon.draw(lcd);
        }catch(RuntimeException invalid){appIcons.remove(app.componentId);}
        finally{lcd.restoreToCount(saved);}
        if(host instanceof NativeLauncherActivity){
            int count=((NativeLauncherActivity)host).activityMenu().badge(app.packageName);
            if(count>0){
                int cx=x+6,cy=y+6;
                badge.setColor(0xffa52036);lcd.drawCircle(cx,cy,9,badge);
                badge.setColor(Color.WHITE);badge.setTextSize(count>9?12:15);badge.setTextAlign(Paint.Align.CENTER);
                lcd.drawText(count>9?"9+":Integer.toString(count),cx,cy+5,badge);
            }
        }
        if(host.favourite(app.componentId)){
            int cx=x+size-5,cy=y+size-5;
            badge.setColor(0xff35254b);lcd.drawCircle(cx,cy,8,badge);
            badge.setColor(0xffffdf69);badge.setTextSize(15);badge.setTextAlign(Paint.Align.CENTER);
            lcd.drawText("\u2605",cx,cy+5,badge);
        }
    }
    private void drawApps()throws IOException{
        List<NativeAndroidBridge.App> entries=host.apps();
        int selected=host.appSelection();
        boolean grid=host.appGrid();
        firstRow=grid?selected/12*12:Math.max(0,selected-5);
        String query=host.appFilter();
        String title=host.favouritesOnly()?"Favourites":host.appFolder().isEmpty()?"Android apps":host.appFolder();
        if(grid&&!entries.isEmpty())title=entries.get(selected).label;
        if(!query.isEmpty()&&!grid)title="Find";
        if(!query.isEmpty())title+="  ["+query+"]";
        font(22,artwork.color("Title_text"),Paint.Align.LEFT);
        String heading=android.text.TextUtils.ellipsize(title,new android.text.TextPaint(text),226,
                query.isEmpty()?android.text.TextUtils.TruncateAt.END:android.text.TextUtils.TruncateAt.START).toString();
        chrome.drawMenuTitle(lcd,heading);
        int saved=lcd.save();lcd.clipRect(0,57,240,290);
        MenuMotion.Rows fx=motion.enabled()&&!grid&&!entries.isEmpty()?motion.list:null;
        if(fx!=null)fx.sample("android-apps",0,1,64+(selected-firstRow)*36,Math.min(6,entries.size()));
        if(entries.isEmpty())centered(!query.isEmpty()?"No matches":host.favouritesOnly()?"No favourites":!host.appFolder().isEmpty()?"Empty folder":"No Android apps found",143,18,artwork.color("Text"));
        else if(grid){
            OriginalDesktopGeometry.Box border=OriginalDesktopGeometry.selectedBox(selected-firstRow);
            MenuMotion.Grid focus=motion.enabled()?motion.apps:null;
            if(focus!=null){
                focus.sample(selected-firstRow);
                scaled(lcd,artwork.themeImage("Desktop_higlight_image"),focus.x+45.5f,focus.y+34.5f,focus.focusScale,1);
            }else lcd.drawBitmap(artwork.themeImage("Desktop_higlight_image"),border.left,border.top,pixels);
            for(int cell=0;cell<12&&cell+firstRow<entries.size();cell++){
                int index=cell+firstRow,size=index==selected?52:39;
                if(focus!=null){
                    if(index==selected)size=Math.round((39+13*focus.blend)*focus.iconScale);
                    else if(cell==focus.previous)size=Math.round(52-13*focus.blend);
                }
                OriginalDesktopGeometry.Box pos=OriginalDesktopGeometry.artwork(cell,index==selected,size,size);
                float spread=focus==null?1:focus.spread;
                int x=pos.left+Math.round((120-pos.left-size/2f)*(1-spread));
                int y=pos.top+Math.round((173-pos.top-size/2f)*(1-spread));
                androidIcon(entries.get(index),x,y,size);
            }
        }else for(int row=0;row<6&&firstRow+row<entries.size();row++){
            int index=firstRow+row,y=64+row*36;NativeAndroidBridge.App app=entries.get(index);
            if(row==0)selection(fx==null?64+(selected-firstRow)*36:fx.y,36);
            int alpha=fx==null?255:fx.alpha(row);
            if(alpha==0)continue;
            if(fx!=null)y-=fx.rise(row);
            int layer=alpha==255?-1:lcd.saveLayerAlpha(0,y,240,y+36,alpha);
            androidIcon(app,4,y+3,30);
            font(20,artwork.color(index==selected?"Highlight_text":"Text"),Paint.Align.LEFT);
            int clip=lcd.save();lcd.clipRect(38,y,233,y+36);
            int pan=fx!=null&&index==selected?fx.pan(index,app.label,text.measureText(app.label)-195):0;
            lcd.drawText(app.label,38-pan,y+25,text);lcd.restoreToCount(clip);
            if(layer>=0)lcd.restoreToCount(layer);
        }
        lcd.restoreToCount(saved);
        String count=entries.isEmpty()?null:(selected+1)+"/"+entries.size();
        chrome.drawSoftkeys(lcd,entries.isEmpty()?null:original("Open"),count,original("More"));
    }
    private void drawOptions()throws IOException{
        chrome.drawTitle(lcd,host.appOptionsVisible()?original("More"):"Android launcher");
        List<String> options=host.options();int selected=host.optionSelection();firstRow=Math.max(0,selected-5);
        int focusY=65+(selected-firstRow)*36;
        if(motion.enabled()){
            motion.list.sample("launcher-options",0,1,focusY,0);
            focusY=motion.list.y;
        }
        selection(focusY,36);
        for(int row=0;row<6&&firstRow+row<options.size();row++){
            int index=firstRow+row,y=65+row*36;
            font(20,artwork.color(index==selected?"Highlight_text":"Text"),Paint.Align.LEFT);
            float width=text.measureText(options.get(index));
            if(width>230)text.setTextScaleX(230/width);
            lcd.drawText(options.get(index),5,y+25,text);
            text.setTextScaleX(1);
        }
        chrome.drawSoftkeys(lcd,original("Select"),null,original("Back"));
    }
    private void drawNumber()throws IOException{
        chrome.drawTitle(lcd,original("Calls"));font(26,artwork.color("Text"),Paint.Align.RIGHT);
        String n=host.number();int end=n.length();for(int y=110;end>0&&y<275;y+=32){int begin=Math.max(0,end-14);lcd.drawText(n.substring(begin,end),234,y,text);end=begin;}
        chrome.drawSoftkeys(lcd,original("Call"),null,original("Clear"));
    }
    int maxHelpScroll;
    private void drawHelp()throws IOException{
        chrome.drawTitle(lcd,host.helpTitle());font(20,artwork.color("Text"),Paint.Align.LEFT);
        List<String> lines=new ArrayList<>();String remaining=host.helpText();
        for(String paragraph:remaining.split("\n",-1)){
            String rest=paragraph;
            while(!rest.isEmpty()){
                int count=text.breakText(rest,true,230,null);if(count<1)count=1;
                if(count<rest.length()){int space=rest.lastIndexOf(' ',count);if(space>0)count=space;}
                lines.add(rest.substring(0,count));rest=rest.substring(count);if(rest.startsWith(" "))rest=rest.substring(1);
            }
            if(paragraph.isEmpty())lines.add("");
        }
        maxHelpScroll=Math.max(0,lines.size()-9);
        int first=Math.min(host.helpScroll(),maxHelpScroll);
        for(int i=0;i<9&&first+i<lines.size();i++)lcd.drawText(lines.get(first+i),4,84+i*23,text);
        chrome.drawSoftkeys(lcd,null,null,original("Back"));
    }
    // Standby owns the keyguard, clock and animated wallpaper. Other pages
    // can sleep between input, async results and scheduled menu transitions.
    private boolean continuousFrames(){
        if(flashDesktop||artwork.skin()!=null&&artwork.skin().hasAnimatedImages())return true;
        if(host instanceof NativeLauncherActivity){
            NativeLauncherActivity stage=(NativeLauncherActivity)host;
            if(stage.keySetup.visible()||stage.activityMenu().visible())return true;
        }
        SonyApp app=host.activeApp();
        if(app!=null)return app.needsContinuousRedraw();
        return host.navigation().screen()==NativeNavigation.Screen.HOME||!host.number().isEmpty();
    }
    @Override protected void onDraw(Canvas canvas){
        super.onDraw(canvas);
        boolean enabled=running&&frozenAnimation<0&&android.animation.ValueAnimator.areAnimatorsEnabled();
        if(!enabled)motion.reset();
        long start=SystemClock.uptimeMillis();
        compose(enabled?start:-1);
        // Keep only one timer. A key, worker or lifecycle redraw can change
        // the next deadline, including switching back to animated standby.
        removeCallbacks(tick);
        if(running){
            if(motion.animating())postInvalidateOnAnimation();
            else{
                long delay=motion.nextFrameDelay(continuousFrames());
                postDelayed(tick,Math.max(0,delay-(SystemClock.uptimeMillis()-start)));
            }
        }
        canvas.drawColor(Color.BLACK);
        scale=Math.min(getWidth()/240f,getHeight()/320f);left=(getWidth()-240*scale)/2;top=(getHeight()-320*scale)/2;
        if(scale>0)canvas.drawBitmap(frame,null,new RectF(left,top,left+240*scale,top+320*scale),pixels);
    }
    private SonyApp touchOwner;
    private float downX,downY;
    private int tapSide;
    private int softkeyAt(MotionEvent event){
        if(scale<=0)return 0;
        float x=(event.getX()-left)/scale,y=(event.getY()-top)/scale;
        return x<0||x>=240||y<290||y>=320?0:x<120?-1:1;
    }
    private boolean allowSoftkeyTap(MotionEvent event){
        int action=event.getActionMasked();
        SonyApp app=host.activeApp();
        if(action==MotionEvent.ACTION_DOWN){
            touchOwner=app!=null&&app.requiresSoftkeyTap()?app:null;
            downX=event.getX();downY=event.getY();
            tapSide=softkeyAt(event);
        }
        if(touchOwner==null)return app==null||!app.requiresSoftkeyTap();
        int slop=android.view.ViewConfiguration.get(getContext()).getScaledTouchSlop();
        if(app!=touchOwner||event.getPointerCount()!=1||softkeyAt(event)!=tapSide
                ||Math.hypot(event.getX()-downX,event.getY()-downY)>slop)tapSide=0;
        if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL)touchOwner=null;
        return tapSide!=0;
    }
    @Override public boolean onTouchEvent(MotionEvent event){
        if(!allowSoftkeyTap(event))return true;
        if(event.getAction()!=MotionEvent.ACTION_UP)return true;
        if(host instanceof NativeLauncherActivity&&((NativeLauncherActivity)host).keySetup.visible())return true;
        if(host.idle()!=null&&host.idle().dismiss())return true;
        if(scale<=0)return true;float x=(event.getX()-left)/scale,y=(event.getY()-top)/scale;
        if(x<0||x>=240||y<0||y>=320)return true;
        if(host instanceof NativeLauncherActivity&&((NativeLauncherActivity)host).touchGuard(y>=290&&x>=120))return true;
        if(y>=290){if(x<120)host.left();else host.right();}
        else if(host instanceof NativeLauncherActivity&&((NativeLauncherActivity)host).activityMenu().visible())host.activate();
        else if(host.activeApp()!=null)host.activate();
        else if(host instanceof NativeLauncherActivity&&host.options()==null&&host.helpText().isEmpty()&&((NativeLauncherActivity)host).tabs.isTabPage(host.navigation())){
            NativeLauncherActivity activity=(NativeLauncherActivity)host;
            if(y>=28&&y<68)activity.touchTab(Math.min(4,(int)x/48));
            else if(y>=NativeTabs.BODY_TOP){host.touchEntry(activity.tabs.indexAt(host.navigation(),(int)y));}
        }
        else if(host.navigation().screen()==NativeNavigation.Screen.MAIN&&host.options()==null&&y>=64){int c=Math.min(2,(int)x/80),r=Math.min(3,((int)y-64)/55);host.touchEntry(r*3+c);}
        else if(y>=64&&host.options()==null&&host.navigation().screen()==NativeNavigation.Screen.APPS&&host.appGrid()){
            int col=Math.min(2,Math.max(0,((int)x-9)/75)),row=Math.min(3,((int)y-64)/55);
            host.touchEntry(firstRow+row*3+col);
        }
        else if(y>=64&&(host.options()!=null||host.navigation().screen()==NativeNavigation.Screen.LIST||host.navigation().screen()==NativeNavigation.Screen.APPS)){
            int row=(int)(y-64)/(host.navigation().screen()==NativeNavigation.Screen.LIST&&host.options()==null?31:36);host.touchEntry(firstRow+row);
        }else host.activate();
        performClick();return true;
    }
    @Override public boolean performClick(){super.performClick();return true;}
}
