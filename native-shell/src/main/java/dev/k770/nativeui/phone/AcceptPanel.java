package dev.k770.nativeui.phone;

import android.Manifest;
import android.app.Activity;
import android.app.role.RoleManager;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Canvas;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.ContactsContract.PhoneLookup;
import android.telephony.TelephonyManager;
import dev.k770.nativeui.SonyEditor;
import dev.k770.nativeui.SonyUi;
import dev.k770.nativeui.messages.MmsRecipientPicker;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import static dev.k770.nativeui.SonyApp.*;

/** K770 accepted list. Selecting a mode never changes the Android role. */
final class AcceptPanel {
    static class Access {
        private final Activity activity;
        Access(Activity activity){this.activity=activity;}
        boolean held(){
            if(Build.VERSION.SDK_INT<29)return false;
            try{
                RoleManager rm=activity.getSystemService(RoleManager.class);
                return rm!=null&&rm.isRoleHeld(RoleManager.ROLE_CALL_SCREENING);
            }catch(RuntimeException ignored){return false;}
        }
        boolean request(){
            if(Build.VERSION.SDK_INT<29)return false;
            try{
                RoleManager rm=activity.getSystemService(RoleManager.class);
                if(rm==null||!rm.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING))return false;
                activity.startActivityForResult(rm.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING),7737);
                return true;
            }catch(RuntimeException ignored){return false;}
        }
        boolean contacts(){
            return activity.checkSelfPermission(Manifest.permission.READ_CONTACTS)==PackageManager.PERMISSION_GRANTED;
        }
        String name(String number){
            if(!contacts())return "";
            Uri uri=Uri.withAppendedPath(PhoneLookup.CONTENT_FILTER_URI,Uri.encode(number));
            try(Cursor c=activity.getContentResolver().query(uri,new String[]{PhoneLookup.DISPLAY_NAME},null,null,null)){
                if(c!=null&&c.moveToFirst()){
                    String name=c.getString(0);
                    if(name!=null&&!name.trim().isEmpty()&&!c.moveToNext())return name.trim();
                }
            }catch(RuntimeException ignored){/* Number alone is usable. */}
            return "";
        }
        String country(){
            try{return activity.getSystemService(TelephonyManager.class).getNetworkCountryIso();}
            catch(RuntimeException ignored){return "";}
        }
    }

    private enum Page { CLOSED, BUSY, MODES, EMPTY, LIST, ADD, CONTACTS, NUMBER, SAVE,
        MORE, DELETE, CHOOSE_DELETE, CLEAR_LIST, CONFIRM, ACCESS, INFO, TEST, RESET }
    private final SonyUi ui;
    private final AcceptStore store;
    private final Access access;
    private final MmsRecipientPicker contacts;
    private final SonyEditor editor=new SonyEditor("",true);
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final ExecutorService lookup=Executors.newSingleThreadExecutor();
    private Page page=Page.CLOSED,after,origin;
    private AcceptStore.Snapshot data;
    private int row,index,add,more,ticket,scroll;
    private volatile int lookupId;
    private boolean presented,held,active,yes;
    private String[] names={};
    private String message="",target="";
    private final Runnable afterEmpty=()->{if(page==Page.EMPTY)list();};

    AcceptPanel(SonyUi ui,AcceptStore store,Access access,MmsRecipientPicker.Source source){
        this.ui=ui;this.store=store;this.access=access;
        editor.maximum=21;
        contacts=new MmsRecipientPicker(ui,new MmsRecipientPicker.Host(){
            public void selected(String value){if(page==Page.CONTACTS)candidate(value,Page.ADD);}
            public void cancel(){if(page==Page.CONTACTS)show(Page.ADD);}
        },source);
    }
    private String t(String key){return AcceptLabels.text(ui,key);}
    private String title(){return t("Accept calls");}
    boolean screening(){return active;}
    void refresh(){
        held=access.held();
        if(!held){active=false;return;}
        int revision=ticket;
        worker.execute(()->{
            AcceptStore.Snapshot state=store.read();
            main.post(()->{if(ticket==revision){
                active=held&&!state.damaged&&state.mode!=AcceptStore.ALL;
                ui.invalidate();
            }});
        });
    }
    private void show(Page next){
        main.removeCallbacks(afterEmpty);
        page=next;scroll=0;yes=false;presented=false;ui.invalidate();
        if(next==Page.EMPTY)main.postDelayed(afterEmpty,1800);
    }
    private void info(String body,Page back){message=body;after=back;show(Page.INFO);}
    void open(){
        close();held=access.held();int revision=++ticket;
        show(Page.BUSY);
        worker.execute(()->{
            AcceptStore.Snapshot loaded=store.read();
            main.post(()->{
                if(ticket!=revision)return;
                install(loaded);
                row=loaded.mode;
                show(loaded.damaged?Page.RESET:Page.MODES);
            });
        });
    }
    private void install(AcceptStore.Snapshot state){
        data=state;active=held&&!state.damaged&&state.mode!=AcceptStore.ALL;
        names=state.numbers.toArray(new String[0]);index=0;
        resolve();
    }
    private void resolve(){
        int run=++lookupId;
        if(data==null||names.length==0||!access.contacts())return;
        String[] result=data.numbers.toArray(new String[0]);
        lookup.execute(()->{
            for(int i=0;i<result.length;i++){
                if(run!=lookupId)return;
                String name=access.name(result[i]);
                if(!name.isEmpty())result[i]=name;
            }
            main.post(()->{
                if(run==lookupId&&access.contacts()){names=result;ui.invalidate();}
            });
        });
    }
    private void removeSelected(){
        List<String> numbers=new ArrayList<>(data.numbers);
        numbers.remove(index-1);
        save(numbers.isEmpty()&&data.mode==AcceptStore.LIST?AcceptStore.ALL:data.mode,numbers,Page.LIST);
    }
    private void save(int mode,List<String> numbers,Page done){
        int revision=++ticket;
        AcceptStore.Snapshot before=data;
        show(Page.BUSY);
        worker.execute(()->{
            boolean ok=store.save(before,mode,numbers);
            AcceptStore.Snapshot latest=store.read();
            main.post(()->{
                if(ticket!=revision)return;
                held=access.held();install(latest);
                if(!ok||latest.damaged){
                    row=latest.mode;
                    info("List changed or save failed. Check the saved settings.",latest.damaged?Page.RESET:Page.MODES);
                }else if(done==Page.CLOSED)leave();
                else {if(done==Page.MODES)row=latest.mode;show(done);}
            });
        });
    }
    void interrupt(){
        if(page==Page.CONFIRM||page==Page.ACCESS)show(Page.MODES);
        if(page==Page.DELETE||page==Page.CHOOSE_DELETE||page==Page.CLEAR_LIST||page==Page.SAVE)show(Page.LIST);
        yes=presented=false;
    }
    void pause(){
        interrupt();contacts.pause();lookupId++;
        main.removeCallbacks(afterEmpty);
        if(data!=null)names=data.numbers.toArray(new String[0]);
    }
    void resume(){
        if(page==Page.CLOSED)return;
        held=access.held();
        if(data!=null)active=held&&!data.damaged&&data.mode!=AcceptStore.ALL;
        if(page==Page.EMPTY)list();
        if(page==Page.CONTACTS)contacts.resume();
        if(data!=null)resolve();
        ui.invalidate();
    }
    void close(){
        if(page==Page.CLOSED)return;
        ticket++;lookupId++;main.removeCallbacks(afterEmpty);contacts.close();
        page=Page.CLOSED;message=target="";names=new String[0];editor.set("");
        data=null;row=index=more=add=0;presented=false;
    }
    void destroy(){close();contacts.destroy();worker.shutdown();lookup.shutdownNow();}
    private void leave(){close();ui.exit();}
    private void list(){row=AcceptStore.LIST;index=0;show(Page.LIST);}
    private void enter(Page next){editor.set("");show(next);}
    private void candidate(String raw,Page from){
        target=AcceptStore.number(raw);origin=from;
        if(target.isEmpty())info("Enter 7 to 20 digits. Hold 0 for +.",from);
        else if(data.numbers.contains(target))info("Already in list",from);
        else show(Page.SAVE);
    }
    private void selectMode(){
        if(row==AcceptStore.ALL){
            if(data.mode==row)leave();else save(row,data.numbers,Page.CLOSED);
        }else if(row==AcceptStore.LIST&&data.numbers.isEmpty())show(Page.EMPTY);
        else if(!access.held())show(Page.ACCESS);
        else if(data.mode==row)leave();
        else show(Page.CONFIRM);
    }
    private void moreAction(){
        switch(more){
            case 0:list();break;
            case 1:enter(Page.TEST);break;
            case 2:show(Page.ACCESS);break;
            case 3:close();ui.open("AndroidCallPolicy",new Bundle());break;
            case 4:
                if(data.numbers.isEmpty())info(t("Accepted calls list empty"),Page.MORE);
                else show(Page.CLEAR_LIST);
                break;
            case 5:info("All callers turns filtering off. Only from list silences other eligible calls. None silences all eligible calls. Calls can still be answered. Android may skip contacts without Contacts access, private numbers and emergency calls. Save numbers with country codes. Contact edits do not change saved numbers.",Page.MORE);break;
        }
    }
    private void test(){
        String number=AcceptStore.number(editor.text);
        if(number.isEmpty()){info("Enter 7 to 20 digits.",Page.TEST);return;}
        int revision=++ticket;
        AcceptStore.Snapshot snapshot=data;
        show(Page.BUSY);
        worker.execute(()->{
            boolean silence=AcceptCallService.silence(snapshot,number,access.country());
            main.post(()->{
                if(revision==ticket)info(number+"\n"+(silence?"Silence":"Allow ring")+
                        "\nSaved rule only. "+(held?"Android can skip calls.":"Screening access off."),Page.TEST);
            });
        });
    }
    private void back(){
        switch(page){
            case CLOSED:case BUSY:break;
            case RESET:case MODES:leave();break;
            case MORE:case LIST:case CONFIRM:case ACCESS:case EMPTY:show(Page.MODES);break;
            case TEST:case CLEAR_LIST:show(Page.MORE);break;
            case ADD:case DELETE:case CHOOSE_DELETE:show(Page.LIST);break;
            case NUMBER:show(Page.ADD);break;
            case SAVE:show(origin);break;
            case INFO:show(after);break;
            default:break;
        }
    }
    private void digit(int code,int ch,int repeat){
        if(ch=='0'&&repeat==1&&editor.text.equals("0"))editor.set("+");
        else if(ch==0||repeat==0&&(ch>='0'&&ch<='9'||ch=='+'))editor.key(code,ch,repeat);
        else if(ch=='*'&&editor.text.isEmpty())editor.set("+");
        else if(ch=='*'||ch=='#'){editor.set("");info("Service codes are not supported.",page);}
        ui.invalidate();
    }
    void key(int code,int ch,int repeat){
        if(page==Page.CLOSED||page==Page.BUSY)return;
        if(page==Page.CONTACTS){contacts.key(code,ch,repeat);return;}
        if(code==BACK){if(repeat==0)back();return;}
        if(code==RSK||code==RIGHT&&(page==Page.MODES||page==Page.LIST&&index>0)){
            if(repeat!=0)return;
            if(page==Page.MODES){
                if(row==1)list();
                else {more=0;show(Page.MORE);}
            }else if(page==Page.LIST&&index>0)info(names[index-1]+"\n"+data.numbers.get(index-1),Page.LIST);
            else if(page!=Page.EMPTY)back();
            return;
        }
        boolean ok=code==SELECT||code==LSK;
        if(!ok&&(page==Page.NUMBER||page==Page.TEST)){digit(code,ch,repeat);return;}
        int step=code==UP?-1:code==DOWN?1:0;
        if(step!=0){
            switch(page){
                case MODES:row=Math.floorMod(row+step,3);break;
                case LIST:index=Math.floorMod(index+step,names.length+1);break;
                case MORE:more=Math.floorMod(more+step,6);break;
                case ADD:add=1-add;break;
                case INFO:scroll=Math.max(0,Math.min(scroll+step,ui.wrap(message,20,230).size()-9));break;
                case DELETE:show(Page.CHOOSE_DELETE);yes=step<0;break;
                case CONFIRM:case RESET:case CLEAR_LIST:case CHOOSE_DELETE:yes=!yes;break;
                default:return;
            }
            presented=false;ui.invalidate();return;
        }
        if(page==Page.LIST&&index==0&&ch>='0'&&ch<='9'&&names.length<AcceptStore.MAX){
            enter(Page.NUMBER);digit(code,ch,repeat);return;
        }
        if(!ok||repeat!=0||!presented||!ui.activity.hasWindowFocus())return;
        boolean confirm=code==LSK||yes;
        switch(page){
            case MODES:selectMode();break;
            case EMPTY:list();break;
            case MORE:moreAction();break;
            case LIST:
                if(index>0)show(Page.DELETE);
                else if(names.length>=AcceptStore.MAX)info(t("Accepted calls list full"),Page.LIST);
                else {add=0;show(Page.ADD);}
                break;
            case ADD:
                if(add==1)enter(Page.NUMBER);
                else {show(Page.CONTACTS);contacts.open();}
                break;
            case NUMBER:candidate(editor.text,Page.NUMBER);break;
            case TEST:test();break;
            case SAVE:{
                List<String> numbers=new ArrayList<>(data.numbers);
                numbers.add(target);
                save(data.mode,numbers,Page.LIST);break;
            }
            case DELETE:
                if(code==LSK)removeSelected();else show(Page.CHOOSE_DELETE);
                break;
            case CHOOSE_DELETE:
                if(confirm)removeSelected();else back();
                break;
            case RESET:case CLEAR_LIST:
                if(confirm)save(page==Page.RESET||data.mode==AcceptStore.LIST?AcceptStore.ALL:data.mode,new ArrayList<>(),Page.MODES);
                else back();
                break;
            case ACCESS:
                if(access.held()){back();break;}
                show(Page.MODES);
                if(!access.request())info("Screening unavailable. Requires Android 10 or later and caller ID support. Try Android settings.",Page.MODES);
                break;
            case CONFIRM:
                if(!confirm)back();
                else if(!access.held())show(Page.ACCESS);
                else save(row,data.numbers,Page.CLOSED);
                break;
            case INFO:back();break;
            default:break;
        }
    }

    private String[] modes(){return new String[]{t("All callers"),t("Only from list"),t("None")};}
    private void modes(Canvas c)throws IOException{
        int[] icons={60983,60983,60983};icons[data.mode]=58914;
        ui.securityRows(c,title(),modes(),icons,row,t("Select"),row==1?t("Edit"):t("More"));
        if(data.mode!=AcceptStore.ALL&&!held)ui.centered(c,"Screening access off",264,18,ui.artwork.color("Text"));
    }
    private void accepted(Canvas c)throws IOException{
        String[] rows=new String[names.length+1];rows[0]=t("New");
        boolean showNames=access.contacts();
        for(int i=1;i<rows.length;i++)rows[i]=showNames?names[i-1]:data.numbers.get(i-1);
        ui.securityRows(c,t("Accepted list"),rows,null,index,t(index==0?"Add":"Delete"),index==0?"":t("View"));
    }
    private void overlay(Canvas c,boolean delete)throws IOException{
        if(delete)accepted(c);else modes(c);
        c.drawColor(0x60ffffff);c.drawBitmap(ui.artwork.themeImage("Popup_image"),13,41,null);
        int color=ui.artwork.color("Popup_text");
        String body=delete?data.numbers.get(index-1):t("Accepted calls list empty");
        List<String> lines=ui.wrap(body,25,196);
        int count=Math.min(5,lines.size());
        for(int i=0;i<count;i++)ui.centered(c,lines.get(i),151-14*(count-1)+28*i,25,color);
        if(delete){
            if(data.mode==AcceptStore.LIST&&names.length==1)ui.centered(c,"Restores All callers",221,17,color);
            ui.centered(c,t("Delete?"),257,25,color);
        }
        ui.softkeys(c,t(delete?"Yes":"OK"),delete?t("No"):"");
    }
    private void confirm(Canvas c,String message)throws IOException{
        ui.message(c,title(),message,0,t("Yes"),t("No"));
        ui.messageMore(c,java.util.Arrays.asList(t("Yes"),t("No")),yes?0:1,t("Yes"),t("No"));
    }
    void draw(Canvas c)throws IOException{
        String select=t("Select"),back=t("Back");
        switch(page){
            case MODES:modes(c);break;
            case MORE:
                modes(c);
                ui.messageMore(c,java.util.Arrays.asList(t("Accepted list"),"Test number","Screening access",
                        "Android settings",t("Delete all"),t("Info")),more,select,back);break;
            case EMPTY:case DELETE:overlay(c,page==Page.DELETE);break;
            case LIST:accepted(c);break;
            case ADD:ui.securityRows(c,t("New"),new String[]{t("Contacts"),t("Enter number")},null,add,select,back);break;
            case CONTACTS:contacts.draw(c);break;
            case NUMBER:case TEST:ui.smallEditor(c,page==Page.TEST?"Test number":title(),null,editor,select,back,60185);break;
            case SAVE:ui.message(c,t("Accepted list"),target+"\nSave this number? Contact changes will not update it.",0,t("Save"),t("Cancel"));break;
            case CONFIRM:confirm(c,row==1?"Silence eligible calls outside the list? Calls can still be answered.":"Silence all eligible calls? Calls can still be answered.");break;
            case CHOOSE_DELETE:confirm(c,data.numbers.get(index-1)+"\n"+t("Delete?")+
                    (data.mode==AcceptStore.LIST&&names.length==1?" Restores All callers.":""));break;
            case CLEAR_LIST:confirm(c,"Clear accepted list?"+(data.mode==AcceptStore.LIST?" All callers will ring again.":""));break;
            case RESET:confirm(c,"List unreadable. Clear list and restore All callers?");break;
            case ACCESS:
                if(held)ui.message(c,title(),"Screening access on. Use All callers to turn filtering off. Change the caller ID app in Android Default apps.",0,t("OK"),back);
                else ui.message(c,title(),"Make K770 your caller ID app? Android shares caller numbers for local filtering. Replaces your current screening app. Saved rules resume on grant.",0,"Android",back);
                break;
            case INFO:ui.message(c,title(),message,scroll,t("OK"),back);break;
            case CLOSED:return;
            default:ui.message(c,title(),t("Please wait"),0,"","");
        }
        presented=true;
    }
}
