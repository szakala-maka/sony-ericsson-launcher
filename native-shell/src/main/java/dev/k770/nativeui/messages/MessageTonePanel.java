package dev.k770.nativeui.messages;

import android.graphics.Canvas;
import android.os.Bundle;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import static dev.k770.nativeui.SonyApp.*;
import static dev.k770.nativeui.messages.MessageTones.*;

/** Both K770 message alert entries share a single app-local choice. */
final class MessageTonePanel {
    private enum Page { LIST, CONFIRM, OPTIONS, NOTICE }
    private final SonyUi ui;
    private final MessageSettings settings;
    private final MessageToneView view;
    private final MessageToneDevice device;
    private final List<String> rows=new ArrayList<>(),options=new ArrayList<>();
    private Page page=Page.LIST,returnPage=Page.LIST;
    private int row,option,scroll;
    private String notice="";
    private boolean presented;

    MessageTonePanel(SonyUi ui,MessageSettings settings){
        this.ui=ui;
        this.settings=settings;
        view=new MessageToneView(ui);
        device=new MessageToneDevice(ui,text->{
            if(!text.isEmpty())notice(text);
            ui.invalidate();
        });
    }
    private String t(String key){return MessageToneLabels.text(ui,key);}
    void open(){
        device.stop();
        rows.clear();options.clear();
        for(int i=0;i<=MORE;i++)rows.add(t(label(i)));
        options.add("Current setting");
        options.add("Tone channel");
        options.add("Messages channel");
        options.add("App notifications");
        options.add("Phone-wide tones");
        options.add(t("Help"));
        row=settings.choice();
        // Keep the captured starting focus when the user has not picked a Sony sound.
        if(row==DEFAULT)row=1;
        option=0;
        show(Page.LIST);
    }
    int row(){return row;}
    void restore(int index){
        open();
        if(index>=0&&index<=MORE)row=index;
    }
    void stop(){device.stop();presented=false;if(page==Page.CONFIRM)show(Page.LIST);}
    private void show(Page next){
        page=next;scroll=0;presented=false;
    }
    private void notice(String text){
        returnPage=page==Page.OPTIONS?Page.OPTIONS:Page.LIST;
        notice=text;show(Page.NOTICE);
    }
    private String confirmation(){
        if(row==OFF)return "Turn off future incoming SMS and picture message notifications? Messages will still be stored.";
        String action=row==DEFAULT?"Use the original Android Messages channel?":
                "Use "+rows.get(row)+" for incoming SMS and picture messages? This uses a separate Android channel.";
        return action+"\n"+(!settings.alerts()?"Alerts will turn on. ":"")+"Phone defaults stay unchanged.";
    }
    void draw(Canvas c)throws IOException{
        String title=t("Message alert");
        switch(page){
            case LIST:
                view.draw(c,title,rows,row,settings.choice(),t("Select"),
                        row<=DROPS?t(device.playing()?"Stop":"Play"):t("Back"));
                break;
            case OPTIONS:ui.list(c,title,options,option,t("Select"),t("Back"));break;
            case CONFIRM:ui.message(c,title,confirmation(),scroll,t("Save"),t("Cancel"));break;
            case NOTICE:ui.message(c,title,notice,scroll,t("OK"),t("Back"));break;
        }
        presented=true;
    }
    private void selectOption(){
        switch(option){
            case 0:
                notice(rows.get(settings.choice())+"\n"+(settings.alerts()?device.status(settings.tone()):
                        "Incoming notifications are off. Send errors and reply prompts use Messages."));break;
            case 1:device.settings(settings.tone(),false);break;
            case 2:device.settings(DEFAULT,false);break;
            case 3:device.settings(DEFAULT,true);break;
            case 4:
                Bundle args=new Bundle();args.putBoolean("phone-wide",true);
                ui.open("Settings_Sounds_SetMessageAlert_Id",args);break;
            case 5:notice("Right plays a sample. Select and Save to change K770 alerts. No sound keeps notifications. Off hides them. Android can override sounds. Use # for these options. Phone-wide tones can change the Android default.");break;
        }
    }
    boolean key(int key,int unicode,int repeat){
        if(key==END){stop();return false;}
        if(key==UP||key==DOWN){
            device.stop();
            int delta=key==DOWN?1:-1;
            if(page==Page.LIST)row=Math.floorMod(row+delta,rows.size());
            else if(page==Page.OPTIONS)option=Math.floorMod(option+delta,options.size());
            else scroll=Math.max(0,Math.min(scroll+delta,40));
            return true;
        }
        if(repeat!=0)return true;
        if(page==Page.LIST&&(key==RSK||key==RIGHT)&&row<=DROPS){
            if(device.playing())device.stop();else device.preview(row);
            return true;
        }
        device.stop();
        if(key==BACK||key==CLEAR||key==LEFT||key==RSK){
            if(page==Page.LIST)ui.exit();else show(page==Page.NOTICE?returnPage:Page.LIST);
        }else if(page==Page.LIST&&(unicode=='#'||key==MENU)){
            show(Page.OPTIONS);
        }else if(key==SELECT||key==LSK){
            switch(page){
                case LIST:show(row==MORE?Page.OPTIONS:Page.CONFIRM);break;
                case OPTIONS:selectOption();break;
                case CONFIRM:
                    if(!presented)break;
                    try{
                        settings.choice(row);
                        notice(rows.get(row)+"\n"+(row==OFF?"Incoming message alerts off.":device.status(row)));
                    }catch(RuntimeException failed){notice("Could not save this alert.");}
                    break;
                case NOTICE:show(returnPage);break;
            }
        }
        return true;
    }
}
