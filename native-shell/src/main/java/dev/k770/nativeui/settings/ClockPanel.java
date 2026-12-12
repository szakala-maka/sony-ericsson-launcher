package dev.k770.nativeui.settings;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.Bundle;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import static dev.k770.nativeui.SonyApp.*;

/** Original Input2 art, native field editing and independent display preferences. */
final class ClockPanel {
    interface Host {void back();void options();void request(String value,boolean date,String label);}
    final ClockDraft draft;
    private final SonyUi ui;
    private final Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final String[] choices;
    private int selected;
    private boolean formats;
    private String warning="";
    ClockPanel(SonyUi ui,boolean date){
        this.ui=ui;
        draft=new ClockDraft(date,SonyClock.at(System.currentTimeMillis()),SonyClock.wide(ui.activity),SonyClock.choice(ui.activity,true));
        choices=date?ClockDraft.DATES:ClockDraft.TIMES;
        ink.setTypeface(ui.artwork.regular);
    }
    void draw(Canvas c)throws IOException{
        if(formats){
            int first=Math.max(0,selected-6),checked=SonyClock.choice(ui.activity,draft.date);
            String[] labels=java.util.Arrays.copyOfRange(choices,first,Math.min(first+7,choices.length));
            int[] icons=new int[labels.length];
            for(int i=0;i<icons.length;i++)icons[i]=i+first==checked?58914:60983;
            ui.choiceRows(c,draft.date?"Date format":"Time format",labels,icons,selected-first,0,"Select","","");
            return;
        }
        c.drawBitmap(ui.artwork.themeImage("Input_small_image"),0,64,null);
        ui.title(c,draft.date?"Date":"Time");
        c.drawBitmap(ui.artwork.icon(draft.date?60203:60204),10,80,null);
        int color=ui.artwork.color("Input_text");
        ink.setTextSize(draft.date?25:36);
        String[] parts=draft.tokens();
        float x=(240-ink.measureText(draft.display()))/2f;
        int y=draft.date?204:207;
        for(int i=0;i<parts.length;i++){
            if(i!=0){
                String separator=draft.separator(i-1);ink.setColor(color);
                c.drawText(separator,x,y,ink);x+=ink.measureText(separator);
            }
            String part=draft.value(parts[i]);float width=ink.measureText(part);
            ink.setColor(color);
            if(i==draft.index&&!draft.complete){
                if(draft.pending.isEmpty())ink.setAlpha(30);
                else part=draft.pending+"____".substring(0,(parts[i].equals("YYYY")?4:2)-draft.pending.length());
            }
            c.drawText(part,x,y,ink);x+=width;
        }
        if(warning.isEmpty())ui.centered(c,"( "+draft.format()+" )",255,23,color);
        else ui.centered(c,warning,255,18,color);
        ui.softkeys(c,"Save","Format");
    }
    void key(int key,int unicode,int repeat,Host host){
        boolean accept=key==SELECT||key==LSK;
        if(repeat!=0&&key!=UP&&key!=DOWN&&key!=LEFT&&key!=RIGHT)return;
        warning="";
        if(formats){
            if(key==BACK||key==RSK||key==END)formats=false;
            else if(key==UP||key==DOWN)selected=Math.floorMod(selected+(key==UP?-1:1),choices.length);
            else if(accept){
                SonyClock.prefs(ui.activity).edit().putInt(draft.date?"date":"time",selected).apply();
                draft.wide=SonyClock.wide(ui.activity);draft.pattern=SonyClock.choice(ui.activity,true);
                draft.index=0;draft.pending="";draft.complete=false;formats=false;
            }
        }else if(key==BACK||key==END)host.back();
        else if(key==RSK){formats=true;selected=SonyClock.choice(ui.activity,draft.date);}
        else if(key==MENU||unicode=='#')host.options();
        else if(key==UP||key==DOWN)draft.step(key==UP?1:-1);
        else if(key==LEFT||key==RIGHT)draft.move(key==LEFT?-1:1);
        else if(key==CLEAR){
            if(!draft.pending.isEmpty())draft.pending=draft.pending.substring(0,draft.pending.length()-1);
            else draft.move(-1);
        }else if(unicode>='0'&&unicode<='9'){
            if(!draft.digit(unicode-'0'))warning="Check the selected field.";
        }else if(accept){
            try{host.request(draft.canonical(),draft.date,draft.display());}
            catch(IllegalArgumentException ex){warning=ex.getMessage();}
        }
        ui.invalidate();
    }
    Bundle save(){
        Bundle b=new Bundle();
        b.putIntArray("parts",new int[]{draft.year,draft.month,draft.day,draft.hour,draft.minute,draft.index});
        b.putBoolean("complete",draft.complete);b.putString("pending",draft.pending);b.putBoolean("formats",formats);b.putInt("selected",selected);
        return b;
    }
    void restore(Bundle b){
        if(b==null)return;
        int[] v=b.getIntArray("parts");if(v==null||v.length!=6)return;
        draft.year=v[0];draft.month=v[1];draft.day=v[2];draft.hour=v[3];draft.minute=v[4];
        draft.complete=b.getBoolean("complete");draft.index=Math.min(draft.tokens().length-1,v[5]);draft.pending=b.getString("pending","");
        formats=b.getBoolean("formats");selected=b.getInt("selected");
    }
}
