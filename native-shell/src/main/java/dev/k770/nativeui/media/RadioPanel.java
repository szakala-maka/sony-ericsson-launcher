package dev.k770.nativeui.media;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import dev.k770.nativeui.RadioApps;
import dev.k770.nativeui.RadioApps.Entry;
import dev.k770.nativeui.SonyEditor;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import static dev.k770.nativeui.SonyApp.*;

/** A local station list and an explicit launcher handoff. No vendor tuner commands. */
final class RadioPanel {
    private enum Page { HOME, MORE, PICK, REVIEW, CLEAR, CHANNELS, CHANNEL,
                        FREQ, NAME, REPLACE, DELETE, INFO, NOTICE }
    private final SonyUi ui;
    private final ExecutorService worker;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final RadioApps apps;
    private final SharedPreferences prefs;
    private final RadioChannels channels;
    private final SonyEditor frequency=new SonyEditor("",true),name=new SonyEditor();
    private final RadioView view;
    private Page page=Page.HOME,noticeBack;
    private List<Entry> catalog=Collections.emptyList(),matches=Collections.emptyList();
    private Entry chosen;
    private Future<?> scan;
    private int generation,slot,row,more,action,scroll,oldFrequency;
    private boolean ready,visible,presented,configured,failed;
    private String query="",oldName="",notice="";
    private static final String POSITION="last_position";

    RadioPanel(SonyUi ui,ExecutorService worker){
        this.ui=ui;
        this.worker=worker;
        prefs=ui.activity.getSharedPreferences("sony-radio-v1",Context.MODE_PRIVATE);
        apps=new RadioApps(ui.activity);
        channels=new RadioChannels(prefs);
        view=new RadioView(ui);
        frequency.maximum=6;
        name.maximum=32;
        name.sentenceCase=true;

    }

    private String t(String key){return RadioLabels.text(ui,key);}
    private void show(Page next){
        page=next;
        presented=false;
        scroll=0;
        ui.invalidate();
    }

    void open(){
        pause();
        clearDraft();
        int last=0;
        try{last=prefs.getInt(POSITION,0);}catch(ClassCastException ignored){}
        slot=last>=0&&last<RadioChannels.SIZE?last:0;
        if(channels.frequency(slot)==0)stepSaved(1);
        show(Page.HOME);
    }

    void resume(){
        if(visible)return;
        visible=true;
        load();
    }

    void pause(){
        visible=false;
        cancelScan();
        Page draft=draftPage();
        page=draft==null?Page.HOME:draft;
        chosen=null;
        configured=ready=failed=presented=false;
        catalog=matches=Collections.emptyList();
        query="";
        if(draft==null)clearDraft();
        else name.commit();
    }

    boolean homeVisible(){return page==Page.HOME;}
    boolean requiresSoftkeyTap(){
        return page==Page.REVIEW||page==Page.CLEAR||page==Page.REPLACE||
                page==Page.DELETE||page==Page.NAME||page==Page.HOME&&chosen!=null;
    }

    private Page draftPage(){
        if(page==Page.FREQ||page==Page.NOTICE&&noticeBack==Page.FREQ)return Page.FREQ;
        if(page==Page.NAME||page==Page.REPLACE||page==Page.NOTICE&&noticeBack==Page.NAME)return Page.NAME;
        return null;
    }

    void interrupt(){
        presented=false;
        if(page==Page.REPLACE)show(Page.NAME);
        else if(page==Page.REVIEW||page==Page.CLEAR||page==Page.DELETE){
            clearDraft();
            show(Page.HOME);
        }
    }

    private void cancelScan(){
        generation++;
        if(scan!=null)scan.cancel(true);
        scan=null;
    }

    private void load(){
        cancelScan();
        int token=generation;
        configured=apps.configured(prefs);
        chosen=null;
        ready=failed=presented=false;
        scan=worker.submit(()->{
            try{
                List<Entry> entries=apps.list();
                main.post(()->complete(token,entries,false));
            }catch(RuntimeException error){
                main.post(()->complete(token,Collections.emptyList(),true));
            }
        });
        ui.invalidate();
    }

    private void complete(int token,List<Entry> entries,boolean error){
        if(!visible||token!=generation)return;
        scan=null;
        catalog=entries;
        configured=apps.configured(prefs);
        chosen=apps.selected(prefs,entries);
        failed=error;
        ready=true;
        if(page==Page.PICK)filter();
        if(page==Page.PICK||page==Page.HOME)presented=false;
        ui.invalidate();
    }

    private Entry pick(){return row>=0&&row<matches.size()?matches.get(row):null;}
    private void filter(){
        row=0;
        if(query.isEmpty())matches=catalog;
        else{
            List<Entry> found=new ArrayList<>();
            for(Entry item:catalog)if(item.rank(query)>=0)found.add(item);
            Collections.sort(found,(a,b)->Integer.compare(a.rank(query),b.rank(query)));
            matches=found;
        }
        presented=false;
    }

    private void choose(){
        query="";
        filter();
        if(chosen!=null)row=Math.max(0,matches.indexOf(chosen));
        show(Page.PICK);
        if(failed||ready&&catalog.isEmpty())load();
    }

    private void unavailable(){
        load();
        tell("App unavailable or changed. Choose an app again.",Page.HOME);
    }

    private void tell(String message,Page back){
        notice=message;
        noticeBack=back;
        show(Page.NOTICE);
    }

    private void useApp(){
        if(!ready)return;
        if(chosen==null){choose();return;}
        presented=false;
        if(chosen!=apps.selected(prefs,catalog)||!apps.launch(chosen))unavailable();
    }

    private void remember(){
        if(pick()==null||!apps.save(prefs,pick())){unavailable();return;}
        chosen=pick();
        configured=true;
        show(Page.HOME);
    }

    private void stepSaved(int delta){
        for(int i=1;i<=RadioChannels.SIZE;i++){
            int next=Math.floorMod(slot+i*delta,RadioChannels.SIZE);
            if(channels.frequency(next)>0){slot=next;return;}
        }
    }
    private void selectSlot(){
        prefs.edit().putInt(POSITION,slot).apply();
        show(Page.HOME);
    }
    private void snapshot(){
        oldFrequency=channels.frequency(slot);
        oldName=channels.name(slot);
        frequency.set(oldFrequency==0?"":RadioChannels.digits(oldFrequency));
        name.set(oldName);
    }
    private void clearDraft(){
        oldFrequency=0;
        oldName="";
        name.set("");
        frequency.set("");
    }
    private void checkFrequency(){
        int value=RadioChannels.parse(frequency.text);
        if(value<=0){
            tell("Enter 76.00 to 108.00 MHz.\nFor 101.7 enter 1017.",Page.FREQ);
            return;
        }
        int other=channels.find(value);
        if(other>=0&&other!=slot){
            tell("Already saved in position "+(other+1)+".",Page.FREQ);
            return;
        }
        show(Page.NAME);
    }
    private void write(boolean remove){
        boolean ok=remove?channels.delete(slot,oldFrequency,oldName):
                channels.put(slot,oldFrequency,oldName,RadioChannels.parse(frequency.text),name.text);
        if(!ok){
            tell("Cannot update channel. Check the name and frequency or reopen the list.",Page.CHANNELS);
        }else{
            if(!remove)prefs.edit().putInt(POSITION,slot).apply();
            show(Page.CHANNELS);
        }
        clearDraft();
    }
    private void back(){
        switch(page){
            case HOME:ui.exit();break;
            case REVIEW:show(Page.PICK);break;
            case NAME:show(Page.FREQ);break;
            case REPLACE:show(Page.NAME);break;
            case CHANNEL:case FREQ:case DELETE:clearDraft();show(Page.CHANNELS);break;
            case NOTICE:show(noticeBack);break;
            default:show(Page.HOME);break;
        }
    }
    private void accept(){
        switch(page){
            case HOME:useApp();break;
            case MORE:
                if(more==0)show(Page.CHANNELS);
                else if(more==1)choose();
                else if(more==2&&configured)show(Page.CLEAR);
                else show(Page.INFO);
                break;
            case PICK:
                if(ready&&pick()!=null)show(Page.REVIEW);
                else if(ready&&catalog.isEmpty())load();
                break;
            case REVIEW:remember();break;
            case CLEAR:
                apps.clear(prefs);
                configured=apps.configured(prefs);
                if(!configured){chosen=null;show(Page.HOME);}
                else tell("Cannot remove app choice.",Page.HOME);
                break;
            case CHANNELS:
                snapshot();
                action=0;
                show(oldFrequency==0?Page.FREQ:Page.CHANNEL);
                break;
            case CHANNEL:
                if(action==0)selectSlot();
                else show(action==1?Page.FREQ:Page.DELETE);
                break;
            case FREQ:checkFrequency();break;
            case NAME:
                if(oldFrequency>0)show(Page.REPLACE);
                else write(false);
                break;
            case REPLACE:write(false);break;
            case DELETE:write(true);break;
            case INFO:case NOTICE:back();break;
        }
    }

    private void homeKey(int key,int unicode,int repeat){
        if(key==UP||key==DOWN){show(Page.CHANNELS);return;}
        if(key==LEFT||key==RIGHT){
            stepSaved(key==LEFT?-1:1);
            selectSlot();
        }else if(repeat==0&&unicode>='0'&&unicode<='9'){
            slot=unicode=='0'?9:unicode-'1';
            if(channels.frequency(slot)>0)selectSlot();
            else show(Page.CHANNELS);
        }
    }

    void key(int key,int unicode,int repeat){
        if(!visible)return;
        if(key==BACK||key==RSK){
            if(repeat!=0)return;
            if(key==RSK&&page==Page.HOME){more=0;show(Page.MORE);}
            else back();
            return;
        }
        // Never let a burst of key events save or launch an unseen choice.
        if(key==SELECT||key==LSK){
            if(repeat==0&&presented)accept();
            return;
        }
        int delta=key==DOWN?1:key==UP?-1:0;
        switch(page){
            case HOME:homeKey(key,unicode,repeat);break;
            case MORE:more=Math.floorMod(more+delta,configured?4:3);break;
            case CHANNELS:slot=Math.floorMod(slot+delta,RadioChannels.SIZE);break;
            case CHANNEL:action=Math.floorMod(action+delta,3);break;
            case PICK:
                if(delta!=0&&!matches.isEmpty())row=Math.floorMod(row+delta,matches.size());
                else if(key==CLEAR&&!query.isEmpty()){
                    query=query.substring(0,query.offsetByCodePoints(query.length(),-1));
                    filter();
                }else if(repeat==0&&query.length()<32&&Character.isLetterOrDigit(unicode)){
                    query+=new String(Character.toChars(unicode));filter();
                }
                break;
            case FREQ:
                if(key==CLEAR||key==LEFT||key==RIGHT)frequency.key(key,0,repeat);
                else if(repeat==0){
                    if(unicode>='0'&&unicode<='9')frequency.insertText(Character.toString((char)unicode));
                    else if(unicode=='*'||unicode=='.'||unicode==',')frequency.insertText(".");
                }
                break;
            case NAME:
                if(unicode=='#'){
                    if(repeat==0)name.insertText(" ");
                }else if(unicode<32||Character.isValidCodePoint(unicode)&&!Character.isISOControl(unicode)
                        &&Character.getType(unicode)!=Character.LINE_SEPARATOR
                        &&Character.getType(unicode)!=Character.PARAGRAPH_SEPARATOR)name.key(key,unicode,repeat);
                break;
            default:scroll=Math.max(0,scroll+delta);break;
        }
        if(page!=Page.FREQ&&page!=Page.NAME)presented=false;
        ui.invalidate();
    }

    private String left(){
        if(!ready)return "";
        return chosen==null?t("Choose"):t("Open");
    }

    private void home(Canvas c)throws IOException{
        String app=!ready?t("Please wait"):chosen!=null?chosen.label:
                configured?t("Currently unavailable"):"Choose radio app";
        view.home(c,app,slot,channels.frequency(slot),channels.name(slot),left());
    }
    private void message(Canvas c,String title,String body,String left,String right)throws IOException{
        scroll=Math.min(scroll,Math.max(0,ui.wrap(body,20,230).size()-9));
        ui.message(c,title,body,scroll,left,right);
    }

    void draw(Canvas c)throws IOException{
        String title=t("Radio"),list=t("Channels"),back=t("Back"),select=t("Select");
        switch(page){
            case HOME:home(c);break;
            case MORE:
                home(c);
                List<String> options=new ArrayList<>(Arrays.asList(list,"Choose app"));
                if(configured)options.add("Remove app");
                options.add(t("Info"));
                ui.messageMore(c,options,more,select,back);break;
            case PICK:
                if(!ready||matches.isEmpty()){
                    String body=!ready?t("Please wait"):failed?t("Currently unavailable"):
                            catalog.isEmpty()?"No launchable apps found.":t("No matches")+"\n"+query;
                    message(c,"Choose app",body,ready&&catalog.isEmpty()?"Retry":"",back);
                }else view.picker(c,matches,row,query);
                break;
            case REVIEW:
                Entry item=pick();
                message(c,"Use for Radio?",item.label+"\n"+item.packageName+"\n"+
                        item.componentId.substring(item.componentId.indexOf('/')+1),t("Save"),t("Cancel"));break;
            case CLEAR:
                message(c,title,"Remove app choice?\n"+(chosen==null?"":chosen.label+"\n")+
                        "Saved channels will stay.",t("Yes"),t("No"));break;
            case CHANNELS:case CHANNEL:
                view.channels(c,channels,slot);
                if(page==Page.CHANNEL)ui.messageMore(c,Arrays.asList(select,t("Edit"),t("Delete")),action,select,back);
                break;
            case FREQ:view.frequency(c,frequency);break;
            case NAME:
                ui.smallEditor(c,list,t("Name"),name,t("Save"),back);
                ui.text(c,RadioChannels.format(RadioChannels.parse(frequency.text))+" MHz",20,136,22,
                        ui.artwork.color("Input_text"));break;
            case DELETE:case REPLACE:
                String body=RadioChannels.format(oldFrequency)+" MHz\n"+oldName;
                if(page==Page.REPLACE)body+="\n"+RadioChannels.format(RadioChannels.parse(frequency.text))+" MHz\n"+name.text;
                message(c, t(page==Page.DELETE?"Delete channel?":"Replace channel?"),body,t("Yes"),t("No"));break;
            case INFO:
                message(c,title,"Choose your Android radio app. Open it to tune and listen.\n\n"+
                        "Down opens Channels. Left and Right browse saved stations. "+
                        "Keys 1 to 9 and 0 recall positions 1 to 10. "+
                        "Frequencies are notes on this phone. Enter them in your radio app.\n\n"+
                        t("Antenna"),t("OK"),"");break;
            case NOTICE:message(c,title,notice,t("OK"),"");break;
        }
        presented=true;
    }

    void restore(Bundle state){
        String draft=state.getString("radioDraft","");
        if(!"FREQ".equals(draft)&&!"NAME".equals(draft))return;
        int position=state.getInt("radioSlot",-1);
        String digits=state.getString("radioDigits",""),title=state.getString("radioName","");
        if(position<0||position>=RadioChannels.SIZE||digits.length()>frequency.maximum||title.length()>name.maximum)return;
        if("NAME".equals(draft)&&RadioChannels.parse(digits)<=0)return;
        slot=position;
        snapshot();
        if(oldFrequency!=state.getInt("radioBefore",-1)||!oldName.equals(state.getString("radioBeforeName"))){
            clearDraft();
            tell("Channel changed. Reopen the list.",Page.CHANNELS);
            return;
        }
        frequency.set(digits);
        name.set(title);
        show("FREQ".equals(draft)?Page.FREQ:Page.NAME);
    }

    void save(Bundle out){
        Page draft=draftPage();
        if(draft!=null){
            out.putString("radioDraft",draft.name());
            out.putString("radioDigits",frequency.text);
            out.putString("radioName",name.text);
            out.putInt("radioBefore",oldFrequency);
            out.putString("radioBeforeName",oldName);
        }
        out.putString("radioPage",page.name());
        out.putBoolean("radioReady",ready);
        out.putString("radioApp",chosen==null?"":chosen.componentId);
        out.putString("radioPick",(page==Page.PICK||page==Page.REVIEW)&&pick()!=null?pick().componentId:"");
        out.putString("radioQuery",query);
        out.putInt("radioSlot",slot);
        out.putInt("radioFrequency",channels.frequency(slot));
        out.putInt("radioCount",channels.count());
    }
}
