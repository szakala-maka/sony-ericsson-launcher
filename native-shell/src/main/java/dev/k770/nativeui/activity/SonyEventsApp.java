package dev.k770.nativeui.activity;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.os.Bundle;
import dev.k770.nativeui.*;
import java.io.IOException;

/** Settings > General > New events, as seen in original frames 043-045. */
public final class SonyEventsApp implements SonyApp {
    private static final String[] OPTIONS={"Activity menu","Pop-up"};
    private final SonyUi ui;
    private int selected;
    private AlertSettings alerts;
    private boolean direct;
    public SonyEventsApp(SonyUi ui){this.ui=ui;}
    static SharedPreferences prefs(Context context){return context.getSharedPreferences("sony-activity-v1",0);}
    static boolean popup(Context context){return prefs(context).getBoolean("popup",false);}
    @Override public String appId(){return "events";}
    @Override public boolean open(String id,Bundle args){
        if(!"Settings_RightNow_Id".equals(id)&&!"AndroidAlerts".equals(id))return false;
        direct="AndroidAlerts".equals(id);
        alerts=direct?new AlertSettings(ui):null;
        if(direct&&args!=null)alerts.focusApp(args.getString("package",""));
        selected=popup(ui.activity)?1:0;return true;
    }
    @Override public void resume(){if(alerts!=null)alerts.resume();}
    @Override public void draw(Canvas c)throws IOException{
        if(alerts!=null){alerts.draw(c);return;}
        int[] icons={60983,60983};icons[popup(ui.activity)?1:0]=58914;
        ui.choiceRows(c,"New events",OPTIONS,icons,selected,0,"Select","Android","");
    }
    @Override public boolean key(int key,int unicode,int repeat){
        if(key==END)return false;
        if(repeat!=0&&key!=UP&&key!=DOWN&&key!=LEFT&&key!=RIGHT)return true;
        if(alerts!=null){
            if(!alerts.key(key)){
                alerts=null;
                if(direct)ui.exit();
            }
        }else if(key==UP||key==DOWN)selected=1-selected;
        else if(key==BACK)ui.exit();
        else if(key==RSK)alerts=new AlertSettings(ui);
        else if(key==SELECT||key==LSK){
            prefs(ui.activity).edit().putBoolean("popup",selected==1).apply();ui.exit();
        }
        ui.invalidate();return true;
    }
    @Override public Bundle save(){
        Bundle b=new Bundle();b.putInt("row",selected);
        if(alerts!=null){b.putBoolean("direct",direct);b.putBundle("alerts",alerts.save());}
        return b;
    }
    @Override public void restore(Bundle state){
        open("Settings_RightNow_Id",null);
        if(state==null)return;
        selected=state.getInt("row",selected)==1?1:0;
        Bundle setup=state.getBundle("alerts");
        if(setup!=null){
            direct=state.getBoolean("direct");
            alerts=new AlertSettings(ui);
            alerts.restore(setup);
        }
    }
}
