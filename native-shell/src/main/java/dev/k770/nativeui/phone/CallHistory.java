package dev.k770.nativeui.phone;

import android.graphics.Canvas;
import android.os.Bundle;
import android.provider.CallLog;
import dev.k770.nativeui.SonyUi;
import dev.k770.nativeui.messages.MessageRules;
import dev.k770.nativeui.messages.MessagesContract;
import dev.k770.nativeui.settings.SonyClock;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static dev.k770.nativeui.SonyApp.*;

/** Call log UI. A selection belongs to a provider row, never to its list position. */
final class CallHistory {
    interface Source {
        boolean allowed();
        void request();
        void query(int type, PhoneData.Result<List<PhoneData.Recent>> done);
    }
    interface Actions {
        void call(String number);
        void edit(String number);
        void saveNumber(String number);
    }
    private static final int[] TYPES={0,CallLog.Calls.MISSED_TYPE,CallLog.Calls.OUTGOING_TYPE,CallLog.Calls.INCOMING_TYPE};
    private static final String[] EMPTY={"No calls","No missed calls","No outgoing calls","No answered calls"};
    private final SonyUi ui;
    private final Source source;
    private final Actions actions;
    private final CallHistoryView view;
    private final CallHistoryLabels labels;
    private final long[] focus={-1,-1,-1,-1};
    private List<PhoneData.Recent> rows=Collections.emptyList();
    private int tab, index, generation, option, scroll, maxScroll;
    private boolean loading, detail, more, denied, failed, loaded;
    private enum Action {
        INFO("Information"), SMS("Send message"), SAVE("Save number"), EDIT("Edit before call"), REFRESH("Refresh");
        final String text;
        Action(String text){this.text=text;}
    }

    CallHistory(SonyUi ui, Source source, Actions actions){
        this.ui=ui;this.source=source;this.actions=actions;
        view=new CallHistoryView(ui);labels=new CallHistoryLabels(ui);
    }
    void open(boolean missed){
        pause();
        Arrays.fill(focus,-1);
        tab=missed?1:0;detail=false;failed=denied=false;scroll=0;
    }
    private PhoneData.Recent current(){return index<rows.size()?rows.get(index):null;}
    private String t(String key){return labels.t(key);}
    private void select(int row){
        index=row;focus[tab]=rows.isEmpty()?-1:rows.get(index).id;
    }
    private void clearRows(){
        ++generation;rows=Collections.emptyList();index=0;loading=loaded=more=false;
    }
    void pause(){clearRows();}
    void deny(){
        clearRows();Arrays.fill(focus,-1);detail=false;denied=true;failed=false;ui.invalidate();
    }
    void refresh(){
        if(!source.allowed()){deny();return;}
        int request=++generation;
        loading=true;denied=failed=false;
        source.query(TYPES[tab],(items,error)->{
            if(request!=generation)return;
            if(!source.allowed()){deny();return;}
            if(error!=null||items==null){
                clearRows();detail=false;failed=true;ui.invalidate();return;
            }
            PhoneData.Recent previous=current();
            int found=-1;
            for(int i=0;i<items.size();i++)if(items.get(i).id==focus[tab]){found=i;break;}
            // A provider refresh can remove a call or change its presentation
            // while the user is looking at a menu. Never redirect that action.
            if(found<0||previous!=null&&(!previous.number.equals(items.get(found).number)
                    ||previous.presentation!=items.get(found).presentation
                    ||previous.date!=items.get(found).date||previous.type!=items.get(found).type)){
                detail=more=false;scroll=0;
            }
            rows=items;loading=false;loaded=true;
            select(found<0?0:found);
            ui.invalidate();
        });
        ui.invalidate();
    }
    private void switchTab(int value){
        if(value==tab)return;
        clearRows();tab=value;detail=false;scroll=0;refresh();
    }
    boolean emptyPopup(){return loaded&&!loading&&!failed&&!denied&&tab==0&&rows.isEmpty()&&source.allowed();}
    private List<Action> choices(){
        List<Action> result=new ArrayList<>(5);
        PhoneData.Recent row=current();
        if(row!=null){
            if(!detail)result.add(Action.INFO);
            String number=row.target();
            if(!number.isEmpty()){
                if(MessageRules.recipient(number)!=null)result.add(Action.SMS);
                result.add(Action.SAVE);result.add(Action.EDIT);
            }
        }
        result.add(Action.REFRESH);
        return result;
    }

    void draw(Canvas c)throws IOException{
        if(!source.allowed()&&!denied)deny();
        if(denied||failed){
            ui.message(c,t("Calls"),denied?"Allow call log access to view calls. You can also enable it in Android app permissions.":
                    "Call history is unavailable. Try again.",0,denied?"Allow":t("Refresh"),t("Back"));
            return;
        }
        if(emptyPopup()){labels.empty(c);return;}
        PhoneData.Recent row=current();
        if(detail&&row!=null){
            String name=row.label();
            if(row.name.isEmpty()&&row.number.isEmpty())name=t(name);
            String number=row.number.isEmpty()||row.number.equals(name)?"":"\n"+row.number;
            String body=name+number+"\n"+t(PhoneLogic.callType(row.type))+"\n"+SonyClock.date(ui.activity,row.date)
                    +"\n"+SonyClock.time(ui.activity,row.date,true)+"\n"+t("Duration")+" "+PhoneLogic.duration(row.duration);
            maxScroll=Math.max(0,ui.wrap(body,20,230).size()-9);
            scroll=Math.min(scroll,maxScroll);
            ui.message(c,t("Calls"),body,scroll,row.target().isEmpty()?t("OK"):t("Call"),t("More"));
        }else{
            view.draw(c,tab,rows,index,loading?t("Loading..."):t(EMPTY[tab]),
                    row==null?null:t("View"),row==null&&loading?null:t("More"));
        }
        if(more){
            List<String> names=new ArrayList<>();
            for(Action action:choices())names.add(t(action.text));
            c.drawColor(0x60ffffff);
            ui.messageMore(c,names,option,t("Select"),t("Back"));
        }
    }

    private void choose(){
        Action choice=choices().get(option);
        more=false;
        if(choice==Action.REFRESH){refresh();return;}
        PhoneData.Recent row=current();
        if(row==null)return;
        if(choice==Action.INFO){detail=true;scroll=0;return;}
        String number=row.target();
        if(number.isEmpty())return;
        if(choice==Action.SMS){
            String address=MessageRules.recipient(number);
            if(address==null)return;
            Bundle args=new Bundle();args.putString(MessagesContract.ADDRESS,address);
            ui.open("Msg_WriteNew",args);
        }else if(choice==Action.SAVE)actions.saveNumber(number);
        else if(choice==Action.EDIT)actions.edit(number);
    }
    void key(int key){
        if(!source.allowed()&&!denied)deny();
        boolean confirm=key==SELECT||key==LSK;
        if(key==BACK||key==CLEAR){
            if(more)more=false;
            else if(detail){detail=false;scroll=0;}
            else ui.exit();
        }else if(denied||failed){
            if(key==RSK)ui.exit();
            else if(confirm){if(!source.allowed())source.request();else refresh();}
        }else if(emptyPopup()){
            if(confirm)ui.exit();
        }else if(more){
            if(key==UP||key==DOWN)option=Math.floorMod(option+(key==UP?-1:1),choices().size());
            else if(key==RSK)more=false;
            else if(confirm&&!loading)choose();
        }else if(!detail&&(key==LEFT||key==RIGHT)){
            switchTab(Math.floorMod(tab+(key==LEFT?-1:1),4));
        }else if(key==UP||key==DOWN){
            int delta=key==UP?-1:1;
            if(detail)scroll=Math.max(0,Math.min(maxScroll,scroll+delta));
            else if(!rows.isEmpty())select(Math.floorMod(index+delta,rows.size()));
        }else if(!loading){
            PhoneData.Recent row=current();
            if(key==RSK){more=true;option=0;}
            else if(row!=null){
                if(key==CALL||detail&&key==LSK){
                    String target=row.target();
                    if(!target.isEmpty())actions.call(target);
                    else if(key==LSK)detail=false;
                }else if(confirm){detail=!detail;scroll=0;}
            }
        }
        ui.invalidate();
    }
    void touch(float x,float y){
        if(denied||failed||emptyPopup()||loading||!source.allowed())return;
        if(more){
            int count=choices().size(),top=101+31*(6-count);
            if(x>=29&&y>=top&&y<top+31*count){option=(int)((y-top)/31);key(SELECT);}
        }else if(!detail){
            int target=CallHistoryView.tabAt(x,y);
            if(target>=0)switchTab(target);
            else{
                int row=CallHistoryView.rowAt(y,index,rows.size());
                if(row>=0&&row<rows.size()){select(row);key(SELECT);}
            }
        }
    }
    void save(Bundle state){
        state.putInt("filter",tab);state.putLongArray("call-focus",focus.clone());
        state.putBoolean("call-detail",detail);
    }
    void restore(Bundle state){
        open(false);
        tab=Math.min(3,Math.max(0,state.getInt("filter")));
        long[] ids=state.getLongArray("call-focus");
        if(ids!=null&&ids.length==focus.length)System.arraycopy(ids,0,focus,0,ids.length);
        detail=focus[tab]>=0&&state.getBoolean("call-detail");
    }
}
