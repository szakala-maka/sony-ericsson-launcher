package dev.k770.nativeui.shortcuts;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.os.Bundle;
import dev.k770.nativeui.*;
import java.io.IOException;
import java.util.*;

/** A separate navigation stack lets the user browse targets without opening them. */
public final class SonyShortcutsApp implements SonyApp {
    private static final String STORE="standby-shortcuts-v1";
    private static final String[] DEFAULTS={"options","apps","contacts","inbox"};
    private static final List<String> DIRECTIONS=Arrays.asList(
            "Navig. key up","Navig. key right","Navig. key down","Navig. key left");
    private static final List<String> MORE=Arrays.asList(
            "Sony menu","Android application","Android apps list","Launcher options","None","Reset key","Info","Activity menu");
    private enum Page { DIRECTIONS, MENU, MORE, APPS, INFO }
    private final SonyUi ui;
    private final NativeLauncherActivity host;
    private final SharedPreferences prefs;
    private NativeNavigation picker;
    private Page page;
    private int direction,row;
    private List<NativeAndroidBridge.App> apps=Collections.emptyList();

    public SonyShortcutsApp(SonyUi ui){
        this.ui=ui;
        host=(NativeLauncherActivity)ui.activity;
        prefs=host.getSharedPreferences(STORE,0);
    }
    public static String target(Context context,int direction){
        return context.getSharedPreferences(STORE,0).getString("key"+direction,DEFAULTS[direction]);
    }
    @Override public String appId(){return "shortcuts";}
    @Override public boolean open(String id,Bundle args){
        if(!"SetShortcuts_Id".equals(id))return false;
        direction=row=0;page=Page.DIRECTIONS;picker=host.newShortcutPicker();
        apps=hasApp()?host.shortcutApps():Collections.emptyList();
        return true;
    }
    private boolean hasApp(){
        for(int i=0;i<4;i++)if(target(host,i).startsWith("app:"))return true;
        return false;
    }
    private String label(OriginalMenu.Entry entry){
        if(entry!=null)try{return host.originalView.entryName(entry);}
        catch(IOException missing){return entry.id();}
        return "Unavailable";
    }
    private String value(int index){
        String key=target(host,index);
        switch(key){
            case "options":return "Launcher options";
            case "activity":return "Activity menu";
            case "apps":return "Android apps";
            case "contacts":return "Contacts";
            case "inbox":return "Inbox";
            case "none":return "<None>";
        }
        if(key.startsWith("menu:"))return label(picker.entryAtPath(key.substring(5)));
        for(NativeAndroidBridge.App app:apps)if(key.equals("app:"+app.componentId))return app.label;
        return "Unavailable";
    }
    private void assign(String key){
        SharedPreferences.Editor edit=prefs.edit();
        if(key==null)edit.remove("key"+direction);else edit.putString("key"+direction,key);
        edit.apply();page=Page.DIRECTIONS;row=0;
    }
    private void edit(){
        page=Page.MENU;picker.openMain();
        String key=target(host,direction);
        if(key.startsWith("menu:"))picker.focusEntry(key.substring(5));
    }
    private void more(){
        switch(row){
            case 0:edit();break;
            case 1:
                page=Page.APPS;row=0;apps=host.shortcutApps();
                for(int i=0;i<apps.size();i++)if(target(host,direction).equals("app:"+apps.get(i).componentId))row=i;
                break;
            case 2:assign("apps");break;
            case 3:assign("options");break;
            case 4:assign("none");break;
            case 5:assign(null);break;
            case 6:page=Page.INFO;break;
            case 7:assign("activity");break;
        }
    }
    @Override public boolean key(int key,int unicode,int repeat){
        boolean accept=key==SELECT||key==LSK;
        boolean arrow=key==UP||key==DOWN||key==LEFT||key==RIGHT;
        int step=key==UP||key==LEFT?-1:1;
        if(key==END)return false;
        if(!arrow&&repeat!=0)return true;
        if(key==BACK||key==CLEAR){
            if(page==Page.DIRECTIONS)ui.exit();
            else if(page==Page.MENU&&picker.screen()==NativeNavigation.Screen.LIST)picker.back();
            else if(page==Page.APPS||page==Page.INFO){row=page==Page.APPS?1:6;page=Page.MORE;}
            else page=Page.DIRECTIONS;
        }else switch(page){
            case DIRECTIONS:
                if(arrow)direction=(direction+step+4)%4;
                else if(accept)edit();
                else if(key==RSK){page=Page.MORE;row=0;}
                break;
            case MORE:
                if(arrow)row=(row+step+MORE.size())%MORE.size();
                else if(accept)more();
                else if(key==RSK)page=Page.DIRECTIONS;
                break;
            case INFO:
                if(accept||key==RSK)page=Page.MORE;
                break;
            case APPS:
                if(key==RSK){page=Page.MORE;row=1;}
                else if(!apps.isEmpty()){
                    if(arrow)row=Math.floorMod(row+step*(key==LEFT||key==RIGHT?7:1),apps.size());
                    else if(accept)assign("app:"+apps.get(row).componentId);
                }
                break;
            case MENU:
                boolean main=picker.screen()==NativeNavigation.Screen.MAIN;
                if(arrow)picker.move(step*(main&&(key==UP||key==DOWN)?3:1));
                else if(main&&unicode>0&&"123456789*0#".indexOf(unicode)>=0)
                    picker.selectIndex("123456789*0#".indexOf(unicode));
                else if(picker.selectedEntry()!=null){
                    if(accept&&picker.availableMenus().size()==1)picker.openChildMenu(0);
                    else if(accept||key==RSK)assign("menu:"+picker.selectedEntry().xml.path);
                }
                break;
        }
        ui.invalidate();return true;
    }
    @Override public void draw(Canvas canvas)throws IOException{
        List<String> labels=new ArrayList<>();
        switch(page){
            case DIRECTIONS:
                for(int i=0;i<4;i++)labels.add(value(i));
                ui.settingsPairs(canvas,"Shortcuts",DIRECTIONS,labels,direction,"Edit","More");break;
            case MENU:
                if(picker.screen()==NativeNavigation.Screen.MAIN)host.originalView.drawShortcutDesktop(canvas,picker);
                else{
                    for(OriginalMenu.Entry e:picker.entries())labels.add(label(e));
                    ui.list(canvas,label(picker.currentOwner()),labels,picker.selectedIndex(),"Select","Shortcut");
                }
                break;
            case MORE:ui.list(canvas,DIRECTIONS.get(direction),MORE,row,"Select","Back");break;
            case APPS:
                for(NativeAndroidBridge.App app:apps)labels.add(app.label);
                if(labels.isEmpty())ui.message(canvas,"Android apps","No Android apps found",0,"","Back");
                else ui.list(canvas,"Android apps",labels,row,"Shortcut","Back");
                break;
            case INFO:ui.message(canvas,"Shortcuts","Choose a key and press Edit. Select opens a folder. Shortcut assigns the item. Use More for Android apps or to reset the key. Hold Menu for launcher options.",0,"OK","");break;
        }
    }
    @Override public Bundle save(){
        Bundle out=new Bundle();out.putString("page",page.name());out.putInt("direction",direction);
        out.putInt("row",row);
        if(page==Page.MENU)out.putString("path",picker.saveState());
        if(page==Page.APPS&&!apps.isEmpty())out.putString("app",apps.get(row).componentId);
        return out;
    }
    @Override public void restore(Bundle state){
        open("SetShortcuts_Id",null);
        if(state==null)return;
        direction=Math.max(0,Math.min(3,state.getInt("direction")));
        row=Math.max(0,Math.min(MORE.size()-1,state.getInt("row")));
        page=Page.valueOf(state.getString("page","DIRECTIONS"));
        if(page==Page.MENU)picker.restoreState(state.getString("path"));
        if(page==Page.APPS){
            apps=host.shortcutApps();row=0;
            for(int i=0;i<apps.size();i++)if(apps.get(i).componentId.equals(state.getString("app")))row=i;
        }
    }
}
