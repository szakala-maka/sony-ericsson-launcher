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
    public SonyEventsApp(SonyUi ui){this.ui=ui;}
    static SharedPreferences prefs(Context context){return context.getSharedPreferences("sony-activity-v1",0);}
    static boolean popup(Context context){return prefs(context).getBoolean("popup",false);}
    @Override public String appId(){return "events";}
    @Override public boolean open(String id,Bundle args){
        if(!"Settings_RightNow_Id".equals(id))return false;
        selected=popup(ui.activity)?1:0;return true;
    }
    @Override public void draw(Canvas c)throws IOException{
        int[] icons={60983,60983};icons[popup(ui.activity)?1:0]=58914;
        ui.choiceRows(c,"New events",OPTIONS,icons,selected,0,"Select","","");
    }
    @Override public boolean key(int key,int unicode,int repeat){
        if(key==UP||key==DOWN)selected=1-selected;
        else if(key==BACK||key==RSK)ui.exit();
        else if((key==SELECT||key==LSK)&&repeat==0){
            prefs(ui.activity).edit().putBoolean("popup",selected==1).apply();ui.exit();
        }else if(key==END)return false;
        ui.invalidate();return true;
    }
    @Override public Bundle save(){Bundle b=new Bundle();b.putInt("row",selected);return b;}
    @Override public void restore(Bundle state){selected=state==null?(popup(ui.activity)?1:0):state.getInt("row")==1?1:0;}
}
