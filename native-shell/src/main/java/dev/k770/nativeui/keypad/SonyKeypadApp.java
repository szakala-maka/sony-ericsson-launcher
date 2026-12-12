package dev.k770.nativeui.keypad;

import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.os.Bundle;
import dev.k770.nativeui.SonyApp;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;

/** Sony Security > Automatic keylock. Android lock delay remains under Phone lock. */
public final class SonyKeypadApp implements SonyApp {
    private final SonyUi ui;
    private final SharedPreferences prefs;
    private int row;
    public SonyKeypadApp(SonyUi ui){
        this.ui=ui;
        prefs=ui.activity.getSharedPreferences("sony-keypad",0);
    }
    public boolean automatic(){return prefs.getBoolean("automatic",false);}
    @Override public String appId(){return "keypad";}
    @Override public boolean open(String id,Bundle args){
        if(!"Settings_AutoKeylock_Id".equals(id))return false;
        row=automatic()?0:1;
        return true;
    }
    @Override public void draw(Canvas c)throws IOException{
        int on=58914,off=60983;
        ui.securityRows(c,ui.text("Automatic keylock"),new String[]{ui.text("On"),ui.text("Off")},
                automatic()?new int[]{on,off}:new int[]{off,on},row,ui.text("Select"),"");
    }
    @Override public boolean key(int key,int unicode,int repeat){
        if(key==UP||key==DOWN){row=1-row;ui.invalidate();}
        else if(repeat==0&&(key==LSK||key==SELECT)){
            prefs.edit().putBoolean("automatic",row==0).apply();
            ui.exit();
        }else if(key==BACK||key==END)ui.exit();
        return true;
    }
    @Override public Bundle save(){Bundle b=new Bundle();b.putInt("row",row);return b;}
    @Override public void restore(Bundle b){row=b.getInt("row",1)==0?0:1;}
}
