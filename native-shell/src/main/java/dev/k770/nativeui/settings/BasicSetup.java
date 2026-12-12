package dev.k770.nativeui.settings;

import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.Bundle;
import android.provider.Settings;
import dev.k770.nativeui.PhoneLanguage;
import dev.k770.nativeui.SonyUi;
import dev.k770.nativeui.setup.SetupArtwork;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import static dev.k770.nativeui.SonyApp.*;

/** General > Setup wizard. Time changes use the same explicit write boundary as Settings. */
final class BasicSetup implements ClockPanel.Host {
    enum Screen { LANGUAGE, TIME_QUESTION, TIME, DATE, SIM, CONTACTS, BACK_KEY, LONG_BACK,
        CLEAR_KEY, DONE, DOWNLOAD, LINKS, REVIEW, WAIT, RESULT, ERROR }
    interface Host {
        void exit();
        void androidLanguages();
        void clock(BasicSetup wizard,String value,boolean date);
    }
    private final SonyUi ui;
    private final Host host;
    private final PhoneLanguage language;
    private final SetupArtwork art;
    private final Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final boolean standalone;
    private final String[] languages={"","English","T\u00fcrk\u00e7e","\u0420\u0443\u0441\u0441\u043a\u0438\u0439",
            "\u0627\u0644\u0639\u0631\u0628\u064a\u0629","\u0423\u043a\u0440\u0430\u0457\u043d\u0441\u044c\u043a\u0430",
            "Az\u0259rbaycan"};
    private final int[] checks=new int[languages.length];
    private Screen screen,previous;
    private ClockPanel editor;
    private int selected,scroll;
    private String value,label,message;
    private long started=-1;

    BasicSetup(SonyUi ui,String entry,boolean links,Host host){
        this.ui=ui;this.host=host;
        language=ui.artwork.language;
        art=new SetupArtwork(ui);
        standalone="Settings_SetLanguage_Id".equals(entry);
        selected=language.selected();
        screen=entry.equals("ReadyToRun")?(links?Screen.LINKS:Screen.DOWNLOAD):Screen.LANGUAGE;
        if(screen!=Screen.LANGUAGE)selected=0;
    }
    private void go(Screen target){
        screen=target;scroll=0;started=-1;
        if(target==Screen.TIME||target==Screen.DATE)editor=new ClockPanel(ui,target==Screen.DATE);
        ui.invalidate();
    }
    private void error(String body){message=body;previous=screen;go(Screen.ERROR);}
    boolean full(){
        switch(screen){
            case TIME_QUESTION:case TIME:case DATE:case SIM:case BACK_KEY:case LONG_BACK:case CLEAR_KEY:return true;
            default:return false;
        }
    }
    private String t(int slot)throws IOException{return language.slot(slot);}
    private int lines(Canvas c,int slot,int baseline,boolean bold)throws IOException{
        int size=22;
        ink.setTypeface(bold?ui.artwork.bold:ui.artwork.regular);
        ink.setTextAlign(Paint.Align.CENTER);ink.setTextSize(size);ink.setColor(ui.artwork.color("Text"));
        String text=t(slot);
        List<String> rows;
        // The hand-wrapped English lessons already encode the measured line boundaries.
        if(language.english()&&(slot==7012||slot==7043||slot==7065))rows=Arrays.asList(text.split("\n"));
        else if(language.english()&&slot==7017)rows=breakWords(text,7,5,2);
        else if(language.english()&&slot==7018)rows=breakWords(text,4,3);
        else if(language.english()&&slot==7068)rows=breakWords(text,5,4);
        else rows=ui.wrap(text,size,233);
        for(String row:rows){
            int save=c.save();
            float width=ink.measureText(row);
            // Keep each measured line intact. Rehinting the font after setTextScaleX
            // can round individual glyph widths back up and crop the outer letters.
            if(width>230)c.scale(230/width,1,119,baseline);
            c.drawText(row,119,baseline,ink);
            c.restoreToCount(save);
            baseline+=24;
        }
        return baseline;
    }
    private static List<String> breakWords(String text,int... lengths){
        String[] words=text.trim().split("\\s+");
        List<String> lines=new java.util.ArrayList<>();
        int first=0;
        for(int count:lengths){
            int end=Math.min(words.length,first+count);
            if(first<end)lines.add(String.join(" ",Arrays.copyOfRange(words,first,end)));
            first=end;
        }
        if(first<words.length)lines.add(String.join(" ",Arrays.copyOfRange(words,first,words.length)));
        return lines;
    }
    void draw(Canvas c)throws IOException{
        int stage=-1,title=0;
        switch(screen){
            case LANGUAGE:
                languages[0]=t(19);
                Arrays.fill(checks,60983);checks[language.selected()]=58914;
                ui.securityRows(c,t(3736),languages,checks,selected,t(2270),standalone?t(2232):"");
                return;
            case TIME:case DATE:
                art.progress(c,0);
                editor.draw(c);
                return;
            case TIME_QUESTION:stage=0;title=7066;break;
            case SIM:stage=1;title=7052;break;
            case BACK_KEY:stage=2;title=7011;break;
            case LONG_BACK:stage=3;title=7042;break;
            case CLEAR_KEY:stage=4;title=7016;break;
            case DONE:title=7064;break;
            case CONTACTS:ui.message(c,t(7052),"Open Android Contacts to import from SIM? Choose Import or Manage SIM in Contacts if supported. Nothing is copied automatically.",scroll,t(1286),t(2238));return;
            case DOWNLOAD:ui.message(c,t(7063),t(7062)+"\nUse Android carrier settings for mobile data and MMS. The original Sony download service is unavailable.",scroll,t(2232),t(2976));return;
            case LINKS:ui.list(c,t(7063),Arrays.asList("Carrier settings","Access point names","Wireless settings"),selected,t(1286),t(2976));return;
            case REVIEW:ui.message(c,editor.draft.date?t(3784):t(3785),"Set Android "+(editor.draft.date?"date":"time")+" to "+label+"?",scroll,t(2291),t(2238));return;
            case WAIT:ui.message(c,t(7066),"Applying...",0,"","");return;
            case ERROR:case RESULT:ui.message(c,t(7064),message,scroll,t(2243),"");return;
        }
        if(stage>=0)art.progress(c,stage);
        ui.centered(c,t(title),52,22,ui.artwork.color("Title_text"));
        int save=c.save();
        c.clipRect(0,64,240,290);
        c.translate(0,-24*scroll);
        int y=83;
        if(stage==0)y=lines(c,7061,y,true);
        else if(stage==1){
            y=lines(c,7019,y,false);y=lines(c,7065,y,false);y=lines(c,7020,y,true);
        }else if(stage<0){
            y=lines(c,7018,y,true);y=lines(c,7068,y,false);
        }else{
            long now=ui.animationTime();
            if(started<0||now<started)started=now;
            art.tutorial(c,stage,now-started);
            y=lines(c,stage==2?7012:stage==3?7043:7017,193,false);
        }
        maxScroll=Math.max(0,(y-83)/24-9);
        c.restoreToCount(save);
        if(stage<0)ui.softkeys(c,t(2243),"");
        else if(stage<2)ui.softkeys(c,t(2291),t(2238));
        else ui.softkeys(c,t(2169),t(2201));
    }
    private int maxScroll;
    public void back(){go(Screen.TIME_QUESTION);}
    public void options(){editor.key(RSK,0,0,this);}
    public void request(String value,boolean date,String label){
        this.value=value;this.label=label;
        go(Screen.REVIEW);
    }
    void result(String text){message=text;go(Screen.RESULT);}
    private void launch(Intent intent){
        try{
            ui.activity.startActivity(intent);
            if(screen==Screen.CONTACTS)go(Screen.BACK_KEY);
        }catch(RuntimeException unavailable){error("No Android handler is available for this action.");}
    }
    void key(int key,int unicode,int repeat){
        if(screen==Screen.TIME||screen==Screen.DATE){editor.key(key,unicode,repeat,this);return;}
        if(screen==Screen.WAIT||repeat>0&&key!=UP&&key!=DOWN)return;
        if(key==UP||key==DOWN){
            int d=key==DOWN?1:-1;
            if(screen==Screen.LANGUAGE||screen==Screen.LINKS)selected=Math.floorMod(selected+d,screen==Screen.LINKS?3:languages.length);
            else scroll=Math.max(0,Math.min(full()||screen==Screen.DONE?maxScroll:20,scroll+d));
            return;
        }
        boolean accept=key==SELECT||key==LSK;
        if(!accept&&key!=BACK&&key!=RSK&&key!=END)return;
        switch(screen){
            case LANGUAGE:
                if(accept){
                    try{language.select(selected);}
                    catch(IOException e){error("Phone language unavailable.");break;}
                    if(standalone)host.exit();else go(Screen.TIME_QUESTION);
                }else if(standalone&&key==RSK)host.androidLanguages();
                else host.exit();
                break;
            case TIME_QUESTION:
                if(key==BACK)go(Screen.LANGUAGE);
                else go(accept?Screen.TIME:Screen.SIM);
                break;
            case REVIEW:
                if(!accept){goEditor();break;}
                go(Screen.WAIT);
                host.clock(this,value,editor.draft.date);
                break;
            case RESULT:go(editor.draft.date?Screen.SIM:Screen.DATE);break;
            case SIM:go(accept?Screen.CONTACTS:key==BACK?Screen.TIME_QUESTION:Screen.BACK_KEY);break;
            case CONTACTS:
                if(accept)launch(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CONTACTS));
                else go(key==BACK?Screen.SIM:Screen.BACK_KEY);
                break;
            case BACK_KEY:case LONG_BACK:case CLEAR_KEY:
                if(accept)go(screen==Screen.BACK_KEY?Screen.LONG_BACK:screen==Screen.LONG_BACK?Screen.CLEAR_KEY:Screen.DONE);
                else if(key==BACK)go(screen==Screen.CLEAR_KEY?Screen.LONG_BACK:screen==Screen.LONG_BACK?Screen.BACK_KEY:Screen.SIM);
                else host.exit();
                break;
            case DONE:host.exit();break;
            case DOWNLOAD:if(accept){selected=0;go(Screen.LINKS);}else host.exit();break;
            case LINKS:
                if(!accept)go(Screen.DOWNLOAD);
                else launch(new Intent(selected==0?Settings.ACTION_NETWORK_OPERATOR_SETTINGS:
                        selected==1?Settings.ACTION_APN_SETTINGS:Settings.ACTION_WIRELESS_SETTINGS));
                break;
            case ERROR:go(previous);break;
            default:break;
        }
    }
    private void goEditor(){screen=editor.draft.date?Screen.DATE:Screen.TIME;scroll=0;ui.invalidate();}
    Bundle save(){
        Bundle b=new Bundle();
        Screen safe=screen==Screen.ERROR?previous:screen;
        if(safe==Screen.REVIEW||safe==Screen.WAIT||safe==Screen.RESULT)safe=editor.draft.date?Screen.DATE:Screen.TIME;
        b.putString("screen",safe.name());b.putInt("selected",selected);
        if(safe==Screen.TIME||safe==Screen.DATE)b.putBundle("clock",editor.save());
        return b;
    }
    void restore(Bundle b){
        if(b==null)return;
        Screen target;
        try{target=Screen.valueOf(b.getString("screen",""));}
        catch(IllegalArgumentException ex){return;}
        if(target==Screen.REVIEW||target==Screen.ERROR||target==Screen.RESULT||target==Screen.WAIT)return;
        go(target);
        selected=Math.max(0,Math.min(target==Screen.LINKS?2:languages.length-1,b.getInt("selected")));
        if(editor!=null)editor.restore(b.getBundle("clock"));
    }
}
