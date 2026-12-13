package dev.k770.nativeui.media;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.text.TextUtils;
import dev.k770.nativeui.RadioApps.Entry;
import dev.k770.nativeui.SonyEditor;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import java.util.List;

/** 240 x 320 Radio handoff and frequency notes, drawn using the active Sony theme. */
final class RadioView {
    private final SonyUi ui;
    private final android.text.TextPaint font=new android.text.TextPaint(Paint.ANTI_ALIAS_FLAG);

    RadioView(SonyUi ui){
        this.ui=ui;
        font.setTypeface(ui.artwork.regular);
    }

    private String t(String key){return RadioLabels.text(ui,key);}
    private String fit(String text,int size,int pixels){
        font.setTextSize(size);
        return TextUtils.ellipsize(text,font,pixels,TextUtils.TruncateAt.END).toString();
    }

    private static final int PANEL=60135, POINTER=60138, LARGE_ZERO=60139, DOT=60149,
            SMALL_ZERO=60151, RADIO=60163;
    private static final int INK=0xff252126;

    private void number(Canvas c,String digits,int center,int top,boolean large)throws IOException{
        int width=0;
        for(int i=0;i<digits.length();i++)width+=digits.charAt(i)=='.'?11:large?23:13;
        int x=center-width/2;
        for(int i=0;i<digits.length();i++){
            char ch=digits.charAt(i);
            int id=ch=='.'?DOT:(large?LARGE_ZERO:SMALL_ZERO)+(ch-'0');
            Bitmap image=ui.artwork.icon(id);
            c.drawBitmap(image,x,top,null);
            x+=image.getWidth();
        }
    }

    void home(Canvas c,String app,int slot,int frequency,String name,String left)throws IOException{
        // Fixed-size K770 panel, between status and softkeys. These are stored
        // notes. No speaker, RDS, stereo or reception indicators are asserted.
        c.drawBitmap(ui.artwork.icon(PANEL),0,28,null);
        c.drawBitmap(ui.artwork.icon(RADIO),4,29,null);
        ui.text(c,fit(t("Radio"),20,123),34,48,20,INK);
        ui.text(c,fit(t("Channels"),17,77),159,48,17,INK);
        c.drawBitmap(ui.artwork.icon(60133),193,52,null);
        c.drawBitmap(ui.artwork.icon(60125),193,109,null);
        number(c,(slot<9?"0":"")+(slot+1),208,75,false);
        if(frequency>0){
            number(c,RadioChannels.format(frequency),65,70,true);
            ui.text(c,fit(t("MHz"),17,42),134,84,17,INK);
            // The original artwork prints 87.5 to 108. Lower-band notes have
            // no position on this scale. Never clamp them to a false reading.
            if(frequency>=8750){
                int x=36+Math.round((frequency-8750)*.08f);
                c.drawBitmap(ui.artwork.icon(POINTER),x-7,228,null);
            }
            ui.centered(c,fit(name.isEmpty()?"Saved frequency":name,22,224),166,22,INK);
        }else{
            c.drawBitmap(ui.artwork.icon(60137),20,56,null);
            ui.centered(c,fit(t("[Empty]")+"  -  Down to add",20,226),166,20,INK);
        }
        ui.centered(c,"Android",191,17,INK);
        ui.centered(c,fit(app,22,226),218,22,INK);
        if(frequency>0){
            c.drawBitmap(ui.artwork.icon(60129),27,249,null);
            c.drawBitmap(ui.artwork.icon(60132),151,249,null);
            ui.centered(c,"Saved",274,18,INK);
        }
        ui.softkeys(c,left,t("More"));
    }

    void channels(Canvas c,RadioChannels channels,int selected)throws IOException{
        String[] rows=new String[RadioChannels.SIZE];
        for(int i=0;i<rows.length;i++){
            int value=channels.frequency(i);
            String name=channels.name(i);
            String detail=value==0?t("[Empty]"):RadioChannels.format(value)+
                    (name.isEmpty()?" "+t("MHz"):"  "+name);
            rows[i]=(i+1)+"  "+detail;
        }
        ui.securityRows(c,t("Channels"),rows,null,selected,
                channels.frequency(selected)==0?t("Add"):t("Select"),t("Back"));
    }

    void picker(Canvas c,List<Entry> items,int selected,String query)throws IOException{
        String[] rows=new String[items.size()];
        for(int i=0;i<rows.length;i++)rows[i]=items.get(i).label;
        String title=query.isEmpty()?"Choose app":fit(t("Search")+"  "+query,22,225);
        ui.securityRows(c,title,rows,null,selected,t("Select"),t("Back"));
    }

    void frequency(Canvas c,SonyEditor input)throws IOException{
        int value=RadioChannels.parse(input.text);
        String unit=t("MHz");
        ui.smallEditor(c,t("Channels"),"Frequency",input,t("OK"),t("Back"));
        String hint=value>0?RadioChannels.format(value)+" "+unit:"1017 = 101.7 "+unit;
        ui.text(c,hint,21,135,21,ui.artwork.color("Input_text"));
    }
}
