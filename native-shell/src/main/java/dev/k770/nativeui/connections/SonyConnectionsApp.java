package dev.k770.nativeui.connections;

import android.graphics.Canvas;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import dev.k770.nativeui.SonyApp;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import static dev.k770.nativeui.connections.SystemPage.*;

/** Original settings leaves with read-only reports and explicit Android destinations. */
public final class SonyConnectionsApp implements SonyApp {
    private static final class Route {
        final String title, help;
        final SystemPage[] choices;
        Route(String title,String help,SystemPage[] choices){
            this.title=title;this.help=help;this.choices=choices;
        }
    }
    private static final Map<String,Route> routes=new HashMap<>();
    private static void add(String help,SystemPage[] choices,String... entries){
        for(int i=0;i<entries.length;i+=2)
            routes.put(entries[i],new Route(entries[i+1],help,choices));
    }
    static {
        add("Select your SIM in Android and look for Call forwarding. Review each condition there. This menu never changes diversions directly.",
                new SystemPage[]{CALLS, STATUS, SIM},
                "UINW_SS_DIVERT_ALL_LINE1", "MENU_CF_L1_TXT",
                "UINW_SS_DIVERT_ALL_LINE2", "MENU_CF_L2_TXT",
                "UINW_SS_DIVERT_WHEN_BUSY", "MENU_CFB_TXT",
                "UINW_SS_DIVERT_WHEN_NOT_REACHABLE", "MENU_CFNRCH_TXT",
                "UINW_SS_DIVERT_WHEN_NO_REPLY", "MENU_CFNRY_TXT",
                "UINW_SS_DIVERT_CONDITIONAL", "CF_CONDITIONAL_TXT",
                "UINW_SS_DIVERT_CHECK_STATUS_ALL", "MENU_CF_CHECK_ALL_TXT",
                "UINW_SS_DIVERT_CANCEL_ALL", "DEACTIVATE_ALL_TXT");
        add("Look for Call barring under your SIM. Availability and passwords depend on the carrier. Make changes in Android.",
                new SystemPage[]{CALLS, STATUS, SIM},
                "UINW_SS_BARRING_ALL_OUTGOING", "MENU_BAOC_TXT",
                "UINW_SS_BARRING_OUTGOING_INTERNATIONAL", "MENU_BAIOC_TXT",
                "UINW_SS_BARRING_OUTGOING_INT_WHEN_ROAMING", "MENU_BAIOC_EX_HOME_TXT",
                "UINW_SS_BARRING_INCOMING", "MENU_BAIC_TXT",
                "UINW_SS_BARRING_INCOMING_WHEN_ROAMING", "MENU_BAIC_ROAM_TXT",
                "UINW_SS_BARRING_CANCEL_ALL", "DEACTIVATE_ALL_TXT",
                "UINW_SS_BARRING_CHANGE_PWD", "MENU_CHANGE_PWD_TXT");
        add("Select your SIM, then Additional settings and Call waiting if supported by your network.",
                new SystemPage[]{CALLS, STATUS, SIM},
                "UINW_SS_CALL_WAITING", "MENU_CALL_WAITING_TXT");
        add("Look for Caller ID in the additional calling settings for your SIM. Your carrier may restrict this option.",
                new SystemPage[]{CALLS, STATUS, SIM},
                "UINW_SS_CALLER_ID", "MENU_CALLER_ID_TXT");
        add("Choose who can interrupt Do not disturb in Android. Other calls can still arrive. This is a notification policy.",
                new SystemPage[]{POLICY, CALLS},
                "AllowedCallers_Id", "MENU_SCREENING_TXT");
        add("Connect a data cable and enable USB tethering in Android. The carrier may charge for mobile data.",
                new SystemPage[]{TETHER, CABLE, CONNECTION},
                "MenuItem_USB_Internet_Toggle_ONOFF_ID", "MENU_LC_USB_TURN_ON_TXT");
        add("Select the SIM for mobile data in Android. Tethering uses the active data plan.",
                new SystemPage[]{SIM, APN, CONNECTION, TETHER},
                "MenuItem_USB_Internet_Account_ID", "MENU_LC_USB_DATA_ACCOUNTS_TXT");
        add("When connected by cable, select File transfer on your phone. Some phones only offer this through the USB notification. Android uses MTP.",
                new SystemPage[]{CABLE, USB, STORAGE},
                "USB_Mass_Storage", "MENU_USB_MASS_STORAGE_TXT");
        add("Pair your device in Bluetooth settings. Enable Bluetooth tethering in Android to share data if supported.",
                new SystemPage[]{TETHER, BLUETOOTH, CONNECTION},
                "MenuItem_Bt_Internet", "MENU_LC_BT_INTERNET_TXT");
        add("Android manages accounts and sync schedules. Review the selected account before changing sync options.",
                new SystemPage[]{SYNC, CONNECTION, WIRELESS, WIFI},
                "Settings_Synchronisation", "MENU_SYNCH_SYNCHRONISATION_TXT");
        add("Review device administrators in Android security settings. Your organization may restrict changes.",
                new SystemPage[]{ADMIN, SECURITY},
                "Settings_DeviceManagement", "MENU_PHONE_MGMT_TXT");
        add("Check for Android updates on your device. This does not install Sony firmware.",
                new SystemPage[]{UPDATE},
                "Fota_Discovery_Id", "MENU_FOTA_DISCOVERY_TITLE_TXT");
        add("Look for SIM lock in Android security settings. Incorrect PIN attempts can lock your SIM.",
                new SystemPage[]{SECURITY, STATUS},
                "UILocks_Cardlock_Id", "SEC_SIM_LOCK_MENU_TXT");
        add("Start Android voice control. Your voice service may use the microphone and the network.",
                new SystemPage[]{VOICE},
                "VoiceControl_VoiceDial_Id", "VC_VAD_TXT");
        add("Open the Android SIM toolkit when provided by your SIM and phone. Network services may incur charges.",
                new SystemPage[]{TOOLKIT, STATUS},
                "SimApplicationToolkit", "MENU_SAT_DEFAULT_MAIN_MENU_HEADER_TXT");
        add("Review radio type and service here. Look for preferred network type in Android mobile settings.",
                new SystemPage[]{STATUS, MOBILE, SIM},
                "TechMode", "MENU_TECHMODE_TXT",
                "UINW_NET_SYSTEM_MODE_SWITCH", "NET_GSM_3G_NETWORKS_TXT");
        add("Select the SIM and network in Android. Automatic network selection may need to be disabled for a manual search.",
                new SystemPage[]{NETWORK, STATUS, MOBILE, SIM},
                "UINW_NET_NEW_SEARCH", "MENU_NEW_SEARCH_TXT",
                "UINW_NET_SELECT_NET", "MENU_SELECT_NET_TXT",
                "UINW_NET_SEARCH_MODE", "MENU_SEARCH_MODE_TXT",
                "UINW_NET_PREFERRED_LIST", "MENU_PREF_LIST_TXT");
        add("Review your active connection and manage mobile data or Wi-Fi in Android. Apps may reconnect automatically.",
                new SystemPage[]{CONNECTION, MOBILE, WIRELESS, WIFI, DATA_USAGE},
                "UINW_PS_CLOSE_CONNECTION", "CM_CLOSE_CONNECTIONS_TXT");
    }

    interface Backend {
        NetworkSnapshot read();
        boolean open(SystemPage page);
    }
    private final SonyUi ui;
    private final Backend backend;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private Future<?> pending;
    private int generation, selected, scroll;
    private String id, body;
    private Route route;
    private boolean report, active;

    public SonyConnectionsApp(SonyUi ui){
        this(ui,new Backend(){
            public NetworkSnapshot read(){return NetworkSnapshot.read(ui.activity.getApplicationContext());}
            public boolean open(SystemPage page){return page.open(ui.activity);}
        });
    }
    SonyConnectionsApp(SonyUi ui,Backend backend){this.ui=ui;this.backend=backend;}
    @Override public String appId(){return "connections";}
    @Override public boolean open(String entry,Bundle args){
        Route next=routes.get(entry);
        if(next==null)return false;
        cancel();route=next;id=entry;selected=scroll=0;report=false;body=null;
        return true;
    }
    private SystemPage choice(){return route.choices[selected];}
    private void cancel(){
        generation++;
        if(pending!=null)pending.cancel(true);
        pending=null;
    }
    private void refresh(){
        cancel();
        body="Reading...";
        int ticket=generation;
        SystemPage page=choice();
        pending=worker.submit(()->{
            String result;
            try{
                NetworkSnapshot snapshot=backend.read();
                result=page==CABLE?snapshot.usb:page==WIRELESS?snapshot.wifi:
                        page==CONNECTION?snapshot.data:snapshot.mobile;
            }catch(RuntimeException denied){result="Status unavailable";}
            String current=result;
            main.post(()->{
                if(!active||ticket!=generation)return;
                body=current;pending=null;scroll=Math.min(scroll,maxScroll());ui.invalidate();
            });
        });
    }
    private int maxScroll(){return Math.max(0,ui.wrap(body,20,230).size()-9);}
    @Override public void draw(Canvas c)throws IOException{
        if(route==null)return;
        String title=ui.label(route.title);
        if(body!=null){
            ui.message(c,report?choice().label:title,body,scroll,report?"Refresh":ui.text("OK"),"");
            return;
        }
        ArrayList<String> labels=new ArrayList<>();
        for(SystemPage page:route.choices)labels.add(page.label);
        ui.list(c,title,labels,selected,ui.text("Select"),ui.text("Help"));
        ui.centered(c,choice().report()?"Read only":"Opens Android",274,17,ui.artwork.color("Text"));
    }
    @Override public boolean key(int key,int unicode,int repeat){
        if(route==null||key==END)return false;
        if(!active)return true;
        boolean accept=key==SELECT||key==LSK;
        if(key==UP||key==DOWN){
            int step=key==UP?-1:1;
            if(body==null)selected=Math.floorMod(selected+step,route.choices.length);
            else scroll=Math.max(0,Math.min(scroll+step,maxScroll()));
        }else if(repeat==0){
            if(body!=null){
                if(accept&&report)refresh();
                else if(accept||key==BACK||key==RSK){cancel();body=null;report=false;scroll=0;}
            }else if(key==BACK)ui.exit();
            else if(key==RSK)body=route.help;
            else if(accept){
                if(choice().report()){report=true;refresh();}
                else if(!backend.open(choice()))body=choice().label+" is unavailable on this phone.";
            }
        }
        ui.invalidate();
        return true;
    }
    @Override public Bundle save(){
        Bundle out=new Bundle();
        out.putString("entry",id);out.putInt("selected",selected);out.putInt("scroll",scroll);
        out.putBoolean("report",report);out.putBoolean("help",route!=null&&route.help.equals(body));
        return out;
    }
    @Override public void restore(Bundle state){
        if(state==null||!open(state.getString("entry"),null)){ui.exit();return;}
        selected=Math.max(0,Math.min(state.getInt("selected"),route.choices.length-1));
        report=choice().report()&&state.getBoolean("report");
        if(!report&&state.getBoolean("help"))body=route.help;
        if(report||body!=null)scroll=Math.max(0,Math.min(256,state.getInt("scroll")));
    }
    @Override public void pause(){active=false;cancel();}
    @Override public void resume(){active=true;if(report&&pending==null)refresh();}
    @Override public void destroy(){pause();worker.shutdownNow();}
}
