package dev.k770.nativeui.activity;

import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.os.Bundle;
import android.provider.Settings;
import dev.k770.nativeui.NativeAndroidBridge;
import dev.k770.nativeui.NativeLauncherActivity;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import java.util.*;
import static dev.k770.nativeui.SonyApp.*;

/** Local opt-in and package choices are independent of Android notification access. */
final class AlertSettings {
    private static final String ENABLED="app-alerts", PACKAGES="alert-packages", INTERRUPT="alert-interrupt";
    private static final int SETUP=0, APPS=1, ACCESS=2, PAGE_SIZE=5;
    private final SonyUi ui;
    private final SharedPreferences prefs;
    private final List<NativeAndroidBridge.App> apps=new ArrayList<>();
    private int page,row,appRow,scroll;
    private String focus="";
    private boolean granted,settingsMissing;

    AlertSettings(SonyUi ui){
        this.ui=ui;
        prefs=SonyEventsApp.prefs(ui.activity);
        granted=AppAlertService.granted(ui.activity);
    }
    void resume(){
        granted=AppAlertService.granted(ui.activity);
        if(page==APPS)loadApps();
        ui.invalidate();
    }
    void focusApp(String pkg){
        if(pkg==null||pkg.isEmpty())return;
        focus=pkg;loadApps();
        if(pkg.equals(focus)){page=APPS;row=APPS;}
    }
    private void loadApps(){
        apps.clear();
        // Keep the host's label order, with just the first launcher activity for each package.
        Set<String> seen=new HashSet<>();
        for(NativeAndroidBridge.App app:((NativeLauncherActivity)ui.activity).shortcutApps()){
            if(!seen.add(app.packageName))continue;
            if(app.packageName.equals(focus))appRow=apps.size();
            apps.add(app);
        }
        appRow=Math.max(0,Math.min(appRow,apps.size()-1));
        if(!apps.isEmpty())focus=apps.get(appRow).packageName;
    }
    private Set<String> packages(){return prefs.getStringSet(PACKAGES,Collections.emptySet());}
    // The subscribed service refreshes counts when the switch or package set changes.
    private void toggle(String key){
        prefs.edit().putBoolean(key,!prefs.getBoolean(key,false)).apply();
    }
    private void mark(){
        Set<String> selected=new HashSet<>(packages());
        if(!selected.add(focus))selected.remove(focus);
        prefs.edit().putStringSet(PACKAGES,selected).apply();
    }
    private void openSettings(){
        settingsMissing=false;scroll=0;
        try{ui.activity.startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));}
        catch(RuntimeException unavailable){settingsMissing=true;}
    }
    /** False returns to the original selector or closes a direct entry. */
    boolean key(int key){
        if(key==BACK||key==RSK||key==CLEAR){
            if(page==SETUP)return false;
            page=SETUP;return true;
        }
        boolean accept=key==SELECT||key==LSK;
        boolean vertical=key==UP||key==DOWN;
        int step=key==UP||key==LEFT?-1:1;
        if(page==APPS){
            if(apps.isEmpty())return true;
            if(vertical||key==LEFT||key==RIGHT){
                appRow=Math.floorMod(appRow+step*(vertical?1:PAGE_SIZE),apps.size());
                focus=apps.get(appRow).packageName;
            }else if(accept)mark();
        }else if(page==ACCESS){
            if(accept)openSettings();
            else if(vertical){
                int last=ui.wrap(explanation(),20,230).size()-9;
                scroll=Math.max(0,Math.min(scroll+step,last));
            }
        }else if(vertical)row=Math.floorMod(row+step,4);
        else if(accept){
            switch(row){
                case 0:toggle(ENABLED);break;
                case APPS:page=APPS;loadApps();break;
                case ACCESS:page=ACCESS;scroll=0;settingsMissing=false;break;
                case 3:toggle(INTERRUPT);break;
            }
        }
        return true;
    }
    private String status(){
        if(!granted)return "Access not granted";
        return AppAlertService.connected()?"Granted, connected":"Granted, disconnected";
    }
    private String explanation(){
        return (settingsMissing?"Settings unavailable\n":"")+status()+"\n"
                +"Android grants broad notification access. This launcher uses only app identity and counts.\n"
                +(granted?"Manage access in Android settings.":"Allow K770 app alerts in Settings.");
    }
    private static int check(boolean marked){return marked?58916:58912;}
    void draw(Canvas c)throws IOException{
        if(page==APPS){drawApps(c);return;}
        if(page==ACCESS){
            ui.message(c,"Access",explanation(),scroll,"Open settings","Back");
            return;
        }
        boolean enabled=prefs.getBoolean(ENABLED,false),interrupt=prefs.getBoolean(INTERRUPT,false);
        int count=packages().size();
        String[] labels={"App alerts: "+(enabled?"On":"Off"),"Choose apps ("+count+")",
                "Access","Pop-up: "+(interrupt?"On":"Off")};
        int[] icons={check(enabled),0,0,check(interrupt)};
        String action=row==0||row==3?(icons[row]==58916?"Turn off":"Turn on"):"Select";
        ui.choiceRows(c,"Android alerts",labels,icons,row,0,action,"Back","");
        int ink=ui.artwork.color("Text");
        ui.centered(c,status(),229,18,ink);
        String hint=!enabled?"Turn on App alerts":count==0?"Choose apps to include":
                !granted?"Select Access to allow":!AppAlertService.connected()?"Waiting for connection":"App alerts ready";
        ui.centered(c,hint,254,17,ink);
        if(row==3)ui.centered(c,"Show alerts on standby",280,16,ink);
    }
    private void drawApps(Canvas c)throws IOException{
        if(apps.isEmpty()){
            ui.message(c,"Choose apps","No Android apps found",0,"","Back");return;
        }
        int first=appRow/PAGE_SIZE*PAGE_SIZE,n=Math.min(PAGE_SIZE,apps.size()-first);
        String[] labels=new String[n];
        int[] icons=new int[n];
        Set<String> selected=packages();
        for(int i=0;i<n;i++){
            NativeAndroidBridge.App app=apps.get(first+i);
            labels[i]=app.label;
            icons[i]=check(selected.contains(app.packageName));
        }
        ui.choiceRows(c,"Choose apps",labels,icons,appRow-first,0,selected.contains(focus)?"Unmark":"Mark",
                "Back",(appRow+1)+" / "+apps.size());
        List<String> identity=ui.wrap(focus,15,230);
        for(int i=0;i<Math.min(identity.size(),2);i++)
            ui.centered(c,identity.get(i),250+i*17,15,ui.artwork.color("Text"));
    }
    Bundle save(){
        Bundle b=new Bundle();
        b.putInt("page",page);b.putInt("row",row);b.putString("package",focus);
        return b;
    }
    void restore(Bundle b){
        int saved=b.getInt("page");
        page=saved==APPS||saved==ACCESS?saved:SETUP;
        row=page==SETUP?Math.max(0,Math.min(3,b.getInt("row"))):page;
        focus=b.getString("package","");
        if(page==APPS)loadApps();
    }
}
