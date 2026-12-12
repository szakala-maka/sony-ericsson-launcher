package dev.k770.nativeui.writing;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.os.Bundle;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import static dev.k770.nativeui.SonyApp.*;

/** General > Language > Writing language. Checked modes and active editor mode are separate. */
public final class WritingSettings {
    static final int ALL=127;
    static final int[] LABELS={2843,2919,2895,2821,2921,2817,0};
    static SharedPreferences prefs(Context context){return context.getSharedPreferences("sony-writing",0);}
    static int allowed(SharedPreferences prefs){
        int value=prefs.getInt("enabled",ALL)&ALL;
        return value==0?1:value;
    }
    static int active(SharedPreferences prefs){
        int mode=prefs.getInt("active",0),mask=allowed(prefs);
        return mode>=0&&mode<7&&(mask&(1<<mode))!=0?mode:Integer.numberOfTrailingZeros(mask);
    }
    static String name(SonyUi ui,int mode)throws IOException{
        return mode==6?"123...":ui.artwork.language.slot(LABELS[mode]);
    }
    private final SonyUi ui;
    private final SharedPreferences prefs;
    private int selected,mask;
    private boolean empty;
    public WritingSettings(SonyUi ui){
        this.ui=ui;prefs=prefs(ui.activity);
        mask=allowed(prefs);selected=Integer.numberOfTrailingZeros(mask);
    }
    public void draw(Canvas c)throws IOException{
        String title=ui.artwork.language.slot(1951);
        if(empty){ui.message(c,title,"Mark at least one writing language.",0,ui.text("OK"),"");return;}
        int[] icons=new int[7];String[] names=new String[7];
        for(int i=0;i<7;i++){
            icons[i]=(mask&(1<<i))!=0?58916:58912;
            names[i]=name(ui,i);
        }
        ui.securityRows(c,title,names,icons,selected,ui.text(icons[selected]==58916?"Unmark":"Mark"),ui.text("Save"));
    }
    public void key(int key,int repeat){
        if(empty){if(repeat==0)empty=false;return;}
        if(key==UP||key==DOWN)selected=Math.floorMod(selected+(key==UP?-1:1),7);
        else if(repeat==0){
            if(key==BACK||key==END)ui.exit();
            else if(key==SELECT||key==LSK)mask^=1<<selected;
            else if(key==RSK){
                if(mask==0){empty=true;return;}
                int mode=active(prefs);
                if((mask&(1<<mode))==0)mode=Integer.numberOfTrailingZeros(mask);
                prefs.edit().putInt("enabled",mask).putInt("active",mode).apply();
                ui.exit();
            }
        }
    }
    public Bundle save(){
        Bundle b=new Bundle();b.putInt("mask",mask);b.putInt("row",selected);return b;
    }
    public void restore(Bundle b){
        if(b==null)return;
        mask=b.getInt("mask",mask)&ALL;
        selected=Math.max(0,Math.min(6,b.getInt("row",selected)));
    }
}
