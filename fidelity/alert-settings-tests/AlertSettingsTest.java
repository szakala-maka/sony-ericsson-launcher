package dev.k770.nativeui.activity;

import android.content.SharedPreferences;
import android.os.Bundle;
import dev.k770.nativeui.NativeAndroidBridge.App;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import java.util.*;
import static dev.k770.nativeui.SonyApp.*;

public final class AlertSettingsTest {
    private final SonyUi ui=new SonyUi();
    private final SharedPreferences prefs=SonyEventsApp.prefs(ui.activity);
    private SonyEventsApp app=new SonyEventsApp(ui);

    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    private void press(int... keys)throws IOException{
        for(int key:keys)check(app.key(key,0,0),"key "+key);
        app.draw(null);
    }
    private void recreate()throws IOException{
        Bundle saved=app.save();
        app=new SonyEventsApp(ui);app.restore(saved);app.resume();press();
    }
    private Set<String> selected(){return prefs.getStringSet("alert-packages",Collections.emptySet());}
    private void selector()throws IOException{
        check(app.appId().equals("events")&&!app.open("other",null),"routing");
        check(app.open("Settings_RightNow_Id",null),"original entry");
        press();
        check(Arrays.equals(ui.labels,new String[]{"Activity menu","Pop-up"})&&ui.right.equals("Android")
                &&Arrays.equals(ui.icons,new int[]{58914,60983}),"original radios");
        press(DOWN,RSK);
        check(ui.title.equals("Android alerts")&&ui.selected==0&&ui.icons[0]==58912&&ui.icons[3]==58912
                &&ui.body.contains("Access not granted")&&ui.body.contains("Turn on"),"opt-in defaults");
        check(!app.key(END,0,0),"End delegated");
        app.key(SELECT,0,1);
        recreate();
        check(prefs.writes==0&&ui.host.starts==0,"no automatic changes");
        press(BACK);
        check(ui.title.equals("New events")&&ui.selected==1&&ui.exits==0,"back to unsaved row");
        press(LSK);
        check(SonyEventsApp.popup(ui.activity)&&ui.exits==1,"original save");
    }
    private void picker()throws IOException{
        List<App> apps=ui.host.apps;
        apps.add(new App("Mail","example.mail"));
        apps.add(new App("Mail alias","example.mail"));
        apps.add(new App("Mail","other.mail"));
        check(app.open("AndroidAlerts",new Bundle()),"direct setup");
        press(DOWN,SELECT);
        check(ui.labels.length==2&&ui.body.contains("example.mail")&&selected().isEmpty(),"group and distinguish");
        press(SELECT);
        check(ui.icons[0]==58916&&ui.icons[1]==58912&&ui.left.equals("Unmark")
                &&selected().equals(Collections.singleton("example.mail")),"mark exactly one package");
        check(!prefs.getBoolean("app-alerts",false)&&ui.host.starts==0,"independent of switch and access");
        apps.add(0,new App("Calendar","example.calendar"));
        app.resume();press();
        check(ui.selected==1&&ui.icons[1]==58916,"refresh preserves focus");
        Collections.reverse(apps);recreate();
        check(ui.body.contains("example.mail")&&ui.icons[ui.selected]==58916,"recreate by package");
        press(LSK);
        check(selected().isEmpty()&&ui.left.equals("Mark"),"unmark");
        press(SELECT);
        apps.clear();app.resume();press(UP,SELECT);
        check(ui.body.contains("No Android apps")&&selected().size()==1,"empty catalog is inert");
        for(int i=0;i<8;i++)apps.add(new App("App "+i,"app."+i));
        app.resume();press(RIGHT);
        check(ui.body.contains("app.5"),"page right");
        press(SELECT,LEFT,UP);
        check(ui.body.contains("app.7")&&selected().equals(new HashSet<>(Arrays.asList("app.5","example.mail"))),
                "wrap and preserve previous selections");
        press(RSK);
        check(ui.selected==1&&ui.labels[1].contains("(2)"),"return to Choose apps");
    }
    private void access()throws IOException{
        int writes=prefs.writes;
        press(DOWN,LSK);
        check(ui.title.equals("Access")&&ui.left.equals("Open settings")&&ui.body.contains("broad notification access")
                &&ui.body.contains("only app identity and counts"),"access explanation");
        app.key(SELECT,0,1);
        recreate();
        check(ui.host.starts==0&&ui.title.equals("Access"),"no implicit settings launch");
        ui.host.unavailable=true;press(SELECT);
        check(ui.body.contains("Settings unavailable"),"settings failure");
        ui.host.unavailable=false;press(LSK);
        check(ui.host.starts==2&&"android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS".equals(ui.host.action),
                "explicit listener settings");
        AppAlertService.granted=true;app.resume();press();
        check(ui.body.contains("Granted, disconnected"),"grant does not mean connected");
        AppAlertService.connected=true;press(BACK);
        check(ui.selected==2&&ui.body.contains("Granted, connected")&&prefs.writes==writes,"access leaves prefs unchanged");
        press(DOWN,SELECT);
        check(prefs.getBoolean("alert-interrupt",false)&&!prefs.getBoolean("app-alerts",false),"separate interrupt switch");
        press(DOWN,SELECT);
        check(ui.icons[0]==58916&&ui.icons[3]==58916&&prefs.getBoolean("app-alerts",false),"opt in");
        press(SELECT);
        check(!prefs.getBoolean("app-alerts",true)&&selected().size()==2&&SonyEventsApp.popup(ui.activity),"opt out");
        AppAlertService.granted=false;AppAlertService.connected=false;recreate();
        check(ui.body.contains("Access not granted"),"revocation");
        press(BACK);
        check(ui.exits==2,"direct Back returns to caller");
    }
    private void oldState()throws IOException{
        app.restore(null);press();
        check(ui.title.equals("New events")&&ui.selected==1,"null state");
        Bundle old=new Bundle();old.putInt("row",0);app.restore(old);press();
        check(ui.selected==0,"original state");
        Bundle bad=new Bundle();bad.putInt("row",Integer.MAX_VALUE);bad.putInt("page",-1);
        old.putBundle("alerts",bad);app.restore(old);press();
        check(ui.title.equals("Android alerts")&&ui.selected==3,"invalid indices");
    }
    public static void main(String[] args)throws IOException{
        AlertSettingsTest test=new AlertSettingsTest();
        test.selector();test.picker();test.access();test.oldState();
        System.out.println("Alert settings host checks passed");
    }
}
