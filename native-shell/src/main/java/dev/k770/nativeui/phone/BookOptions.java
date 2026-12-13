package dev.k770.nativeui.phone;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.os.Build;
import android.provider.ContactsContract.CommonDataKinds.Phone;
import android.telecom.TelecomManager;
import dev.k770.nativeui.SonyUi;
import dev.k770.nativeui.messages.MessagesContract;
import java.io.IOException;
import java.util.Collections;
import java.util.List;
import static dev.k770.nativeui.SonyApp.*;

/** Phonebook options. The personal card never goes through the Contacts writer. */
final class BookOptions {
    interface Host {
        void contacts();
        void launch(String action);
        void edit(ContactCard draft,boolean personal);
        void send(ContactCard mine);
        void dial(String number);
        boolean allowed(String permission,boolean ask);
    }
    interface Radio {
        List<SimBook.Entry> entries(boolean service)throws IOException;
        List<String> emergency()throws IOException;
    }
    static Radio android(Context context){
        return new Radio(){
            public List<SimBook.Entry> entries(boolean service)throws IOException{return SimBook.read(context,service);}
            public List<String> emergency()throws IOException{return EmergencyNumbers.read(context);}
        };
    }

    private enum Page { ROOT, MINE, SPECIAL, ADVANCED, SORT, DEFAULT, SIM, DETAIL, DELETE, INFO, LOADING, DELETING }
    private static final String[] OPTIONS={"Speed dial","My business card","Groups","SIM contacts","Special numbers","Advanced"};
    private static final String[] ADVANCED={"Default contacts","Memory status","Copy from SIM","Sort order","Search","Import vCard"};
    private static final String[] SPECIAL={"Fixed dialling","My numbers","Service numbers","Emergency nos."};
    private static final String[] SORT={"By first name","By last name"};
    private static final String[] DEFAULT={"Phone contacts","SIM contacts"};
    private static final String[] MINE={"Send my card","Edit my card","Delete my card","View"};
    private static final String[] ADD={"Edit my card"}, RESET={"Delete my card"};
    private static final String CONTACTS=Manifest.permission.READ_CONTACTS, STATE=Manifest.permission.READ_PHONE_STATE;
    private static final String LAST="book_last_name", SIM_FIRST="book_sim";
    private final SonyUi ui;
    private final Host host;
    private final PhoneData data;
    private final ContactPanel.Source source;
    private final Radio radio;
    private final SharedPreferences prefs;
    private MyCardStore.Snapshot mine;
    private Page page=Page.ROOT,previous=Page.ROOT;
    private int root,advanced,special,personal,choice,row,scroll,epoch;
    private boolean presented,service,copy,personalEditor,simEditor,memoryPanel;
    private List<SimBook.Entry> entries=Collections.emptyList();
    private String[] names=new String[0];
    private String title="",body="",sensitive="";
    BookOptions(SonyUi ui,PhoneData data,ContactPanel.Source source,Host host,Radio radio){
        this.ui=ui;this.data=data;this.source=source;this.host=host;this.radio=radio;
        prefs=ui.activity.getSharedPreferences("phone_defaults",Context.MODE_PRIVATE);
    }
    private String t(String key){return BookOptionLabels.text(ui,key);}
    boolean lastName(){return prefs.getBoolean(LAST,false);}
    boolean simDefault(){return Build.VERSION.SDK_INT>=31&&prefs.getBoolean(SIM_FIRST,false);}
    void close(){
        epoch++;mine=null;entries=Collections.emptyList();names=new String[0];
        title=body=sensitive="";advanced=special=personal=choice=row=scroll=root=0;
        presented=personalEditor=simEditor=false;page=Page.ROOT;
    }
    void open(int index){close();root=index;show(Page.ROOT);}
    void defaultSim(){open(3);readSim(false,false);}
    void interrupt(){presented=false;}
    private void show(Page next){memoryPanel=false;page=next;scroll=0;presented=false;ui.invalidate();}
    private void info(String heading,String message,Page back){
        title=heading;body=message;previous=back;show(Page.INFO);
    }
    private void dismiss(){
        if(page==Page.ROOT){close();host.contacts();return;}
        if(page==Page.DELETING)return;
        if(page==Page.LOADING)epoch++;
        Page to;
        switch(page){
            case INFO:case LOADING:to=previous;break;
            case DELETE:to=Page.MINE;break;
            case SIM:to=service?Page.SPECIAL:copy?Page.ADVANCED:Page.ROOT;break;
            case DETAIL:to=Page.SIM;break;
            case SORT:case DEFAULT:to=Page.ADVANCED;break;
            default:to=Page.ROOT;
        }
        if(to!=Page.SIM&&to!=Page.DETAIL){
            entries=Collections.emptyList();names=new String[0];sensitive="";
        }
        if(to!=Page.MINE)mine=null;
        title=body="";if(to==Page.DETAIL)detail();else show(to);
    }
    boolean simEditor(){return simEditor;}
    private void detail(){
        SimBook.Entry item=entries.get(row);
        body=t("SIM")+" "+item.slot+"\n"+item.name+"\n"+item.number;
        show(Page.DETAIL);
    }
    void touch(float x,float y){
        checkAccess();
        String[] list=keys();
        if(y<64||y>=281)return;
        int target=(int)((y-64)/31);
        if(page==Page.SIM){
            target+=Math.max(0,row-6);
            if(target<names.length)focus(target);
        }else if(list!=null&&target<list.length){
            focus(target);
            if(page!=Page.SORT&&page!=Page.DEFAULT)key(SELECT,0,0);
        }
    }
    void checkAccess(){
        if(!sensitive.isEmpty()&&!host.allowed(sensitive,false)){
            int index=root;open(index);info(t(OPTIONS[root]),"Access was removed.",Page.ROOT);
        }
    }
    private String[] keys(){
        switch(page){
            case ROOT:return OPTIONS;
            case SPECIAL:return SPECIAL;
            case ADVANCED:return ADVANCED;
            case MINE:return mine.corrupt()?RESET:mine.present()?MINE:ADD;
            case SORT:return SORT;
            case DEFAULT:return DEFAULT;
            default:return null;
        }
    }
    private int index(){
        switch(page){
            case ROOT:return root;
            case MINE:return personal;
            case SPECIAL:return special;
            case ADVANCED:return advanced;
            case SIM:return row;
            default:return choice;
        }
    }
    private void focus(int i){
        switch(page){
            case ROOT:root=i;break;
            case MINE:personal=i;break;
            case SPECIAL:special=i;break;
            case ADVANCED:advanced=i;break;
            case SIM:row=i;break;
            default:choice=i;
        }
        presented=false;ui.invalidate();
    }
    private String heading(){
        switch(page){
            case ROOT:return t("Options");
            case SPECIAL:return t("Special numbers");
            case ADVANCED:return t("Advanced");
            case MINE:case DELETE:case DELETING:return t("My business card");
            case SORT:return t("Sort order");
            case DEFAULT:return t("Default contacts");
            case SIM:case DETAIL:return t(service?"Service numbers":copy?"Copy from SIM":"SIM contacts");
            default:return title;
        }
    }
    private void loading(String key,String permission,Page back){
        title=t(key);sensitive=permission;previous=back;epoch++;show(Page.LOADING);
    }
    private MyCardStore store(){return new MyCardStore(ui.activity);}
    private void readMine(boolean numbers){
        loading(numbers?"My numbers":"My business card","",numbers?Page.SPECIAL:Page.ROOT);
        int token=epoch;
        data.submit(()->store().read(),(snapshot,error)->{
            if(token!=epoch)return;
            if(error!=null){info(title,"Cannot read the local card.",previous);return;}
            if(numbers){
                StringBuilder list=new StringBuilder();
                for(ContactCard.Tel phone:snapshot.card().numbers)list.append(phone.value).append('\n');
                info(title,list.length()==0?t("No info available")+"\nEdit My business card to add a number.":
                        t("My business card")+"\n"+list,previous);
                return;
            }
            personal=0;mine=snapshot;
            if(snapshot.corrupt())info(title,"Unreadable local card. Only Delete my card can reset it.",Page.MINE);
            else show(Page.MINE);
        });
    }
    void saveMine(ContactCard draft,PhoneData.Result<Boolean> result){
        MyCardStore.Snapshot before=mine;
        int token=epoch;
        data.submit(()->store().save(before,draft),(saved,error)->{
            if(token!=epoch)return;
            if(error==null)mine=saved;
            result.done(error==null,error);
        });
    }
    private void delete(){
        MyCardStore.Snapshot before=mine;
        int token=++epoch;
        show(Page.DELETING);
        data.submit(()->store().delete(before),(saved,error)->{
            if(token!=epoch)return;
            if(error==null){mine=saved;personal=0;show(Page.MINE);}
            else info(heading(),"Card changed or unavailable. Reopen My business card.",Page.ROOT);
        });
    }
    boolean editorClosed(boolean saved){
        if(personalEditor){
            personalEditor=false;personal=mine.present()?1:0;
            if(saved)info(t("My business card"),t("Business card saved"),Page.MINE);
            else show(Page.MINE);
        }else if(simEditor){
            simEditor=false;
            if(!host.allowed(CONTACTS,false)){open(3);return true;}
            if(saved)info(heading(),t("Contact added"),Page.SIM);
            else detail();
        }else return false;
        return true;
    }
    private void readSim(boolean services,boolean copying){
        if(Build.VERSION.SDK_INT<31){
            info(t("SIM contacts"),"SIM phonebook access requires Android 12 or later.",page);return;
        }
        if(!host.allowed(CONTACTS,true))return;
        service=services;copy=copying;
        loading(service?"Service numbers":"SIM contacts",CONTACTS,page);
        int token=epoch;
        data.submit(()->radio.entries(services),(rows,error)->{
            if(token!=epoch)return;
            checkAccess();if(token!=epoch)return;
            if(error!=null||rows==null){info(title,"SIM phonebook unavailable. Check SIM and Contacts access.",previous);return;}
            if(rows.isEmpty()){info(title,t(service?"No service numbers":"No SIM contacts"),previous);return;}
            entries=rows;row=0;names=new String[rows.size()];
            for(int i=0;i<rows.size();i++){
                SimBook.Entry item=rows.get(i);
                names[i]=(item.name.isEmpty()?item.number:item.name)+"  "+t("SIM")+" "+item.slot;
            }
            show(Page.SIM);
        });
    }
    private void emergency(){
        if(Build.VERSION.SDK_INT<29){info(t("Emergency nos."),"Use the Android emergency dialer.",Page.SPECIAL);return;}
        if(!host.allowed(STATE,true))return;
        loading("Emergency nos.",STATE,Page.SPECIAL);int token=epoch;
        data.submit(radio::emergency,(numbers,error)->{
            if(token!=epoch)return;
            checkAccess();if(token!=epoch)return;
            String value=error!=null?"List unavailable.":numbers.isEmpty()?t("List empty"):String.join("\n",numbers);
            info(title,value+"\nUse Android's emergency dialer for emergency calls.",Page.SPECIAL);
        });
    }
    private void memory(){
        if(!host.allowed(CONTACTS,true))return;
        loading("Memory status",CONTACTS,Page.ADVANCED);int token=epoch;
        source.contacts((all,error)->{
            if(token!=epoch)return;
            checkAccess();if(token!=epoch)return;
            if(error!=null){info(title,"Contacts unavailable.",previous);return;}
            int count=0;for(PhoneData.Contact contact:all)count+=contact.numbers.size();
            String phone=t("Phone memory")+"\n "+t("Contacts")+" "+all.size()+"\n "+t("Numbers")+" "+count+
                    "\n"+t("SIM card memory")+"\n "+t("Numbers")+" ";
            data.submit(()->radio.entries(false),(rows,failure)->{
                if(token!=epoch)return;
                checkAccess();if(token!=epoch)return;
                int total=0;
                if(failure==null)for(SimBook.Entry entry:rows)if(!entry.number.isEmpty())total++;
                info(title,phone+(failure==null?Integer.toString(total):"-"),Page.ADVANCED);
                memoryPanel=true;
            });
        });
    }
    private void copyEntry(){
        SimBook.Entry item=entries.get(row);
        if(item.name.length()>254||!item.number.isEmpty()&&PhoneLogic.historyNumber(item.number).isEmpty()){
            info(heading(),"This entry cannot be copied to a standard phone number field.",Page.DETAIL);return;
        }
        ContactCard draft=new ContactCard();draft.name=item.name;
        if(!item.number.isEmpty())draft.numbers.add(new ContactCard.Tel(item.number,Phone.TYPE_MOBILE));
        simEditor=true;host.edit(draft,false);
    }
    private void choose(String action){
        switch(action){
            case "My business card":readMine(false);break;
            case "Send my card":host.send(mine.card());break;
            case "Edit my card":personalEditor=true;host.edit(mine.card(),true);break;
            case "Delete my card":show(Page.DELETE);break;
            case "View":info(heading(),new VCardFields(mine.card(),-1,true).summary(ui),Page.MINE);break;
            case "Special numbers":show(Page.SPECIAL);break;
            case "Advanced":show(Page.ADVANCED);break;
            case "Fixed dialling":
                try{ui.activity.startActivity(new Intent(TelecomManager.ACTION_SHOW_CALL_SETTINGS));}
                catch(RuntimeException missing){info(t(action),"Open your phone app's SIM call settings.",Page.SPECIAL);}
                break;
            case "Emergency nos.":emergency();break;
            case "Service numbers":readSim(true,false);break;
            case "SIM contacts":readSim(false,false);break;
            case "Copy from SIM":readSim(false,true);break;
            case "My numbers":readMine(true);break;
            case "Memory status":memory();break;
            case "Sort order":choice=lastName()?1:0;show(Page.SORT);break;
            case "Default contacts":choice=simDefault()?1:0;show(Page.DEFAULT);break;
            default:host.launch(action);
        }
    }
    private void preference(){
        if(page==Page.DEFAULT&&choice==1&&Build.VERSION.SDK_INT<31){
            info(heading(),"SIM phonebook access requires Android 12 or later.",page);return;
        }
        prefs.edit().putBoolean(page==Page.DEFAULT?SIM_FIRST:LAST,choice==1).apply();
        dismiss();
    }
    void key(int key,int unicode,int repeat){
        checkAccess();
        if(page==Page.DELETING)return;
        boolean move=key==UP||key==DOWN,ok=key==SELECT||key==LSK;
        if(!move&&repeat!=0)return;
        if(key==BACK||key==LEFT){dismiss();return;}
        if(page==Page.ROOT&&(unicode=='*'||unicode=='#')){
            host.launch(unicode=='*'?"Search":"Import vCard");return;
        }
        String[] list=keys();
        if(page==Page.SIM)list=names;
        if(move){
            int d=key==DOWN?1:-1;
            if(list!=null)focus(Math.floorMod(index()+d,list.length));
            else if(page==Page.INFO||page==Page.DETAIL)
                scroll=Math.max(0,Math.min(scroll+d,ui.wrap(body,20,230).size()-9));
            ui.invalidate();return;
        }
        if(page==Page.INFO){if(ok||key==RSK)dismiss();return;}
        if(page==Page.LOADING){if(key==RSK)dismiss();return;}
        if(page==Page.DELETE){
            if(key==RSK)dismiss();else if(key==LSK&&presented)delete();
            return;
        }
        if(page==Page.SIM){
            if(key==RSK)dismiss();
            else if(unicode>=32){
                int found=PhoneLogic.jump(row+1,names.length,unicode,i->names[i]);if(found>0)focus(found-1);
            }else if(ok&&presented){
                detail();
            }
            return;
        }
        if(page==Page.DETAIL){
            if(!presented)return;
            SimBook.Entry item=entries.get(row);
            String number=PhoneLogic.historyNumber(item.number);
            if((key==RSK&&!service&&!copy)||(ok&&copy))copyEntry();
            else if(key==RSK)dismiss();
            else if((ok||key==CALL)&&!number.isEmpty()){close();host.dial(number);}
            else if(key==RIGHT&&!service&&!number.isEmpty()){
                android.os.Bundle args=new android.os.Bundle();args.putString(MessagesContract.ADDRESS,number);
                ui.open("Msg_WriteNew",args);
            }
            return;
        }
        String action=list[index()];
        if(key==RSK){
            String help=BookOptionLabels.info(ui,action);
            if(!help.isEmpty())info(t(action),help,page);
        }else if(ok||key==RIGHT){
            if(page==Page.SORT||page==Page.DEFAULT){if(presented)preference();}
            else choose(action);
        }
    }
    void draw(Canvas c)throws IOException{
        checkAccess();
        String[] items=keys();
        if(items!=null){
            String[] labels=new String[items.length];for(int i=0;i<items.length;i++)labels[i]=t(items[i]);
            int[] icons=null;
            if(page==Page.SORT||page==Page.DEFAULT){
                boolean second=page==Page.SORT?lastName():simDefault();
                icons=new int[]{second?60983:58914,second?58914:60983};
            }
            ui.securityRows(c,heading(),labels,icons,index(),t("Select"),
                    BookOptionLabels.info(ui,items[index()]).isEmpty()?"":t("Info"));
        }else if(page==Page.SIM)ui.securityRows(c,heading(),names,null,row,t("Select"),t("Back"));
        else if(page==Page.DETAIL){
            boolean valid=!PhoneLogic.historyNumber(entries.get(row).number).isEmpty();
            ui.message(c,heading(),body,scroll,copy?t("Save to Contacts"):valid?t("Edit"):"",
                    service||copy?t("Back"):t("Save to Contacts"));
        }else if(page==Page.DELETE)ui.message(c,heading(),t("Delete business card?"),0,t("Yes"),t("No"));
        else if(page==Page.INFO&&memoryPanel){
            ui.title(c,title);
            int panel=c.save();c.clipRect(6,69,232,284);c.drawColor(0xff000000);
            c.clipRect(7,70,230,283);c.drawColor(0xffeeecf3);
            int y=89;
            for(String line:body.split("\n")){
                for(String part:ui.wrap(line,20,219)){
                    ui.text(c,part,9,y,20,0xff000000);y+=24;
                }
            }
            c.restoreToCount(panel);ui.softkeys(c,t("OK"),"");
        }
        else if(page==Page.INFO)ui.message(c,title,body,scroll,t("OK"),"");
        else ui.message(c,heading(),page==Page.LOADING?"Loading...":"Deleting...",0,"",page==Page.LOADING?t("Back"):"");
        presented=true;
    }
}
