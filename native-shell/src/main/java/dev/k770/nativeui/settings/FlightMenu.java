package dev.k770.nativeui.settings;

import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.Bundle;
import android.provider.Settings;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import static dev.k770.nativeui.SonyApp.*;

/** General > Flight mode controls the cold-start menu. Android owns the actual radio. */
public final class FlightMenu {
    private final SonyUi ui;
    private final boolean startup;
    private final Runnable controls;
    private final Paint ink=new Paint();
    private int selected,scroll;
    private boolean info,review,unavailable;

    public static boolean enabled(Context context){
        return context.getSharedPreferences("sony-flight",0).getBoolean("show",false);
    }
    FlightMenu(SonyUi ui,boolean startup,Runnable controls){
        this.ui=ui;this.startup=startup;this.controls=controls;
        selected=(startup?airplane():enabled(ui.activity))?1:0;
    }
    private boolean airplane(){
        return Settings.Global.getInt(ui.activity.getContentResolver(),Settings.Global.AIRPLANE_MODE_ON,0)!=0;
    }
    boolean coversStatus(){return startup&&!info&&!review;}
    private String text(int id)throws IOException{return ui.artwork.language.slot(id);}
    void draw(Canvas c)throws IOException{
        if(info){
            ui.message(c,text(selected==0?2014:2012),text(selected==0?2013:2011),scroll,ui.text("OK"),"");
        }else if(review){
            String instruction=unavailable?"Android airplane mode settings are unavailable.":
                    "Open Android settings to turn airplane mode "+(selected==0?"off":"on")+"? Check the switch there before continuing.";
            ui.message(c,text(selected==0?2014:2012),instruction,scroll,ui.text(unavailable?"OK":"Open"),ui.text("Back"));
        }else if(!startup){
            int[] radios=enabled(ui.activity)?new int[]{60983,58914}:new int[]{58914,60983};
            ui.securityRows(c,text(2009),new String[]{text(2006),text(2008)},radios,selected,ui.text("Select"),ui.text("More"));
        }else{
            c.drawColor(0xff080008);
            ui.chrome.drawStatus(c,true,System.currentTimeMillis());
            ui.centered(c,text(2010),52,22,0xffc5c2c5);
            int y=ui.movingPanelY("flight",64+selected*64);
            ink.setColor(0xff6a6162);c.drawRect(0,y,231,y+58,ink);
            for(int i=0;i<2;i++){
                c.drawBitmap(ui.artwork.icon(i==0?60170:60169),4,71+64*i,null);
                ui.text(c,text(i==0?2014:2012),66,88+64*i,25,selected==i?0xffeeeaee:0xff4a4c4a);
            }
            ink.setColor(0xff4a4c4a);c.drawRect(57,225,175,226,ink);
            ui.text(c,ui.text("Select"),2,314,24,0xff7b7d7b);
            ink.setTextSize(24);ink.setTypeface(ui.artwork.regular);
            String help=ui.text("Info");
            ui.text(c,help,238-ink.measureText(help),314,24,0xff7b7d7b);
        }
    }
    void key(int key,int repeat){
        if(key==UP||key==DOWN){
            if(info||review)scroll=Math.max(0,Math.min(16,scroll+(key==UP?-1:1)));
            else selected=1-selected;
            return;
        }
        if(repeat!=0)return;
        boolean accept=key==SELECT||key==LSK;
        if(!accept&&key!=BACK&&key!=RSK&&key!=END)return;
        scroll=0;
        if(info){info=false;return;}
        if(review){
            review=false;
            if(accept&&!unavailable){
                try{
                    ui.activity.startActivity(new Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS));
                    ui.exit();
                }catch(RuntimeException missing){unavailable=review=true;}
            }else unavailable=false;
        }else if(key==RSK){
            if(startup)info=true;else controls.run();
        }else if(!accept)ui.exit();
        else if(!startup){
            ui.activity.getSharedPreferences("sony-flight",0).edit().putBoolean("show",selected==1).apply();
            ui.exit();
        }else if(airplane()==(selected==1))ui.exit();
        else review=true;
    }
    Bundle save(){
        Bundle b=new Bundle();
        b.putBoolean("startup",startup);b.putInt("choice",selected);b.putBoolean("info",info);return b;
    }
    void restore(Bundle state){
        selected=state.getInt("choice")==1?1:0;info=startup&&state.getBoolean("info");
    }
}
