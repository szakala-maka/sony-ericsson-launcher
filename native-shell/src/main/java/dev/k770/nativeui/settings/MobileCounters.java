package dev.k770.nativeui.settings;

import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.net.TrafficStats;
import android.os.Bundle;
import android.os.SystemClock;
import android.provider.Settings;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import java.util.Arrays;
import java.util.Locale;
import static dev.k770.nativeui.SonyApp.*;

/** Mobile interfaces only. Android reports since boot and can return UNSUPPORTED. */
final class MobileCounters {
    private final SonyUi ui;
    private final Paint ink=new Paint();
    private long start,tx,rx,now,sent,received;
    private boolean more,unavailable;
    private int scroll,option;

    MobileCounters(SonyUi ui){this.ui=ui;reset();}
    private void sample(){
        now=SystemClock.elapsedRealtime();
        try{
            sent=TrafficStats.getMobileTxBytes();
            received=TrafficStats.getMobileRxBytes();
        }catch(RuntimeException unsupported){sent=received=-1;}
    }
    private void reset(){sample();start=now;tx=sent;rx=received;scroll=0;}
    private String text(String english){
        try{return ui.text(english);}catch(IOException missing){return english;}
    }
    private static String bytes(long value,long base){
        if(base<0||value<base)return "Unavailable";
        return String.format(Locale.ROOT,"%,d B",value-base);
    }
    private void group(Canvas c,int y,String title,long s,long r,long time)throws IOException{
        ui.text(c,title,9,y,22,Color.BLACK);
        ui.text(c,text("Sent:"),9,y+24,22,Color.BLACK);
        ui.text(c,bytes(sent,s),9,y+48,20,Color.BLACK);
        ui.text(c,text("Received:"),9,y+72,22,Color.BLACK);
        ui.text(c,bytes(received,r),9,y+96,20,Color.BLACK);
        c.drawBitmap(ui.artwork.icon(62209),9,y+104,null);
        long seconds=Math.max(0,now-time)/1000;
        ui.text(c,String.format(Locale.ROOT,"%d:%02d:%02d",seconds/3600,seconds/60%60,seconds%60),
                41,y+121,21,Color.BLACK);
    }
    void draw(Canvas c)throws IOException{
        String title=ui.label("GPRS_DATA_COUNTERS_TXT");
        if(unavailable){
            ui.message(c,title,"Android data usage settings are unavailable.",0,text("OK"),null);
            return;
        }
        if(SystemClock.elapsedRealtime()-now>=1000)sample();
        ui.title(c,title);
        ink.setColor(0xb3000000);
        c.drawRect(6,69,231,70,ink);c.drawRect(6,70,7,283,ink);
        c.drawRect(230,70,231,283,ink);c.drawRect(6,283,231,284,ink);
        ink.setColor(0xccf6f6f6);c.drawRect(7,70,230,283,ink);
        int save=c.save();c.clipRect(7,70,221,283);
        group(c,90-scroll,"Mobile since reset",tx,rx,start);
        group(c,249-scroll,"Mobile since boot",0,0,0);
        c.restoreToCount(save);
        ink.setColor(ui.artwork.color("Scrollbar_background"));c.drawRect(221,70,230,283,ink);
        ink.setColor(ui.artwork.color("Scrollbar_slider"));c.drawRect(222,71+scroll,229,186+scroll,ink);
        ui.softkeys(c,text("OK"),text("More"));
        if(more){
            c.drawColor(0x60ffffff);
            ui.messageMore(c,Arrays.asList(text("Reset"),"Android data usage"),option,text("Select"),text("Back"));
        }
    }
    boolean key(int key,int repeat){
        if(key==END)return false;
        if(repeat>0&&key!=UP&&key!=DOWN)return true;
        boolean ok=key==SELECT||key==LSK;
        if(unavailable)unavailable=false;
        else if(more){
            if(key==BACK||key==RSK)more=false;
            else if(key==UP||key==DOWN)option=1-option;
            else if(ok){
                more=false;
                if(option==0)reset();
                else try{ui.activity.startActivity(new Intent(Settings.ACTION_DATA_USAGE_SETTINGS));}
                catch(RuntimeException missing){unavailable=true;}
            }
        }else if(key==BACK||ok)ui.exit();
        else if(key==UP||key==DOWN)scroll=key==DOWN?96:0;
        else if(key==RSK){more=true;option=0;}
        ui.invalidate();return true;
    }
    Bundle save(){
        Bundle b=new Bundle();
        b.putLong("tx",tx);b.putLong("rx",rx);b.putLong("start",start);b.putInt("scroll",scroll);
        return b;
    }
    void restore(Bundle b){
        if(b==null||b.getLong("start")>now)return;
        tx=b.getLong("tx");rx=b.getLong("rx");start=b.getLong("start");scroll=b.getInt("scroll");
    }
}
