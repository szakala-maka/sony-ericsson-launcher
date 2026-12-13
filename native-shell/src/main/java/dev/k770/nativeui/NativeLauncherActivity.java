package dev.k770.nativeui;

import android.app.Activity;
import dev.k770.nativeui.keypad.HardwareKeys;
import dev.k770.nativeui.keypad.KeySetup;
import android.content.*;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.*;
import android.widget.Toast;
import java.io.*;
import java.util.*;

/** Native Android HOME host. Sony UI is rendered from original formats by Canvas. */
public final class NativeLauncherActivity extends Activity implements NativeLauncherView.Host {
    public volatile NativeLauncherView originalView;
    private NativeNavigation nav;
    private NativeAndroidBridge bridge;
    public NativeNavigation newShortcutPicker(){return new NativeNavigation(loaded.menu);}
    public List<NativeAndroidBridge.App> shortcutApps(){return bridge.apps();}
    private SonyUi sonyUi;
    private dev.k770.nativeui.activity.ActivityMenu activityMenu;
    public dev.k770.nativeui.activity.ActivityMenu activityMenu(){return activityMenu;}
    dev.k770.nativeui.organizer.SonyOrganizerApp organizer;
    final dev.k770.nativeui.keypad.KeyGuard guard=new dev.k770.nativeui.keypad.KeyGuard();
    private dev.k770.nativeui.keypad.SonyKeypadApp keypad;
    StandbyDial standbyDial;
    private int holding=-1;
    private long heldSince;
    private boolean holdDone;
    /** Background updates must never put an interactive panel above the keyguard. */
    public boolean eventsAllowed(){return resumed&&!guard.locked()&&!isFinishing()&&!isDestroyed();}
    private boolean standbyPage(){
        return nav.screen()==NativeNavigation.Screen.HOME&&activeApp==null&&options==null
                &&!keySetup.visible()&&!activityMenu.visible()&&helpText.isEmpty();
    }
    void tickGuard(boolean visible,long now){
        guard.update(visible&&standbyPage()&&number.isEmpty(),keypad.automatic(),now);
    }
    private void interruptStandby(){
        guard.interrupt();holding=-1;hashOwner=null;volumePress=null;
        if(standbyDial!=null)standbyDial.close();
    }
    boolean touchGuard(boolean right){
        guard.resetTimer();
        if(!guard.locked()||!standbyPage())return false;
        long now=android.os.SystemClock.uptimeMillis();
        guard.press(!right||!guard.prompt(now),right,now);
        redraw();return true;
    }
    private KeyEvent volumePress;
    // Only the opt-in standby shortcut defers Volume Up. Replay a short tap to Android.
    boolean screening(boolean refresh){
        for(SonyApp app:sonyApps)if(app instanceof dev.k770.nativeui.phone.SonyPhoneApp)
            return ((dev.k770.nativeui.phone.SonyPhoneApp)app).screening(refresh);
        return false;
    }
    boolean voiceEmpty(){
        if(nav.currentMenu()!=null&&"Menu_VoiceControl_Id".equals(nav.currentMenu().id()))
            for(SonyApp app:sonyApps)if(app instanceof dev.k770.nativeui.phone.SonyPhoneApp)
                return ((dev.k770.nativeui.phone.SonyPhoneApp)app).voiceEmpty();
        return false;
    }
    private boolean voiceShortcutEnabled(){
        for(SonyApp app:sonyApps)if(app instanceof dev.k770.nativeui.phone.SonyPhoneApp)
            return ((dev.k770.nativeui.phone.SonyPhoneApp)app).voiceShortcut();
        return false;
    }
    private boolean voiceKey(KeyEvent event,int code){
        if(code!=KeyEvent.KEYCODE_VOLUME_UP){
            if(event.getAction()==KeyEvent.ACTION_DOWN)volumePress=null;
            return false;
        }
        boolean standby=standbyPage()&&number.isEmpty()&&!standbyDial.visible()&&eventsAllowed()&&hasWindowFocus();
        if(event.getAction()==KeyEvent.ACTION_DOWN&&event.getRepeatCount()==0){
            volumePress=standby&&voiceShortcutEnabled()?new KeyEvent(event):null;
        }
        if(volumePress==null)return false;
        if(event.getAction()==KeyEvent.ACTION_UP){
            KeyEvent down=volumePress;volumePress=null;
            if(standby&&!event.isCanceled()){
                if(event.getEventTime()-down.getEventTime()>=850)openSonyApp("VoiceShortcut",new Bundle());
                else {super.dispatchKeyEvent(down);super.dispatchKeyEvent(event);}
            }
        }
        return true;
    }
    private boolean standbyKey(KeyEvent event,int code){
        boolean down=event.getAction()==KeyEvent.ACTION_DOWN,first=down&&event.getRepeatCount()==0;
        if(first){holding=-1;guard.resetTimer();}
        boolean right=code==KeyEvent.KEYCODE_SOFT_RIGHT;
        if(guard.locked()&&standbyPage()){
            if(code==KeyEvent.KEYCODE_VOLUME_UP||code==KeyEvent.KEYCODE_VOLUME_DOWN
                    ||code==KeyEvent.KEYCODE_POWER||code==KeyEvent.KEYCODE_HOME)return false;
            if(first){
                guard.press(code==KeyEvent.KEYCODE_STAR||event.getUnicodeChar()=='*',right,android.os.SystemClock.uptimeMillis());
                redraw();
            }
            return true;
        }
        if(!first&&code==holding){
            boolean release=event.getAction()==KeyEvent.ACTION_UP;
            if(!holdDone&&!event.isCanceled()&&event.getEventTime()-heldSince>=850
                    &&standbyPage()&&!standbyDial.visible()&&number.length()==1){
                holdDone=true;
                char ch=number.charAt(0);
                if(ch=='0')number="+";
                else if(ch=='1')openSonyApp("Msg_VoiceMail",new Bundle());
                else if(ch=='#'){
                    Bundle args=new Bundle();args.putBoolean("standbyToggle",true);
                    openSonyApp("Sound_SetSilentMode_Id",args);
                }
                else if(ch>='2'&&ch<='9'){
                    Bundle args=new Bundle();args.putInt("initialDigit",ch-'0');
                    openSonyApp("Phonebook",args);
                }
                redraw();
            }
            if(release)holding=-1;
            return true;
        }
        if(!standbyDial.visible())return false;
        if(code==KeyEvent.KEYCODE_VOLUME_UP||code==KeyEvent.KEYCODE_VOLUME_DOWN)return false;
        if(code==KeyEvent.KEYCODE_BACK||code==KeyEvent.KEYCODE_MENU){
            if(event.getAction()==KeyEvent.ACTION_UP&&!event.isCanceled())
                standbyDial.key(code==KeyEvent.KEYCODE_BACK?SonyApp.BACK:SonyApp.LSK);
        }else if(first&&code==KeyEvent.KEYCODE_ENDCALL)home();
        else if(first||down&&(code==KeyEvent.KEYCODE_DPAD_UP||code==KeyEvent.KEYCODE_DPAD_DOWN)){
            int key=code==KeyEvent.KEYCODE_DPAD_UP?SonyApp.UP:code==KeyEvent.KEYCODE_DPAD_DOWN?SonyApp.DOWN:
                    code==KeyEvent.KEYCODE_DPAD_RIGHT?SonyApp.RIGHT:code==KeyEvent.KEYCODE_DPAD_LEFT?SonyApp.LEFT:
                    code==KeyEvent.KEYCODE_ESCAPE||right?SonyApp.BACK:
                    code==KeyEvent.KEYCODE_DPAD_CENTER||code==KeyEvent.KEYCODE_ENTER||code==KeyEvent.KEYCODE_NUMPAD_ENTER
                    ||code==KeyEvent.KEYCODE_SOFT_LEFT?SonyApp.SELECT:0;
            if(key!=0)standbyDial.key(key);
        }
        return true;
    }
    private boolean resumed;
    private dev.k770.nativeui.sounds.SonySoundsApp sounds;
    private dev.k770.nativeui.idle.SonyIdleApp idle;
    private dev.k770.nativeui.display.ThemeStore display;
    @Override public dev.k770.nativeui.idle.SonyIdleApp idle(){return idle;}
    private final List<SonyApp> sonyApps=new ArrayList<>();
    private SonyApp activeApp;
    private Intent pendingApplicationIntent;
    public NativeTabs tabs;
    private List<NativeAndroidBridge.App> allApps=Collections.emptyList(),shownApps=Collections.emptyList();
    private int appIndex,optionIndex;
    private AppFolders folders;
    private AppMenuPins menuPins;
    private AppActionPanel actionPanel;
    private String centreTarget;
    private long centreDown;
    private String folder="";
    private boolean fromApplications;
    private final SonyApp folderPanel=new SonyApp(){
        public String appId(){return "app-folders";}
        public boolean open(String id,Bundle args){return false;}
        public void draw(android.graphics.Canvas canvas)throws IOException{folders.draw(canvas);}
        public boolean key(int key,int unicode,int repeat){
            if(!folders.key(key,unicode,repeat))return false;
            if(!folders.visible()){
                String next=folders.selection();
                if(!folder.equals(next)){
                    folder=next;filter="";favouritesOnly=false;
                }
                closeSonyApp();
                filterApps(selectedId());
            }
            return true;
        }
        public Bundle save(){return folders.save();}
    };
    private String filter="",number="",optionMode="";
    private String helpText="",helpTitle="";
    private int helpScroll;
    private List<String> options;
    private SharedPreferences prefs;
    private boolean favouritesOnly;
    KeySetup keySetup;
    private final Set<String> favourites=new HashSet<>();
    private Bundle pendingState;
    private boolean homeWhileLoading;
    private final List<KeyEvent> pendingKeys=new ArrayList<>();
    private static volatile Loaded loaded;
    private static boolean firstHome=true;
    private static final java.util.concurrent.ExecutorService RESOURCE_LOADER=java.util.concurrent.Executors.newSingleThreadExecutor();
    private static final class Loaded {
        final OriginalMenu menu;final NativeArtwork artwork;final NativeChrome chrome;
        Loaded(Context context)throws IOException{
            try(InputStream input=context.getAssets().open("sony/fs/tpa/preset/system/menu/menu.ml")){menu=OriginalMenu.parse(input);}
            artwork=new NativeArtwork(context);chrome=new NativeChrome(context,artwork);
        }
    }
    private static final String[] MAIN_OPTIONS={"Android apps","Choose Home launcher","System access","Map left softkey","Map right softkey","Key help","Activity menu","Physical keys"};
    private static final String[] APP_OPTIONS={"Open","Add/remove favourite","App information","Favourites/all apps","Add to Applications","Add to Games","App shortcuts","Refresh","Launcher options","App alerts","Folders","Grid / list view"};

    @Override public void onCreate(Bundle state){
        super.onCreate(state);prefs=getSharedPreferences("native-launcher",MODE_PRIVATE);
        favourites.addAll(prefs.getStringSet("favourites",Collections.emptySet()));
        bridge=new NativeAndroidBridge(this);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        immersive();
        pendingState=state==null?null:new Bundle(state);
        // Publish a window before decoding original fonts, LNG and all GIF frames.
        View startup=new View(this);startup.setBackgroundColor(android.graphics.Color.BLACK);setContentView(startup);
        if(loaded!=null)attachOriginal(loaded);
        else{
            Context application=getApplicationContext();Handler main=new Handler(Looper.getMainLooper());
            RESOURCE_LOADER.execute(()->{
                try{
                    Loaded result=loaded;if(result==null){result=new Loaded(application);loaded=result;}
                    final Loaded ready=result;main.post(()->{if(!isDestroyed()&&!isFinishing())attachOriginal(ready);});
                }catch(IOException|RuntimeException failure){main.post(()->{if(!isDestroyed()&&!isFinishing())throw new IllegalStateException("Original Sony native launcher resources failed validation",failure);});}
            });
        }
    }
    private void attachOriginal(Loaded ready){
        try{
            Bundle state=pendingState;OriginalMenu original=ready.menu;nav=new NativeNavigation(original);
            if(state!=null){
                nav.restoreState(state.getString("navigation",nav.saveState()));
                appIndex=state.getInt("app-index",0);filter=state.getString("filter","");number=state.getString("number","");
                favouritesOnly=state.getBoolean("favourites-only",false);
                helpText=state.getString("help-text","");helpTitle=state.getString("help-title","");helpScroll=state.getInt("help-scroll",0);
                optionMode=state.getString("options","");optionIndex=state.getInt("option-index",0);
                if(!optionMode.isEmpty())options=Arrays.asList("apps".equals(optionMode)?APP_OPTIONS:MAIN_OPTIONS);
            }
            NativeLauncherView view=new NativeLauncherView(this,this,ready.artwork,ready.chrome);tabs=new NativeTabs(original,view.artwork,view.chrome);tabs.enter(nav);setContentView(view);view.requestFocus();originalView=view;
            sonyUi=new SonyUi(this,view.artwork,view.chrome,this::redraw,this::closeSonyApp,this::openSonyApp,view::drawOriginalMenu);
            keySetup=new KeySetup(sonyUi,prefs,this::redraw);
            sonyUi.motion=view.motion;
            folders=new AppFolders(sonyUi,prefs);
            actionPanel=new AppActionPanel(sonyUi,this::closeSonyApp);
            menuPins=new AppMenuPins(prefs);
            if(state!=null&&nav.screen()==NativeNavigation.Screen.APPS){
                folder=state.getString("app-folder","");
                if(folders.name(folder).isEmpty())folder="";
                fromApplications=state.getBoolean("from-applications");
                if(folderPanel.appId().equals(state.getString("sony-app"))){
                    folders.restore(state.getBundle("sony-state"));
                    if(folders.visible())activeApp=folderPanel;
                }
            }
            standbyDial=new StandbyDial(this,sonyUi);
            if(state!=null)guard.restore(state.getBoolean("guard"));
            activityMenu=new dev.k770.nativeui.activity.ActivityMenu(sonyUi);
            if(resumed)activityMenu.start();
            // Compile-time registration keeps a missing application from silently disappearing.
            sonyApps.add(new dev.k770.nativeui.phone.SonyPhoneApp(sonyUi));
            sonyApps.add(new dev.k770.nativeui.email.SonyEmailApp(sonyUi));
            sonyApps.add(new dev.k770.nativeui.mms.SonyMmsApp(sonyUi));
            sonyApps.add(new dev.k770.nativeui.area.SonyAreaApp(sonyUi));
            sonyApps.add(new dev.k770.nativeui.push.SonyPushApp(sonyUi));
            sonyApps.add(new dev.k770.nativeui.signature.SonySignatureApp(sonyUi));
            sonyApps.add(new dev.k770.nativeui.messages.SonyMessagesApp(sonyUi));
            sonyApps.add(new dev.k770.nativeui.rss.SonyRssApp(sonyUi));
            sonyApps.add(new dev.k770.nativeui.imaging.SonyImagingApp(sonyUi));
            sonyApps.add(new dev.k770.nativeui.musicdj.SonyMusicDjApp(sonyUi));
            sonyApps.add(new dev.k770.nativeui.videodj.SonyVideoDjApp(sonyUi));
            sonyApps.add(new dev.k770.nativeui.jme.SonyJmeApp(sonyUi,menuPins,bridge));
            sonyApps.add(new dev.k770.nativeui.media.SonyMediaApp(sonyUi));
            sonyApps.add(new dev.k770.nativeui.codememo.SonyCodeMemoApp(sonyUi));
            organizer=new dev.k770.nativeui.organizer.SonyOrganizerApp(sonyUi);
            sonyApps.add(organizer);
            organizer.onShowInStandby(this::home);
            sonyApps.add(new dev.k770.nativeui.files.SonyFilesApp(sonyUi));
            sonyApps.add(new dev.k770.nativeui.profiles.SonyProfilesApp(sonyUi));
            display=new dev.k770.nativeui.display.ThemeStore(getApplicationContext());
            tabs.displaySummary(this::displaySummary);
            sonyApps.add(new dev.k770.nativeui.display.SonyDisplayApp(sonyUi));
            idle=new dev.k770.nativeui.idle.SonyIdleApp(sonyUi);
            sonyApps.add(idle);
            sounds=new dev.k770.nativeui.sounds.SonySoundsApp(sonyUi);
            sonyApps.add(sounds);
            sonyApps.add(new dev.k770.nativeui.shortcuts.SonyShortcutsApp(sonyUi));
            sonyApps.add(new dev.k770.nativeui.activity.SonyEventsApp(sonyUi));
            sonyApps.add(new dev.k770.nativeui.demo.SonyDemoApp(sonyUi));
            keypad=new dev.k770.nativeui.keypad.SonyKeypadApp(sonyUi);
            sonyApps.add(keypad);
            sonyApps.add(new dev.k770.nativeui.security.SonyCertificatesApp(sonyUi));
            sonyApps.add(new dev.k770.nativeui.tips.SonyTipsApp(sonyUi));
            sonyApps.add(new dev.k770.nativeui.status.SonyStatusApp(sonyUi));
            sonyApps.add(new dev.k770.nativeui.counters.SonyCountersApp(sonyUi));
            sonyApps.add(new dev.k770.nativeui.light.SonyLightApp(sonyUi));
            sonyApps.add(new dev.k770.nativeui.bluetooth.SonyBluetoothApp(sonyUi));
            sonyApps.add(new dev.k770.nativeui.remote.SonyRemoteApp(sonyUi));
            sonyApps.add(new dev.k770.nativeui.answer.SonyAnswerApp(sonyUi));
            sonyApps.add(new dev.k770.nativeui.connections.SonyConnectionsApp(sonyUi));
            sonyApps.add(new dev.k770.nativeui.settings.SonySettingsApp(sonyUi));
            if(state!=null&&state.containsKey("sony-app"))for(SonyApp app:sonyApps)if(app.appId().equals(state.getString("sony-app"))){activeApp=app;app.restore(state.getBundle("sony-state"));app.resume();if("codememo".equals(app.appId()))getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);break;}
            if(nav.screen()==NativeNavigation.Screen.APPS)refreshApps(state==null?null:state.getString("app-component"));
            if(state!=null&&actionPanel.appId().equals(state.getString("sony-app"))
                    &&selectedId()!=null&&selectedId().equals(state.getString("app-component")))showAppActions();
            if(state!=null&&state.containsKey("activity-menu"))activityMenu.restore(state.getBundle("activity-menu"));
            if(homeWhileLoading)home();
            // The resources can finish between onResume and the first window focus.
            if(state!=null&&state.containsKey("mms-camera-request")&&activeApp instanceof dev.k770.nativeui.mms.SonyMmsApp){
                String uri=state.getString("mms-camera-photo");
                activeApp.activityResult(state.getInt("mms-camera-request"),state.getInt("mms-camera-result"),
                        uri==null?null:new Intent().setData(android.net.Uri.parse(uri)));
            }
            pendingState=null;if(resumed){screening(true);view.start();}
            // A recreated activity has already restored its editor. Replaying the
            // launch intent would replace edits and create a second MMS draft.
            Intent applicationIntent=pendingApplicationIntent;
            pendingApplicationIntent=null;
            Intent launch=applicationIntent==null?getIntent():applicationIntent;
            if(applicationIntent!=null||state==null)handleApplicationIntent(launch);
            if(firstHome&&launch!=null&&Intent.ACTION_MAIN.equals(launch.getAction())){
                firstHome=false;
                if(state==null&&!homeWhileLoading&&pendingKeys.isEmpty()&&standbyPage()
                        &&dev.k770.nativeui.settings.FlightMenu.enabled(this)){
                    Bundle start=new Bundle();start.putBoolean("startup",true);
                    openSonyApp("FlightMode_Id",start);
                }
            }
            List<KeyEvent> keys=new ArrayList<>(pendingKeys);pendingKeys.clear();for(KeyEvent key:keys)dispatchKeyEvent(key);
        }catch(IOException|IllegalArgumentException failure){throw new IllegalStateException("Original Sony native launcher resources failed validation",failure);}
    }
    private String displaySummary(String id){
        switch(id){
            case "Settings_Sounds_SetMessageAlert_Id":return dev.k770.nativeui.messages.SonyMessagesApp.alertSummary(sonyUi);
            case "Settings_Background_Id":return display.wallpaperLabel();
            case "Display_SetTheme_Id":return display.themeLabel();
            case "Settings_ClockSize_Id":return idle.clockSize()>22?"Large":"Small";
            case "Settings_Greeting_Id":case "Settings_ScreenSaver_Id":
                String current=getSharedPreferences("sony-idle",0).getString(id,id.equals("Settings_Greeting_Id")?"Default":"None");
                if("STARTUP_IMAGE_SEMC".equals(current))return "Default";
                if(current.startsWith("idle-"))return "Picture";
                return current;
            default:return "";
        }
    }
    private void immersive(){getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY|View.SYSTEM_UI_FLAG_LAYOUT_STABLE|View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);}
    @Override protected void onResume(){super.onResume();resumed=true;screening(true);if(activityMenu!=null)activityMenu.start();immersive();if(originalView!=null)originalView.start();if(activeApp!=null)activeApp.resume();if(nav!=null&&nav.screen()==NativeNavigation.Screen.APPS)refreshApps();}
    @Override protected void onPause(){centreTarget=null;if(keySetup!=null)keySetup.close();interruptStandby();clearPress();resumed=false;if(activityMenu!=null)activityMenu.stop();if(idle!=null)idle.resetStandby();if(sounds!=null)sounds.onHostPause();if(activeApp!=null)activeApp.pause();if(originalView!=null)originalView.stop();super.onPause();}
    @Override protected void onDestroy(){if(actionPanel!=null)actionPanel.destroy();if(activityMenu!=null)activityMenu.destroy();for(SonyApp app:sonyApps)app.destroy();super.onDestroy();}
    private void interruptForeground(){
        centreTarget=null;
        if(activeApp instanceof dev.k770.nativeui.phone.SonyPhoneApp)
            ((dev.k770.nativeui.phone.SonyPhoneApp)activeApp).interruptForeground();
        if(activeApp instanceof dev.k770.nativeui.messages.SonyMessagesApp)
            ((dev.k770.nativeui.messages.SonyMessagesApp)activeApp).stopTonePreview();
        if(activeApp instanceof dev.k770.nativeui.media.SonyMediaApp)
            ((dev.k770.nativeui.media.SonyMediaApp)activeApp).interruptTrackId();
        if(activeApp instanceof dev.k770.nativeui.files.SonyFilesApp)
            ((dev.k770.nativeui.files.SonyFilesApp)activeApp).interruptSound();
        if(activeApp instanceof dev.k770.nativeui.remote.SonyRemoteApp)
            ((dev.k770.nativeui.remote.SonyRemoteApp)activeApp).interrupt();
        if(activeApp instanceof dev.k770.nativeui.mms.SonyMmsApp)
            ((dev.k770.nativeui.mms.SonyMmsApp)activeApp).interruptVoice();
    }
    @Override public void onWindowFocusChanged(boolean focused){if(!focused)interruptForeground();super.onWindowFocusChanged(focused);if(focused)immersive();else{interruptStandby();clearPress();if(idle!=null)idle.resetStandby();}}
    @Override protected void onNewIntent(Intent intent){super.onNewIntent(intent);setIntent(intent);if(nav==null){pendingApplicationIntent=intent;return;}if(!handleApplicationIntent(intent)&&Intent.ACTION_MAIN.equals(intent.getAction()))home();}
    @Override protected void onSaveInstanceState(Bundle out){
        if(nav==null){if(pendingState!=null)out.putAll(pendingState);super.onSaveInstanceState(out);return;}
        if(activityMenu!=null&&activityMenu.visible())out.putBundle("activity-menu",activityMenu.save());
        out.putBoolean("guard",guard.locked());
        out.putString("navigation",nav.saveState());out.putInt("app-index",appIndex);out.putString("filter",filter);if(!number.contains("*")&&!number.contains("#"))out.putString("number",number);
        out.putString("app-component",selectedId());out.putString("app-folder",folder);
        out.putBoolean("from-applications",fromApplications);
        out.putBoolean("favourites-only",favouritesOnly);out.putString("options",optionMode);out.putInt("option-index",optionIndex);super.onSaveInstanceState(out);
        out.putString("help-text",helpText);out.putString("help-title",helpTitle);out.putInt("help-scroll",helpScroll);
        if(activeApp!=null){out.putString("sony-app",activeApp.appId());out.putBundle("sony-state",activeApp.save());}
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        // Original resources load asynchronously. Keep an early result with its restoring draft.
        if(nav==null&&dev.k770.nativeui.mms.SonyMmsApp.cameraRequest(request)){
            if(pendingState!=null){
                pendingState.putInt("mms-camera-request",request);
                pendingState.putInt("mms-camera-result",result);
                pendingState.putString("mms-camera-photo",data==null?null:data.getDataString());
            }
            return;
        }
        for(SonyApp app:sonyApps)app.activityResult(request,result,data);
        bridge.handleActivityResult(request,result,data);
    }
    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] grants){super.onRequestPermissionsResult(request,permissions,grants);for(SonyApp app:sonyApps)app.permissionResult(request,permissions,grants);redraw();}
    @Override public NativeNavigation navigation(){return nav;}
    @Override public List<NativeAndroidBridge.App> apps(){return shownApps;}
    @Override public int appSelection(){return appIndex;}
    @Override public boolean appOptionsVisible(){return "apps".equals(optionMode);}
    @Override public String appFolder(){return folders.name(folder);}
    @Override public boolean favourite(String id){return favourites.contains(id);}
    @Override public String appFilter(){return filter;}
    @Override public boolean appGrid(){return prefs.getBoolean("apps-grid",false);}
    @Override public boolean favouritesOnly(){return favouritesOnly;}
    @Override public List<String> options(){return options;}
    @Override public int optionSelection(){return optionIndex;}
    @Override public String number(){return number;}
    @Override public SonyApp activeApp(){return activeApp;}
    public List<SonyApp> nativeApplications(){return Collections.unmodifiableList(sonyApps);}
    @Override public String helpText(){return helpText;}
    @Override public String helpTitle(){return helpTitle;}
    @Override public int helpScroll(){return helpScroll;}
    private void redraw(){
        if(originalView==null)return;
        String description="Sony Ericsson native launcher";
        if(nav.screen()==NativeNavigation.Screen.APPS&&!activityMenu.visible()&&!guard.locked()){
            if(options!=null)description=options.get(optionIndex);
            else if(activeApp==actionPanel)description=actionPanel.description();
            else if(activeApp==folderPanel)description=folders.description();
            else if(activeApp==null){
                String title=folder.isEmpty()?"Android apps":appFolder();
                if(favouritesOnly)title+=", favourites";
                if(!filter.isEmpty())title+=", find "+filter;
                description=title+(shownApps.isEmpty()?", no results":", "+shownApps.get(appIndex).label+
                        ", "+(appIndex+1)+" of "+shownApps.size());
                if(!shownApps.isEmpty()){
                    int count=activityMenu.badge(shownApps.get(appIndex).packageName);
                    if(count>0)description+=", "+count+(count==1?" alert":" alerts");
                }
            }
        }
        if(!description.contentEquals(originalView.getContentDescription()))originalView.setContentDescription(description);
        originalView.invalidate();
    }
    public void home(){centreTarget=null;interruptStandby();if(activityMenu!=null)activityMenu.hide();if(idle!=null)idle.resetStandby();closeSonyApp();options=null;optionMode="";if(keySetup!=null)keySetup.close();number="";helpText="";if(nav==null){homeWhileLoading=true;pendingKeys.clear();return;}nav.home();resetApps();redraw();}
    private void resetApps(){
        folder="";filter="";appIndex=0;fromApplications=false;favouritesOnly=false;
        allApps=shownApps=Collections.emptyList();
    }
    public void openApps(){
        interruptStandby();activityMenu.hide();closeSonyApp();options=null;optionMode="";number="";helpText="";
        nav.openApps();resetApps();refreshApps();
    }
    private String selectedId(){
        return appIndex>=0&&appIndex<shownApps.size()?shownApps.get(appIndex).componentId:null;
    }
    public void refreshApps(){refreshApps(selectedId());}
    private void refreshApps(String component){
        allApps=bridge.apps();originalView.resetAppIcons();filterApps(component);redraw();
    }
    private void filterApps(String component){
        List<NativeAndroidBridge.App> result=new ArrayList<>();
        Map<NativeAndroidBridge.App,Integer> ranks=new HashMap<>();
        for(NativeAndroidBridge.App app:allApps){
            if(favouritesOnly&&!favourites.contains(app.componentId))continue;
            if(!folder.isEmpty()&&!folders.contains(folder,app.componentId))continue;
            int rank=app.rank(filter);
            if(rank<0)continue;
            result.add(app);
            if(!filter.isEmpty())ranks.put(app,rank);
        }
        if(!filter.isEmpty())result.sort(Comparator.comparingInt(ranks::get));
        shownApps=Collections.unmodifiableList(result);
        appIndex=Math.min(Math.max(0,appIndex),Math.max(0,result.size()-1));
        if(component!=null)for(int i=0;i<result.size();i++)if(component.equals(result.get(i).componentId)){appIndex=i;break;}
        if(activeApp==actionPanel&&!actionPanel.matches(selectedId()))closeSonyApp();
        if("apps".equals(optionMode)){
            // Never redirect an open component action to its neighbour after removal.
            if(component!=null&&!component.equals(selectedId())){options=null;optionMode="";}
            else options=appOptions();
        }
    }
    private List<String> appOptions(){
        String[] names=APP_OPTIONS.clone();
        names[1]=favourites.contains(selectedId())?"Remove favourite":"Add favourite";
        names[3]=favouritesOnly?"Show all":"Favourites";
        String id=selectedId();
        if(id!=null){
            if(menuPins.contains(false,id))names[4]="Remove from Applications";
            if(menuPins.contains(true,id))names[5]="Remove from Games";
        }
        names[11]=appGrid()?"List view":"Grid view";
        return Arrays.asList(names);
    }
    @Override public void left(){
        if(standbyDial!=null&&standbyDial.visible()){standbyDial.key(SonyApp.LSK);return;}
        if(activityMenu!=null&&activityMenu.visible()){activityMenu.key(SonyApp.LSK,0);return;}
        if(options!=null){activateOption();return;}
        if(activeApp!=null){featureKey(SonyApp.LSK,0,0);return;}
        if(!helpText.isEmpty()){back();return;}
        if(!number.isEmpty()){callFromStandby();return;}
        if(nav.screen()==NativeNavigation.Screen.HOME){openSonyApp("Calls",new Bundle());return;}
        activate();
    }
    @Override public void right(){
        if(standbyDial!=null&&standbyDial.visible()){standbyDial.key(SonyApp.RSK);return;}
        if(activityMenu!=null&&activityMenu.visible()){activityMenu.key(SonyApp.RSK,0);return;}
        if(options!=null){options=null;optionMode="";redraw();return;}
        if(activeApp!=null){featureKey(SonyApp.RSK,0,0);return;}
        if(!helpText.isEmpty()){back();return;}
        if("*".equals(number)){
            number="";holding=-1;guard.lock(android.os.SystemClock.uptimeMillis());redraw();return;
        }
        if(!number.isEmpty()){standbyDial.more();return;}
        if(nav.screen()==NativeNavigation.Screen.HOME){nav.openMain();redraw();}
        else if(nav.screen()==NativeNavigation.Screen.APPS)showOptions(true);
        else if(nav.countersMenu())return;
        else if(nav.setupMenu()){
            if(nav.selectedIndex()==0){Bundle more=new Bundle();more.putBoolean("links",true);openSonyApp("ReadyToRun",more);}
        }else if(nav.emailMenu()||nav.securityMenu()||nav.languageMenu()||tabs.isTabPage(nav)||NestedSettingsView.supports(nav)){
            if(NestedSettingsView.supports(nav)&&!NestedSettingsView.info(nav))return;
            OriginalMenu.Entry entry=nav.selectedEntry();
            if(entry!=null)for(OriginalMenu.Label label:entry.labels())if("helptext".equals(label.type())){
                try{helpText=originalView.artwork.language.label(label)+androidHelp(entry.id());helpTitle=originalView.entryName(entry);helpScroll=0;redraw();}
                catch(IOException ex){toast("The original information text is unavailable");}return;
            }
        }else back();
    }
    private static String androidHelp(String entry){
        switch(entry){
            case "VoiceControl_VoiceDial_Id":return "\n\nK770 Launcher\nSave a name twice and use Start. Check the number before calling.";
            case "VoiceControl_AnswerCalls_Id":return "\n\nK770 Launcher\nOn a headset call, press Clear then Record. Confirm the result.";
            case "VoiceControl_CallerIdPlayBack_Id":return "\n\nK770 Launcher\nUses offline Android speech and contact names.";
            case "VoiceControl_MagicWord_Id":return "\n\nK770 Launcher\nOnly listens after you press Record. A match starts a second recording for the name.";
            case "UINW_SS_CALL_WAITING":case "UINW_SS_BARRING":
                return "\n\nK770 Launcher\nCheck support in your Android calling settings.";
            default:return "";
        }
    }
    @Override public void activate(){
        if(standbyDial!=null&&standbyDial.visible()){standbyDial.key(SonyApp.SELECT);return;}
        if(activityMenu!=null&&activityMenu.visible()){activityMenu.key(SonyApp.SELECT,0);return;}
        if(options!=null){activateOption();return;}
        if(activeApp!=null){featureKey(SonyApp.SELECT,0,0);return;}
        if(!helpText.isEmpty()){back();return;}
        if(!number.isEmpty()){callFromStandby();return;}
        if(nav.screen()==NativeNavigation.Screen.APPS){
            if(!shownApps.isEmpty()&&!shownApps.get(appIndex).launch())refreshApps();
            return;
        }
        if(NestedSettingsView.supports(nav)&&NestedSettingsView.disabled(nav,voiceEmpty()))return;
        NativeNavigation.Action action=nav.activate();
        tabs.enter(nav);
        if(action.kind==NativeNavigation.Kind.APPS)openApps();
        else if(action.kind==NativeNavigation.Kind.HANDOFF||action.kind==NativeNavigation.Kind.UNRESOLVED){
            if(action.entryId!=null)openSonyApp(action.entryId,new Bundle());
        }
        redraw();
    }
    @Override public void back(){
        if(keySetup!=null&&keySetup.visible()){keySetup.back();redraw();return;}
        if(standbyDial!=null&&standbyDial.visible()){standbyDial.key(SonyApp.BACK);return;}
        if(activityMenu!=null&&activityMenu.visible()){activityMenu.key(SonyApp.BACK,0);return;}
        if(options!=null){options=null;optionMode="";redraw();return;}
        if(activeApp!=null){if(!featureKey(SonyApp.BACK,0,0))closeSonyApp();return;}
        if(!helpText.isEmpty())helpText="";
        else if(!number.isEmpty())number="";
        else if(nav.screen()==NativeNavigation.Screen.APPS){
            if(!filter.isEmpty()){filter="";filterApps(selectedId());}
            else if(favouritesOnly){favouritesOnly=false;filterApps(selectedId());}
            else if(!folder.isEmpty()){folder="";filterApps(selectedId());}
            else{
                boolean restore=fromApplications;
                nav.back();resetApps();
                if(restore){
                    Bundle args=new Bundle();args.putBoolean("android-return",true);
                    openSonyApp("Applications",args);
                }
            }
        }
        else if(!tabs.backToParent(nav))nav.back();redraw();
    }
    private void clear(){if(activeApp!=null){featureKey(SonyApp.CLEAR,0,0);return;}if(!number.isEmpty())number=number.substring(0,number.length()-1);else if(nav.screen()==NativeNavigation.Screen.APPS&&!filter.isEmpty()){filter=filter.substring(0,filter.length()-1);filterApps(selectedId());}else back();redraw();}
    @Override public void touchEntry(int index){
        int count=options!=null?options.size():nav.screen()==NativeNavigation.Screen.APPS?shownApps.size():nav.entries().size();
        if(index<0||index>=count)return;
        if(options!=null)optionIndex=index;else if(nav.screen()==NativeNavigation.Screen.APPS)appIndex=index;else nav.selectIndex(index);activate();
    }
    private void move(int delta){
        if(!helpText.isEmpty())helpScroll=Math.min(originalView.maxHelpScroll,Math.max(0,helpScroll+delta));
        else if(options!=null)optionIndex=(optionIndex+delta+options.size())%options.size();
        else if(nav.screen()==NativeNavigation.Screen.APPS){if(!shownApps.isEmpty()){appIndex=(appIndex+delta+shownApps.size())%shownApps.size();}}
        else nav.move(delta);redraw();
    }
    private void showAppActions(){
        if(selectedId()==null){toast("Select an app first");return;}
        activeApp=actionPanel;
        actionPanel.show(shownApps.get(appIndex));
        redraw();
    }
    // A held Centre opens shortcuts without launching the selected activity first.
    // Bind both halves of a press to the same component even across a refresh.
    private boolean appCentre(KeyEvent event,int code){
        if(code!=KeyEvent.KEYCODE_DPAD_CENTER){
            if(event.getAction()==KeyEvent.ACTION_DOWN)centreTarget=null;
            return false;
        }
        if(activeApp!=null||options!=null||activityMenu.visible()||!helpText.isEmpty()
                ||nav.screen()!=NativeNavigation.Screen.APPS){
            centreTarget=null;
            return false;
        }
        if(event.getAction()==KeyEvent.ACTION_DOWN&&event.getRepeatCount()==0){
            centreTarget=selectedId();
            centreDown=event.getEventTime();
        }else if(event.getAction()==KeyEvent.ACTION_UP||event.getAction()==KeyEvent.ACTION_DOWN){
            boolean held=event.getEventTime()-centreDown>=650;
            if(held||event.getAction()==KeyEvent.ACTION_UP){
                String target=centreTarget;
                centreTarget=null;
                if(target!=null&&target.equals(selectedId())&&!event.isCanceled()&&resumed&&hasWindowFocus()){
                    if(held)showAppActions();else activate();
                }
            }
        }
        return true;
    }
    private void showOptions(boolean apps){interruptForeground();number="";helpText="";options=apps?appOptions():Arrays.asList(MAIN_OPTIONS);optionMode=apps?"apps":"launcher";optionIndex=0;redraw();}
    private void activateOption(){
        int selected=optionIndex;boolean appOptions="apps".equals(optionMode);options=null;optionMode="";
        if(appOptions){
            NativeAndroidBridge.App app=shownApps.isEmpty()?null:shownApps.get(appIndex);
            switch(selected){
                case 0:if(app!=null&&!app.launch())refreshApps();break;
                case 1:if(app!=null){if(!favourites.add(app.componentId))favourites.remove(app.componentId);prefs.edit().putStringSet("favourites",new HashSet<>(favourites)).apply();filterApps(selectedId());}break;
                case 2:if(app!=null)startAndroid(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.fromParts("package",app.packageName,null)));break;
                case 3:favouritesOnly=!favouritesOnly;filterApps(selectedId());break;
                case 4:case 5:
                    if(app==null)toast("Select an app first");
                    else{
                        boolean games=selected==5;
                        String menu=games?"Games":"Applications";
                        if(!menuPins.toggle(games,app.componentId))toast("Could not update "+menu);
                        else toast((menuPins.contains(games,app.componentId)?"Added to ":"Removed from ")+menu);
                    }
                    break;
                case 6:showAppActions();break;
                case 7:refreshApps();break;
                case 8:showOptions(false);break;
                case 9:
                    Bundle args=new Bundle();
                    if(app!=null)args.putString("package",app.packageName);
                    openSonyApp("AndroidAlerts",args);
                    break;
                case 10:
                    folders.open(folder,app==null?"":app.componentId,app==null?"":app.label);
                    activeApp=folderPanel;
                    break;
                case 11:prefs.edit().putBoolean("apps-grid",!appGrid()).apply();break;
            }
        }else switch(selected){
            case 0:openApps();break;
            case 1:startAndroid(new Intent(Settings.ACTION_HOME_SETTINGS));break;
            case 2:openSonyApp("ShellSetup",new Bundle());break;
            case 3:case 4:case 7:
                // Keep the option selected behind the panel so Back returns to it.
                options=Arrays.asList(MAIN_OPTIONS);optionMode="launcher";
                interruptStandby();clearPress();
                keySetup.open(selected==3?KeyEvent.KEYCODE_SOFT_LEFT:selected==4?KeyEvent.KEYCODE_SOFT_RIGHT:0);
                break;
            case 6:activityMenu.show();break;
            case 5:toast("Menu = left softkey. Back or Escape goes back. Use F2 or your mapped right softkey for More. Hold Menu for launcher options. D-pad/centre select; Call/End control calls. Number keys dial or select main icons.");break;
        }
        redraw();
    }
    private void standbyDirection(int code){
        int direction=code==KeyEvent.KEYCODE_DPAD_UP?0:code==KeyEvent.KEYCODE_DPAD_RIGHT?1:
                code==KeyEvent.KEYCODE_DPAD_DOWN?2:3;
        String target=dev.k770.nativeui.shortcuts.SonyShortcutsApp.target(this,direction);
        openShortcut(target);
    }
    public void openShortcut(String target){
        switch(target){
            case "activity":activityMenu.show();return;
            case "main":closeSonyApp();nav.openMain();redraw();return;
            case "none":return;
            case "options":showOptions(false);return;
            case "apps":openApps();return;
            case "contacts":openSonyApp("Phonebook",new Bundle());return;
            case "inbox":openSonyApp("Msg_Inbox",new Bundle());return;
        }
        if(target.startsWith("app:")){
            for(NativeAndroidBridge.App app:bridge.apps())if(target.equals("app:"+app.componentId)){app.launch();return;}
        }else if(target.startsWith("menu:")){
            String path=target.substring(5);
            OriginalMenu.Entry entry=nav.entryAtPath(path);
            if(entry!=null){
                if(entry.menus().isEmpty()){openSonyApp(entry.id(),new Bundle());return;}
                if(nav.focusEntry(path)){closeSonyApp();activate();return;}
            }
        }
        toast("Shortcut unavailable. Edit it under Settings > General > Shortcuts.");
    }
    private void startAndroid(Intent intent){try{startActivity(intent);}catch(ActivityNotFoundException|SecurityException ex){toast("This Android settings screen is unavailable");}}
    private void toast(String message){Toast.makeText(this,message,Toast.LENGTH_LONG).show();}
    public void openSonyApp(String originalId,Bundle arguments){
        if(originalId==null||sonyUi==null)return;
        if("AndroidAppsFromApplications".equals(originalId)){
            if(activeApp==null||!"jme".equals(activeApp.appId()))return;
            Bundle source=activeApp.save();
            if("Applications".equals(source.getString("entry"))&&source.getInt("selected")==2){
                openApps();fromApplications=true;
            }
            return;
        }
        standbyDial.close();guard.resetTimer();
        activityMenu.hide();
        options=null;optionMode="";helpText="";
        for(SonyApp app:sonyApps)if(app.open(originalId,arguments==null?new Bundle():arguments)){
            SonyApp previous=activeApp;activeApp=app;
            if(previous!=null&&previous!=app)previous.pause();
            number="";app.resume();
            if("codememo".equals(app.appId()))getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
            redraw();return;
        }
        if(activeApp!=null){toast("Shortcut unavailable in this build");return;}
        helpTitle="";try{if(nav.selectedEntry()!=null)helpTitle=originalView.entryName(nav.selectedEntry());}catch(IOException ignored){}
        if(helpTitle.isEmpty())helpTitle="Sony Ericsson";
        helpText="This firmware application has not been implemented in this native build yet.";helpScroll=0;redraw();
    }
    private void closeSonyApp(){if(activeApp!=null){SonyApp previous=activeApp;activeApp=null;previous.pause();if(previous==folderPanel)folders.close();}getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);redraw();}
    private boolean featureKey(int key,int unicode,int repeat){if(activeApp==null)return false;boolean handled=activeApp.key(key,unicode,repeat);redraw();return handled;}
    private void callFromStandby(){
        if("*".equals(number)||"+".equals(number)||"#".equals(number))return;
        if((number.contains("*")||number.contains("#"))&&!number.endsWith("#")){
            toast("Complete the carrier code with #");return;
        }
        // K770 Tips: digit then Call. Show the stored destination before a second, fresh Call.
        if(number.length()==1&&number.charAt(0)>='1'&&number.charAt(0)<='9'){
            String target=dev.k770.nativeui.phone.SonyPhoneApp.speedNumber(this,number.charAt(0)-'0');
            if(!target.isEmpty()){dialInSony(target,false);return;}
        }
        dialInSony(number,!number.isEmpty());
    }
    private void dialInSony(String value,boolean callKey){
        if(value.contains("*")||value.contains("#"))number="";
        Bundle args=new Bundle();args.putString("number",value);openSonyApp("Dial",args);if(callKey&&activeApp!=null&&!value.isEmpty())featureKey(SonyApp.CALL,0,0);}
    private boolean handleApplicationIntent(Intent intent){
        if(intent==null)return false;
        if(Intent.ACTION_VIEW.equals(intent.getAction())&&intent.getData()!=null&&"content".equals(intent.getScheme())
                &&(intent.getFlags()&Intent.FLAG_GRANT_READ_URI_PERMISSION)!=0){
            String type=intent.getType(),path=intent.getData().getLastPathSegment();
            if("application/vnd.sonyericsson.theme".equals(type)||"application/vnd.sonyericsson.thm".equals(type)
                    ||path!=null&&path.toLowerCase(Locale.ROOT).endsWith(".thm")){
                Bundle args=new Bundle();args.putString("uri",intent.getData().toString());
                openSonyApp("DisplayImportTheme",args);return true;
            }
        }
        if("dev.k770.OPEN_APP".equals(intent.getAction())){
            String id=intent.getStringExtra("entry_id");if(id==null||id.length()>128)return false;
            Bundle raw=intent.getBundleExtra("arguments"),args=new Bundle();
            if(raw!=null){
                for(String key:new String[]{"message_id","thread_id"})if(raw.containsKey(key))args.putLong(key,raw.getLong(key));
                for(String key:new String[]{"number","address","body","id","draft","recipient"}){String value=raw.getString(key);if(value!=null)args.putString(key,value.substring(0,Math.min(value.length(),"body".equals(key)?10000:256)));}
            }
            openSonyApp(id,args);return true;
        }
        if(Intent.ACTION_SENDTO.equals(intent.getAction())&&intent.getData()!=null){
            String scheme=intent.getData().getScheme();if(!Arrays.asList("sms","smsto","mms","mmsto").contains(scheme))return false;
            Bundle args=dev.k770.nativeui.messages.MessagesContract.composeArguments(intent);
            if("mms".equals(scheme)||"mmsto".equals(scheme)){args.putString("recipient",args.getString("address",""));openSonyApp("MmsCompose",args);}
            else openSonyApp("Msg_WriteNew",args);return true;
        }return false;
    }
    private static boolean reserved(int key){return key==KeyEvent.KEYCODE_BACK||key==KeyEvent.KEYCODE_HOME||key==KeyEvent.KEYCODE_POWER||key==KeyEvent.KEYCODE_ENDCALL||key==KeyEvent.KEYCODE_CALL||key==KeyEvent.KEYCODE_MENU||key>=KeyEvent.KEYCODE_0&&key<=KeyEvent.KEYCODE_9||key>=KeyEvent.KEYCODE_DPAD_UP&&key<=KeyEvent.KEYCODE_DPAD_CENTER||key==KeyEvent.KEYCODE_ENTER||key==KeyEvent.KEYCODE_DEL||key==KeyEvent.KEYCODE_STAR||key==KeyEvent.KEYCODE_POUND;}
    private int pressedCode=-1;
    private void clearPress(){
        if(originalView!=null&&pressedCode!=-1){
            originalView.chrome.pressed(0);pressedCode=-1;originalView.invalidate();
        }
    }
    private void pressFeedback(KeyEvent event,int code){
        if(event.getAction()==KeyEvent.ACTION_UP){
            if(code==pressedCode)clearPress();
            return;
        }
        if(event.getAction()!=KeyEvent.ACTION_DOWN||event.getRepeatCount()!=0)return;
        int side=code==KeyEvent.KEYCODE_MENU||code==KeyEvent.KEYCODE_SOFT_LEFT?-1:
                code==KeyEvent.KEYCODE_SOFT_RIGHT?1:0;
        if(side!=0){pressedCode=code;originalView.chrome.pressed(side);originalView.invalidate();}
    }
    private SonyApp hashOwner;
    private long hashDown;
    private boolean hashDelivered;
    private boolean writingHash(KeyEvent event,int code){
        if(code!=KeyEvent.KEYCODE_POUND){
            if(hashOwner!=null&&event.getAction()==KeyEvent.ACTION_DOWN){
                SonyApp app=hashOwner;hashOwner=null;
                if(!hashDelivered&&app==activeApp&&app.writingKeys())featureKey(KeyEvent.KEYCODE_POUND,'#',0);
            }
            return false;
        }
        if(event.getAction()==KeyEvent.ACTION_DOWN&&event.getRepeatCount()==0){
            if(activeApp==null||!activeApp.writingKeys()||activityMenu.visible()||options!=null)return false;
            hashOwner=activeApp;hashDown=event.getEventTime();hashDelivered=false;
        }
        if(hashOwner==null)return false;
        boolean held=event.getEventTime()-hashDown>=650;
        boolean released=event.getAction()==KeyEvent.ACTION_UP;
        if(!hashDelivered&&!event.isCanceled()&&(held||released)&&hashOwner==activeApp&&activeApp.writingKeys()){
            hashDelivered=true;featureKey(code,'#',held?1:0);
        }
        if(released)hashOwner=null;
        return true;
    }
    @Override public boolean dispatchKeyEvent(KeyEvent event){
        int code=event.getKeyCode();
        if(nav==null){if(code==KeyEvent.KEYCODE_ENDCALL){home();return true;}if(pendingKeys.size()<16)pendingKeys.add(new KeyEvent(event));return true;}
        // The tester needs the raw scan code. No captured event may reach a pending
        // editor, standby dial buffer, menu shortcut or call action underneath it.
        if(keySetup.dispatch(event)){redraw();return true;}
        event=HardwareKeys.normalize(prefs,event);
        code=event.getKeyCode();
        if(idle!=null&&idle.consumeKey(event)){clearPress();return true;}
        if(voiceKey(event,code)||standbyKey(event,code)){clearPress();return true;}
        if(activeApp instanceof dev.k770.nativeui.remote.SonyRemoteApp&&options==null&&!activityMenu.visible()
                &&((dev.k770.nativeui.remote.SonyRemoteApp)activeApp).hardware(event))return true;
        if(writingHash(event,code))return true;
        pressFeedback(event,code);
        if(sounds!=null&&(handled(code,event)||activeApp!=null&&event.getUnicodeChar()>=32))sounds.onKeyEvent(event);
        if(appCentre(event,code))return true;
        if(code==KeyEvent.KEYCODE_BACK){
            if(event.getAction()==KeyEvent.ACTION_UP&&!event.isCanceled())back();
            return true;
        }
        // Defer Menu so a long press cannot activate the left softkey first.
        if(code==KeyEvent.KEYCODE_MENU){
            if(event.getAction()==KeyEvent.ACTION_UP){boolean held=event.getEventTime()-event.getDownTime()>=650;
                if(!event.isCanceled()){if(held&&!activityMenu.visible()&&activeApp!=folderPanel&&activeApp!=actionPanel)showOptions(nav.screen()==NativeNavigation.Screen.APPS);else if(!held)left();}
            }return true;
        }
        if(event.getAction()==KeyEvent.ACTION_UP){
            if(handled(code,event))return true;return super.dispatchKeyEvent(event);
        }
        if(event.getAction()!=KeyEvent.ACTION_DOWN)return super.dispatchKeyEvent(event);
        if(code==KeyEvent.KEYCODE_F3){
            if(event.getRepeatCount()==0){interruptForeground();if(activityMenu.visible())activityMenu.hide();else{options=null;optionMode="";activityMenu.show();}}
            return true;
        }
        if(activityMenu.visible()){
            if(code==KeyEvent.KEYCODE_VOLUME_UP||code==KeyEvent.KEYCODE_VOLUME_DOWN)return super.dispatchKeyEvent(event);
            if(event.getRepeatCount()!=0&&(code<KeyEvent.KEYCODE_DPAD_UP||code>KeyEvent.KEYCODE_DPAD_RIGHT))return true;
            if(code==KeyEvent.KEYCODE_ENDCALL){home();return true;}
            int logical=code==KeyEvent.KEYCODE_DPAD_UP?SonyApp.UP:code==KeyEvent.KEYCODE_DPAD_DOWN?SonyApp.DOWN:
                    code==KeyEvent.KEYCODE_DPAD_LEFT?SonyApp.LEFT:code==KeyEvent.KEYCODE_DPAD_RIGHT?SonyApp.RIGHT:
                    code==KeyEvent.KEYCODE_ESCAPE?SonyApp.BACK:code==KeyEvent.KEYCODE_CLEAR||code==KeyEvent.KEYCODE_DEL?SonyApp.CLEAR:
                    code==KeyEvent.KEYCODE_DPAD_CENTER||code==KeyEvent.KEYCODE_ENTER||code==KeyEvent.KEYCODE_NUMPAD_ENTER?SonyApp.SELECT:
                    code==KeyEvent.KEYCODE_SOFT_LEFT?SonyApp.LSK:
                    code==KeyEvent.KEYCODE_SOFT_RIGHT?SonyApp.RSK:0;
            int unicode=code==KeyEvent.KEYCODE_STAR?'*':code==KeyEvent.KEYCODE_POUND?'#':event.getUnicodeChar();
            if(logical!=0||unicode>=32)activityMenu.key(logical,unicode);
            return true;
        }
        if(code==KeyEvent.KEYCODE_ESCAPE){back();return true;}
        if(code==KeyEvent.KEYCODE_ENDCALL){if(!featureKey(SonyApp.END,0,event.getRepeatCount()))home();return true;}
        if(options!=null&&(code==KeyEvent.KEYCODE_CALL||code==KeyEvent.KEYCODE_DEL||code==KeyEvent.KEYCODE_CLEAR))return true;
        if(code==KeyEvent.KEYCODE_CALL){if(event.getRepeatCount()==0&&!featureKey(SonyApp.CALL,0,0))callFromStandby();return true;}
        if(code==KeyEvent.KEYCODE_SOFT_LEFT){if(event.getRepeatCount()==0)left();return true;}
        if(code==KeyEvent.KEYCODE_SOFT_RIGHT){if(event.getRepeatCount()==0)right();return true;}
        if(code==KeyEvent.KEYCODE_DEL||code==KeyEvent.KEYCODE_CLEAR){
            if(activeApp instanceof dev.k770.nativeui.phone.SonyPhoneApp)featureKey(SonyApp.CLEAR,0,event.getRepeatCount());
            else clear();
            return true;
        }
        if(code==KeyEvent.KEYCODE_DPAD_CENTER||code==KeyEvent.KEYCODE_ENTER||code==KeyEvent.KEYCODE_NUMPAD_ENTER){if(event.getRepeatCount()==0)activate();return true;}
        if(code>=KeyEvent.KEYCODE_DPAD_UP&&code<=KeyEvent.KEYCODE_DPAD_RIGHT){
            if(activeApp!=null&&options==null){featureKey(code==KeyEvent.KEYCODE_DPAD_UP?SonyApp.UP:code==KeyEvent.KEYCODE_DPAD_DOWN?SonyApp.DOWN:code==KeyEvent.KEYCODE_DPAD_LEFT?SonyApp.LEFT:SonyApp.RIGHT,0,event.getRepeatCount());return true;}
            if(nav.screen()==NativeNavigation.Screen.HOME&&options==null&&number.isEmpty()&&helpText.isEmpty()){
                if(event.getRepeatCount()==0)standbyDirection(code);
            }else{
                if(code==KeyEvent.KEYCODE_DPAD_RIGHT&&options==null&&number.isEmpty()&&helpText.isEmpty()
                        &&NestedSettingsView.info(nav)){
                    if(event.getRepeatCount()==0)right();
                    return true;
                }
                if(options==null&&number.isEmpty()&&helpText.isEmpty()&&(code==KeyEvent.KEYCODE_DPAD_LEFT||code==KeyEvent.KEYCODE_DPAD_RIGHT)
                        &&tabs.switchTab(nav,code==KeyEvent.KEYCODE_DPAD_LEFT?-1:1)){redraw();return true;}
                if(options==null&&nav.screen()==NativeNavigation.Screen.APPS&&appGrid()
                        &&(code==KeyEvent.KEYCODE_DPAD_UP||code==KeyEvent.KEYCODE_DPAD_DOWN)){
                    int size=shownApps.size();
                    if(size>0){
                        if(code==KeyEvent.KEYCODE_DPAD_UP)appIndex=appIndex>=3?appIndex-3:appIndex+3*((size-1-appIndex)/3);
                        else appIndex=appIndex+3<size?appIndex+3:appIndex%3;
                        redraw();
                    }
                    return true;
                }
                int stride=nav.screen()==NativeNavigation.Screen.MAIN&&options==null?3:1;
                move(code==KeyEvent.KEYCODE_DPAD_UP?-stride:code==KeyEvent.KEYCODE_DPAD_DOWN?stride:code==KeyEvent.KEYCODE_DPAD_LEFT?-1:1);
            }return true;
        }
        char ch=(char)event.getUnicodeChar();
        if(code==KeyEvent.KEYCODE_STAR)ch='*';else if(code==KeyEvent.KEYCODE_POUND)ch='#';else if(code==KeyEvent.KEYCODE_PLUS)ch='+';
        if(activeApp!=null&&options==null){if(ch>=32)featureKey(code,ch,event.getRepeatCount());return true;}
        if(options==null&&nav.screen()==NativeNavigation.Screen.MAIN&&("123456789*0#".indexOf(ch)>=0&&ch!=0)){
            int index=ch>='1'&&ch<='9'?ch-'1':ch=='*'?9:ch=='0'?10:11;nav.selectIndex(index);if(event.getRepeatCount()==0)activate();redraw();return true;
        }
        if(options==null&&nav.screen()==NativeNavigation.Screen.HOME&&("0123456789*#+".indexOf(ch)>=0&&ch!=0)){
            if(event.getRepeatCount()==0&&number.length()<128){
                if(number.isEmpty()&&(ch>='0'&&ch<='9'||ch=='#')){
                    holding=code;heldSince=event.getEventTime();holdDone=false;
                }
                number+=ch;redraw();
            }
            return true;
        }
        if(options==null&&nav.screen()==NativeNavigation.Screen.APPS&&(ch=='*'||ch=='#')){
            int size=shownApps.size(),step=appGrid()?12:6;
            if(size>0){
                int pages=(size+step-1)/step;
                int page=Math.floorMod(appIndex/step+(ch=='*'?-1:1),pages);
                appIndex=Math.min(size-1,page*step+appIndex%step);redraw();
            }
            return true;
        }
        if(options==null&&nav.screen()==NativeNavigation.Screen.APPS&&ch>=32&&Character.isLetterOrDigit(ch)){
            if(filter.length()<80)filter+=ch;appIndex=0;filterApps(null);redraw();return true;
        }
        return super.dispatchKeyEvent(event);
    }
    private boolean handled(int code,KeyEvent event){return reserved(code)||code==KeyEvent.KEYCODE_F3||code==KeyEvent.KEYCODE_PLUS||code==KeyEvent.KEYCODE_ESCAPE||code==KeyEvent.KEYCODE_SOFT_LEFT||code==KeyEvent.KEYCODE_SOFT_RIGHT||code==KeyEvent.KEYCODE_CLEAR||code==KeyEvent.KEYCODE_NUMPAD_ENTER||nav.screen()==NativeNavigation.Screen.APPS&&event.getUnicodeChar()>=32;}
    public void touchTab(int index){if(!tabs.isTabPage(nav))return;nav.back();if(index>=0&&index<nav.entries().size())nav.selectIndex(index);tabs.enter(nav);redraw();}
    @Override public void onBackPressed(){if(idle!=null&&idle.dismiss())return;if(nav!=null&&(!guard.locked()||!standbyPage()))back();}
}
