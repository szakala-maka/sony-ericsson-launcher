package dev.k770.nativeui.phone;

import android.Manifest;
import android.app.Activity;
import android.app.NotificationManager;
import android.app.role.RoleManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.telecom.Call;
import android.telecom.PhoneAccount;
import android.telecom.PhoneAccountHandle;
import android.telecom.TelecomManager;
import android.telephony.PhoneNumberUtils;
import android.telephony.TelephonyManager;
import dev.k770.nativeui.messages.MessagesContract;
import dev.k770.nativeui.SonyApp;
import dev.k770.nativeui.SonyEditor;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Native Sony phonebook, history, dial input and real Telecom call controls. */
public final class SonyPhoneApp implements SonyApp {
    public static final int REQUEST_PERMISSIONS=7701,REQUEST_DIALER=7702;
    private static final int DIAL=0,CONTACTS=1,CONTACT=2,RECENTS=3,RECENT=4,OPTIONS=5,
            EDIT_NAME=6,EDIT_NUMBER=7,DELETE=8,NOTICE=9,ACCOUNTS=10,CALL_OPTIONS=11,EMERGENCY=12,EDIT_PICK=13,CONTACT_MORE=14,DEFAULT_NUMBER=15;
    private final SonyUi ui;
    private static final int SPEED=16,CONTACT_OPTIONS=17;
    private boolean speedFromContacts;
    private final SpeedDial speed;
    /** Standby prefill only. Never resolves providers, requests permissions or starts a call. */
    public static String speedNumber(Context context,int digit){return SpeedDial.number(context,digit);}
    private final PhoneData data;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final SonyEditor dial=new SonyEditor("",true),editor=new SonyEditor();
    private final Map<String,String> labels=new HashMap<>();
    private final List<PhoneData.Contact> contacts=new ArrayList<>();
    private final List<PhoneData.Recent> recents=new ArrayList<>();
    private final List<PhoneAccountHandle> accounts=new ArrayList<>();
    private final List<String> accountLabels=new ArrayList<>();
    private int page=DIAL,selected,contactSelected,recentSelected,filter,optionsFrom=DIAL,noticeFrom=DIAL,scroll;
    private int contactsVersion,recentsVersion;
    private long restoreContact=-1,restorePhone=-1;
    private boolean restoreEdit;
    private final PhoneLogic.ContactSearch contactSearch=new PhoneLogic.ContactSearch();
    private long restoredRowId=-1;
    private long contactsOpened=-1;
    private String searchInitial="",searchTitle="";
    private final Runnable expireSearch=()->{clearSearch();redrawSearch();};
    private void redrawSearch(){if(active&&page==CONTACTS)ui.invalidate();}
    private void clearSearch(){main.removeCallbacks(expireSearch);searchInitial=searchTitle="";}
    private void searchContacts(int unicode){
        contactSelected=PhoneLogic.jump(contactSelected,contacts.size(),unicode,i->contacts.get(i).name);
        if(contactSelected==0)return;
        searchInitial=PhoneLogic.initial(contacts.get(contactSelected-1).name,unicode);
        searchTitle=PhoneLogic.searchTitle(unicode,searchInitial);
        if(!searchInitial.isEmpty())main.postDelayed(expireSearch,1000);
    }
    private long selectedRowId(){
        return contactSelected>0&&contactSelected<=contacts.size()?contacts.get(contactSelected-1).id:restoredRowId;
    }
    private boolean active,destroyed,loading,writing,hadCalls;
    private String notice="",noticeTitle="Phone",editName="",editNumber="",pendingNumber="";
    private PhoneData.Contact contact,editContact;
    private PhoneData.Number editPhone;
    private PhoneData.Recent recent;
    private Call accountCall;
    private final SonyInCallService.Listener callListener=this::callsChanged;
    private void callsChanged(){
        boolean now=SonyInCallService.hasCalls();
        if(now&&!hadCalls){page=DIAL;selected=0;}
        if(!now&&hadCalls){page=DIAL;show("Call",SonyInCallService.endReason(),DIAL);}
        hadCalls=now;ui.invalidate();
    }
    private final Runnable tick=new Runnable(){@Override public void run(){if(!active)return;if(SonyInCallService.hasCalls())ui.invalidate();main.postDelayed(this,1000);}};
    private final Runnable refresh=this::refreshVisible;
    private void refreshVisible(){
        if(!active)return;
        if(page==SPEED)speed.refresh();
        else if(isContactPage())loadContacts();
        else if(page==RECENTS||page==RECENT)loadRecents();
    }

    public SonyPhoneApp(SonyUi ui){this.ui=ui;dial.maximum=128;data=new PhoneData(ui.activity.getContentResolver(),()->{
        main.removeCallbacks(refresh);main.postDelayed(refresh,250);
    });speed=new SpeedDial(ui,data,this::preferred,()->request(Manifest.permission.READ_CONTACTS),this::t);}
    @Override public String appId(){return "phone";}
    @Override public boolean open(String id,Bundle args){
        if("Calls".equals(id)||"CallList".equals(id)){page=RECENTS;filter=args!=null&&args.getBoolean("missed")?1:0;selected=recentSelected=0;loadRecents();request(Manifest.permission.READ_CALL_LOG);}
        else if("Phonebook".equals(id)||"Contacts".equals(id)){
            page=CONTACTS;selected=contactSelected=0;
            clearSearch();contacts.clear();contact=null;
            restoredRowId=restoreContact=restorePhone=-1;restoreEdit=false;
            contactSearch.defer(PhoneLogic.standbyKey(args==null?0:args.getInt("initialDigit",0)));
            contactsOpened=SystemClock.uptimeMillis();
            // The shell calls resume immediately after open unless this app is already active.
            if(request(Manifest.permission.READ_CONTACTS)&&active)loadContacts();
        }
        else if("NewContact".equals(id)||"Phonebook_NewContact".equals(id)){
            contactsVersion++;loading=false;contacts.clear();contactSelected=0;contact=null;
            clearSearch();contactSearch.cancel();restoredRowId=-1;
            startEdit(null,null);
            // Dial > More supplies a draft. Only an explicit Save needs access to the provider.
            editNumber=PhoneLogic.dialable(args==null?"":args.getString("number",""));
        }
        else if("Dial".equals(id)){page=DIAL;dial.set(PhoneLogic.dialable(args==null?"":args.getString("number","")));}
        else if("SpeedDial".equals(id)){page=SPEED;speedFromContacts=false;speed.open(1);}
        else return false;
        ui.invalidate();return true;
    }
    private String t(String text){String found=labels.get(text);if(found!=null)return found;
        try{found=ui.text(text);}catch(IOException ex){found=text;}
        labels.put(text,found);return found;
    }
    private int color()throws IOException{return ui.artwork.color("Text");}
    @Override public void draw(Canvas c)throws IOException{
        if(SonyInCallService.hasCalls()&&page!=CALL_OPTIONS&&page!=NOTICE&&page!=ACCOUNTS){drawCall(c);return;}
        switch(page){
            case SPEED:speed.draw(c);break;
            case DIAL:drawDial(c);break;
            case CONTACTS:drawContacts(c);break;
            case CONTACT_OPTIONS:ui.list(c,t("Options"),Arrays.asList(t("Speed dial")),0,t("Select"),t("Back"));break;
            case CONTACT_MORE:drawContacts(c);c.drawColor(0x60ffffff);ui.messageMore(c,contactActions(),selected,t("Select"),t("Back"));break;
            case DEFAULT_NUMBER:case CONTACT:case EDIT_PICK:drawNumbers(c);break;
            case RECENTS:{List<String> rows=new ArrayList<>();for(PhoneData.Recent row:recents)rows.add(row.label());if(rows.isEmpty())rows.add(loading?t("Loading..."):t("No calls"));
                String[] headings={"Calls","Missed calls","Dialled","Answered"};ui.list(c,t(headings[filter]),rows,recentSelected,t("Open"),t("Back"));break;}
            case RECENT:ui.message(c,t("Calls"),recent==null?"":recent.label()+"\n"+displayNumber(recent)+"\n"+t(PhoneLogic.callType(recent.type))+"\n"+
                    DateFormat.getDateTimeInstance(DateFormat.SHORT,DateFormat.SHORT).format(new Date(recent.date))+"\n"+PhoneLogic.duration(recent.duration),scroll,t("Call"),t("Back"));break;
            case OPTIONS:ui.list(c,t("More"),optionLabels(),selected,t("Select"),t("Back"));break;
            case EDIT_NAME:ui.smallEditor(c,t("Edit"),t("Name:"),editor,t("Next"),t("Cancel"),60214);break;
            case EDIT_NUMBER:ui.editor(c,t("Number"),editor,t("Save"),t("Back"));break;
            case DELETE:ui.message(c,t("Delete contact?"),(contact==null?"":contact.name)+"\nThis removes the whole contact and all its numbers. Synced account changes may reach other devices.",scroll,t("Delete"),t("Cancel"));break;
            case NOTICE:ui.message(c,t(noticeTitle),notice,scroll,t("OK"),t("Back"));break;
            case ACCOUNTS:ui.list(c,"Calling account",accountLabels,selected,t("Call"),t("Cancel"));break;
            case CALL_OPTIONS:ui.list(c,t("More"),callOptions(),selected,t("Select"),t("Back"));break;
            case EMERGENCY:ui.message(c,"Emergency call","Emergency calls use Android's emergency dialer. No call has been placed.",scroll,
                    Build.VERSION.SDK_INT>=29?t("Open"):"",t("Back"));break;
        }
        if(writing)ui.centered(c,t("Saving..."),278,18,color());
    }
    private void drawContacts(Canvas c)throws IOException{
        if(searchInitial.isEmpty())ui.title(c,t("Contacts"));
        else{
            ui.title(c,"");
            c.drawBitmap(ui.artwork.icon(60334),2,35,null);
            ui.text(c,searchTitle,33,58,22,ui.artwork.color("Title_text"));
        }
        // The original expanded row is 58 px tall. Fade it under the fixed title and softkeys.
        long age=contactsOpened<0||!android.animation.ValueAnimator.areAnimatorsEnabled()?172:SystemClock.uptimeMillis()-contactsOpened;
        if(age<172)ui.invalidate();
        int layer=age>=47?c.save():c.saveLayerAlpha(0,62,240,290,(int)(255*age/47));
        int count=1+contacts.size()+(loading&&age>=172?1:0);
        int y=64;
        for(int i=Math.max(0,contactSelected-5);i<count;i++){
            y=PhoneLogic.contactTop(i,contactSelected);
            boolean focus=i==contactSelected;
            int height=focus?58:32;
            if(y+height>290)break;
            PhoneData.Contact row=i>0&&i<=contacts.size()?contacts.get(i-1):null;
            String name=i==0?t("New contact"):row==null?t("Loading..."):row.name.isEmpty()?t("No name"):row.name;
            if(focus)c.drawBitmap(ui.artwork.themeImage("Highlight_small_image"),null,new Rect(18,y,212,y+58),null);
            int ink=ui.artwork.color(focus?"Highlight_text":"Text");
            int clip=c.save();c.clipRect(3,y,231,y+height);
            ui.text(c,name,4,y+24,25,ink);
            if(focus&&row!=null&&!row.numbers.isEmpty()){
                PhoneData.Number number=row.numbers.get(preferred(row));
                c.drawBitmap(ui.artwork.icon(number.icon()),19,y+31,null);
                ui.text(c,number.value,47,y+49,22,ink);
            }
            c.restoreToCount(clip);y+=height;
        }
        c.restoreToCount(layer);
        int divider=y+PhoneLogic.dividerOffset(age);
        if(age>=47&&divider<290){int clip=c.save();c.clipRect(57,divider,175,divider+1);c.drawColor(color());c.restoreToCount(clip);}
        ui.softkeys(c,contactSelected==0?t("Add"):t("Open"),contactSelected==0?t("Options"):canOpenMore()?t("More"):t("Back"));
    }
    private void drawNumbers(Canvas c)throws IOException{
        if(contact==null){ui.message(c,t("Contacts"),t("Loading..."),0,"",t("Back"));return;}
        boolean picker=page==DEFAULT_NUMBER,edit=page==EDIT_PICK;
        ui.title(c,picker?t("Default number"):edit?t("Edit"):contact.name);
        int checked=picker?preferred(contact):-1,first=Math.max(0,selected-6);
        int count=numberCount()+(picker?0:edit?1:2);
        for(int i=first;i<count&&i<first+7;i++){
            int y=64+(i-first)*31;
            if(i==selected)c.drawBitmap(ui.artwork.themeImage("Highlight_small_image"),null,new Rect(15,y,215,y+32),null);
            int clip=c.save();c.clipRect(3,y,231,y+32);
            int x=4;
            String text;
            if(i<numberCount()){
                PhoneData.Number number=contact.numbers.get(i);
                if(picker){c.drawBitmap(ui.artwork.icon(i==checked?58914:60983),x,y+4,null);x+=27;}
                c.drawBitmap(ui.artwork.icon(number.icon()),x,y+4,null);x+=27;text=number.value;
            }else text=edit?t("Add number"):i==numberCount()?t("Edit"):t("Delete");
            ui.text(c,text,x,y+24,25,ui.artwork.color(i==selected?"Highlight_text":"Text"));
            c.restoreToCount(clip);
        }
        ui.softkeys(c,page==CONTACT&&selected<numberCount()?t("Call"):t("Select"),t("Back"));
    }
    private void drawDial(Canvas c)throws IOException{
        // CallInput.xml: FontE_60R, row=60, X=4 Y=55 W=232 H=172.
        if(dial.text.isEmpty()){ui.title(c,t("Call"));ui.centered(c,t("Enter number"),130,24,color());}
        else{
            int clip=c.save();c.clipRect(4,55,236,227);List<String> rows=ui.wrap(dial.text,60,232);int first=Math.max(0,rows.size()-2);
            for(int i=first;i<rows.size();i++)ui.text(c,rows.get(i),4,118+(i-first)*60,60,color());c.restoreToCount(clip);
        }
        ui.chrome.drawSoftkeys(c,dial.text.isEmpty()?t("More"):t("Call"),t("More"),dial.text.isEmpty()?t("Back"):t("Clear"));
    }
    private void drawCall(Canvas c)throws IOException{
        Call call=SonyInCallService.primary();if(call==null)return;
        // CallStatusCallIds.xml: FontE_24R, row height 31, x-offset 11.
        ui.centered(c,t(SonyInCallService.state(call)),88,24,color());
        int clip=c.save();c.clipRect(11,110,229,182);
        List<String> identity=ui.wrap(SonyInCallService.identity(call),24,218);
        for(int i=0;i<Math.min(2,identity.size());i++)ui.text(c,identity.get(i),11,141+i*31,24,color());c.restoreToCount(clip);
        String number=SonyInCallService.number(call);
        if(!number.equals(SonyInCallService.identity(call)))ui.centered(c,number,205,20,color());
        String status=(SonyInCallService.muted()?t("Muted")+"  ":"")+(SonyInCallService.speaker()?t("Speaker"):"");
        if(!status.isEmpty())ui.centered(c,status,237,18,color());
        // CallStatusInfo.xml: FontE_20R, height 24, x/y inset 5, timer left.
        if(call.getState()==Call.STATE_ACTIVE||call.getState()==Call.STATE_HOLDING)ui.text(c,PhoneLogic.duration(SonyInCallService.seconds(call)),5,280,20,color());
        String remaining=call.getRemainingPostDialSequence();
        if(remaining!=null&&!remaining.isEmpty())ui.centered(c,"Waiting: More > Send next digits",258,14,color());
        ui.softkeys(c,call.getState()==Call.STATE_RINGING?t("Answer"):t("More"),call.getState()==Call.STATE_RINGING?t("Reject"):t("End call"));
    }
    @Override public boolean key(int key,int unicode,int repeat){
        if(key==MENU)key=LSK;
        if((key==LSK||key==RSK||key==SELECT||key==CALL||key==END||key==BACK)&&repeat>0)return true;
        if(page==CONTACTS&&repeat==0){
            clearSearch();contactsOpened=-1;
            // A deliberate new key supersedes the shortcut. Held-key repeats do not.
            contactSearch.cancel();restoredRowId=-1;
        }
        if(key==END){if(SonyInCallService.hasCalls())callResult(SonyInCallService.end());else ui.exit();return true;}
        if(writing)return true;
        if(SonyInCallService.hasCalls()&&page!=NOTICE&&page!=CALL_OPTIONS&&page!=ACCOUNTS){
            Call call=SonyInCallService.primary();
            if(key==LSK||key==CALL){if(call.getState()==Call.STATE_RINGING)callResult(SonyInCallService.answer());else{page=CALL_OPTIONS;selected=0;}}
            else if(key==RSK)callResult(SonyInCallService.end());
            else if(key==BACK)ui.exit();
            else if(key==SELECT){page=CALL_OPTIONS;selected=0;}
            else if(repeat==0&&"0123456789*#".indexOf((char)unicode)>=0&&unicode!=0)callResult(SonyInCallService.dtmf((char)unicode));
            ui.invalidate();return true;
        }
        if(page==SPEED){
            if(speedFromContacts&&speed.exitsGrid(key)){page=CONTACTS;loadContacts();}
            else speed.key(key,unicode,repeat);
            ui.invalidate();return true;
        }
        if(page==CONTACTS&&key==RSK&&contactSelected==0){
            selected=0;page=CONTACT_OPTIONS;ui.invalidate();return true;
        }
        if(page==CONTACTS&&key==RSK&&canOpenMore()){
            contact=contacts.get(contactSelected-1);selected=0;page=CONTACT_MORE;ui.invalidate();return true;
        }
        if(key==BACK||key==RSK){back(key);ui.invalidate();return true;}
        if((page==EDIT_NAME||page==EDIT_NUMBER)&&(key==UP||key==DOWN)){editor.key(key,unicode,repeat);ui.invalidate();return true;}
        if(key==UP||key==DOWN){int delta=key==UP?-1:1;
            if(page==CONTACTS)contactSelected=cycle(contactSelected,delta,contacts.size()+1);
            else if(page==RECENTS)recentSelected=cycle(recentSelected,delta,recents.size());
            else if(page==CONTACT)selected=cycle(selected,delta,numberCount()+2);
            else if(page==CONTACT_MORE)selected=cycle(selected,delta,contactActions().size());
            else if(page==DEFAULT_NUMBER)selected=cycle(selected,delta,numberCount());
            else if(page==EDIT_PICK)selected=cycle(selected,delta,numberCount()+1);
            else if(page==OPTIONS)selected=cycle(selected,delta,optionLabels().size());
            else if(page==CALL_OPTIONS)selected=cycle(selected,delta,callOptions().size());
            else if(page==ACCOUNTS)selected=cycle(selected,delta,accounts.size());
            else scroll=Math.max(0,scroll+delta);
            ui.invalidate();return true;
        }
        if(page==RECENTS&&(key==LEFT||key==RIGHT)){filter=cycle(filter,key==LEFT?-1:1,4);recentSelected=0;loadRecents();ui.invalidate();return true;}
        if(page==EDIT_NAME||page==EDIT_NUMBER){
            if(key==LSK||key==SELECT){if(page==EDIT_NAME){editName=editor.text;editor.set(editNumber);editor.numeric=true;editor.maximum=128;page=EDIT_NUMBER;}
                else saveContact();}
            else editor.key(key,unicode,repeat);ui.invalidate();return true;
        }
        if(key==LSK||key==SELECT||key==CALL){activate(key);ui.invalidate();return true;}
        if(page==DIAL){
            if(repeat>0&&unicode=='0'&&dial.cursor==dial.text.length()&&dial.text.endsWith("0")){
                if(repeat==1)dial.set(dial.text.substring(0,dial.text.length()-1)+"+");
            }else dial.key(key,unicode,repeat);
            ui.invalidate();return true;
        }
        if(page==CONTACTS&&unicode>=32){
            if(repeat==0){
                if(loading&&contacts.isEmpty())contactSearch.defer(unicode);
                else searchContacts(unicode);
            }
            ui.invalidate();return true;
        }
        return key!=0||unicode>=32;
    }
    private static int cycle(int value,int delta,int count){return count<=0?0:(value+delta+count)%count;}
    private void activate(int key){switch(page){
        case DIAL:if((key==CALL||key==LSK)&&!dial.text.isEmpty())beginCall(dial.text);else if(key!=CALL)options(DIAL);else{page=RECENTS;loadRecents();request(Manifest.permission.READ_CALL_LOG);}break;
        case CONTACTS:
            if(contactSelected==0)startEdit(null,null);
            else if(contactSelected<=contacts.size()){contact=contacts.get(contactSelected-1);openContact();}
            break;
        case CONTACT:
            if(contact==null){if(restoreContact<0)page=CONTACTS;break;}
            if(selected<numberCount()){if(key==CALL||key==LSK)beginCall(contact.numbers.get(selected).value);else{dial.set(PhoneLogic.dialable(contact.numbers.get(selected).value));page=DIAL;}}
            else if(selected==numberCount()){if(contact.numbers.isEmpty())startEdit(contact,null);else{page=EDIT_PICK;selected=0;}}else{page=DELETE;scroll=0;}
            break;
        case CONTACT_OPTIONS:
            if(key!=CALL){page=SPEED;speedFromContacts=true;speed.open(1);}
            break;
        case CONTACT_MORE:
            if(key==CALL||loading||contact==null)break;
            if(selected==0)openContact();
            else if(selected==1){if(numberCount()==0)startEdit(contact,null);else{page=EDIT_PICK;selected=0;}}
            else if(selected==2&&numberCount()>1){page=DEFAULT_NUMBER;selected=preferred(contact);}
            else if(selected==contactActions().size()-2)draftContact();
            else if(selected==contactActions().size()-1){selected=numberCount()+1;page=DELETE;scroll=0;}
            break;
        case DEFAULT_NUMBER:
            if(key==CALL||loading||selected>=numberCount())break;
            if(!has(Manifest.permission.READ_CONTACTS)){page=CONTACTS;request(Manifest.permission.READ_CONTACTS);break;}
            defaults().edit().putLong(defaultKey(contact),contact.numbers.get(selected).dataId).apply();
            page=CONTACTS;break;
        case EDIT_PICK:startEdit(contact,selected<numberCount()?contact.numbers.get(selected):null);break;
        case RECENTS:
            if(!recents.isEmpty()&&recentSelected<recents.size()){recent=recents.get(recentSelected);page=RECENT;scroll=0;if(key==CALL)beginCall(displayNumber(recent));}break;
        case RECENT:if(key==CALL||key==LSK)beginCall(displayNumber(recent));break;
        case OPTIONS:activateOption();break;
        case DELETE:if(key==LSK||key==SELECT)deleteContact();break;
        case NOTICE:page=noticeFrom;scroll=0;break;
        case ACCOUNTS:if((key==CALL||key==LSK||accountCall!=null&&key==SELECT)&&selected<accounts.size()){
            if(accountCall!=null){Call target=accountCall;accountCall=null;page=DIAL;
                if(target.getState()==Call.STATE_SELECT_PHONE_ACCOUNT)try{target.phoneAccountSelected(accounts.get(selected),false);}
                catch(RuntimeException ex){callResult("Unable to select calling account");}
            }else place(pendingNumber,accounts.get(selected));}break;
        case CALL_OPTIONS:activateCallOption();break;
        case EMERGENCY:if(Build.VERSION.SDK_INT>=29&&(key==LSK||key==SELECT)){
            try{TelecomManager telecom=telecom();String system=telecom==null?null:telecom.getSystemDialerPackage();
                if(system==null||system.equals(ui.activity.getPackageName()))throw new IllegalStateException();
                ui.activity.startActivity(new Intent(Intent.ACTION_DIAL,Uri.fromParts("tel",pendingNumber,null)).setPackage(system));}
            catch(RuntimeException ex){show("Emergency call","Emergency dialer unavailable. Use the Android lock-screen Emergency button.",DIAL);}}
            break;
    }}
    private void back(int key){switch(page){
        case DIAL:if(key==RSK&&!dial.text.isEmpty())dial.key(CLEAR,0,0);else ui.exit();break;
        case CONTACTS:case RECENTS:ui.exit();break;
        case CONTACT_OPTIONS:page=CONTACTS;loadContacts();break;
        case CONTACT:case CONTACT_MORE:case DEFAULT_NUMBER:page=CONTACTS;break;
        case EDIT_PICK:page=CONTACT;selected=numberCount();break;
        case RECENT:page=RECENTS;break;
        case OPTIONS:page=optionsFrom;break;
        case EDIT_NAME:page=editContact==null?CONTACTS:CONTACT;if(page==CONTACTS)loadContacts();break;
        case EDIT_NUMBER:editNumber=editor.text;editor.set(editName);editor.numeric=false;editor.maximum=200;page=EDIT_NAME;break;
        case DELETE:page=CONTACT;break;
        case NOTICE:page=noticeFrom;scroll=0;break;
        case ACCOUNTS:accountCall=null;page=DIAL;break;
        case CALL_OPTIONS:case EMERGENCY:page=DIAL;break;
    }}
    private boolean canOpenMore(){
        return contactSelected>0&&contactSelected<=contacts.size()
                &&has(Manifest.permission.READ_CONTACTS);
    }
    private List<String> contactActions(){
        List<String> rows=new ArrayList<>();
        rows.add(t("Open contact"));rows.add(t("Edit contact"));
        if(numberCount()>1)rows.add(t("Default number"));
        rows.add(t("Send contact"));rows.add(t("Delete contact"));
        return rows;
    }
    private void draftContact(){
        if(!has(Manifest.permission.READ_CONTACTS)){page=CONTACTS;loadContacts();return;}
        String body=PhoneLogic.contactText(contact.name,numberCount()==0?"":contact.numbers.get(preferred(contact)).value);
        if(body.isEmpty()||body.length()>4000){show("Contacts","Contact details are empty or too long for a text message.",CONTACTS);return;}
        Bundle args=new Bundle();args.putString(MessagesContract.BODY,body);
        page=CONTACTS;
        ui.open("Msg_WriteNew",args);
    }
    private android.content.SharedPreferences defaults(){
        return ui.activity.getSharedPreferences("phone_defaults",android.content.Context.MODE_PRIVATE);
    }
    private String defaultKey(PhoneData.Contact row){return "contact."+row.id;}
    private int preferred(PhoneData.Contact row){
        long saved=row.numbers.size()>1?defaults().getLong(defaultKey(row),-1):-1;
        return PhoneLogic.preferredIndex(saved,row.numbers.size(),i->row.numbers.get(i).dataId);
    }
    private void openContact(){selected=Math.max(0,preferred(contact));page=CONTACT;}
    private int numberCount(){return contact==null?0:contact.numbers.size();}
    private String displayNumber(PhoneData.Recent row){return row.presentation==android.provider.CallLog.Calls.PRESENTATION_ALLOWED&&row.number!=null?row.number:"";}
    private void options(int from){optionsFrom=from;page=OPTIONS;selected=0;}
    private List<String> optionLabels(){return Arrays.asList(t("Enter number"),t("Contacts"),t("Calls"),t("New contact"),"Use as phone app","Call notification access");}
    private void activateOption(){int action=selected;selected=0;switch(action){
        case 0:page=DIAL;break;
        case 1:open("Phonebook",null);break;
        case 2:open("Calls",null);break;
        case 3:startEdit(null,null);break;
        case 4:page=optionsFrom;requestRole();break;
        case 5:page=optionsFrom;notificationAccess();break;
    }}
    private List<String> callOptions(){return Arrays.asList(t("End call"),t("Hold")+" / "+t("Retrieve"),SonyInCallService.muted()?"Unmute":t("Mute"),
            SonyInCallService.speaker()?"Speaker off":t("Speaker"),"Resume held call","Send next digits","Cancel next digits","Calling account");}
    private void activateCallOption(){int action=selected;page=DIAL;String error=null;switch(action){
        case 0:error=SonyInCallService.end();break;case 1:error=SonyInCallService.hold();break;
        case 2:error=SonyInCallService.mute();break;case 3:error=SonyInCallService.speakerphone();break;case 4:error=SonyInCallService.resumeHeld();break;
        case 5:case 6:Call call=SonyInCallService.primary();if(call!=null){try{call.postDialContinue(action==5);}catch(RuntimeException ex){error="Unable to change waiting digits";}}break;
        case 7:selectCallAccount();break;
    }callResult(error);}
    private void selectCallAccount(){
        Call call=SonyInCallService.primary();
        if(call==null||call.getState()!=Call.STATE_SELECT_PHONE_ACCOUNT){callResult("This call is not waiting for an account");return;}
        try{
            Bundle extras=call.getDetails().getExtras();ArrayList<PhoneAccountHandle> available=extras==null?null:extras.getParcelableArrayList(Call.AVAILABLE_PHONE_ACCOUNTS);
            if(available==null||available.isEmpty()){callResult("No calling accounts are available for this call");return;}
            accounts.clear();accountLabels.clear();TelecomManager manager=telecom();
            for(PhoneAccountHandle handle:available){PhoneAccount account=manager==null?null:manager.getPhoneAccount(handle);
                accounts.add(handle);accountLabels.add(account==null||account.getLabel()==null?"Calling account "+accounts.size():account.getLabel().toString());}
            accountCall=call;page=ACCOUNTS;selected=0;
        }catch(RuntimeException ex){callResult("Calling accounts are unavailable");}
    }
    private void callResult(String error){if(error!=null)show("Call",error,DIAL);}
    private void show(String title,String message,int returnPage){noticeTitle=title;notice=message;noticeFrom=returnPage;page=NOTICE;scroll=0;ui.invalidate();}
    private boolean has(String permission){return ui.activity.checkSelfPermission(permission)==PackageManager.PERMISSION_GRANTED;}
    private boolean request(String... permissions){List<String> missing=new ArrayList<>();for(String p:permissions)if(!has(p))missing.add(p);
        if(missing.isEmpty())return true;ui.activity.requestPermissions(missing.toArray(new String[0]),REQUEST_PERMISSIONS);return false;}
    private boolean isContactPage(){return page==CONTACTS||page==CONTACT||page==CONTACT_MORE||page==DEFAULT_NUMBER;}
    private void clearContactRows(){
        contactsVersion++;loading=false;contacts.clear();contactSelected=0;
        if(isContactPage()){contact=null;page=CONTACTS;}
    }
    private void acceptContactRows(List<PhoneData.Contact> rows){
        long rowId=selectedRowId();
        contacts.clear();contacts.addAll(rows);
        contactSelected=rowId>=0?PhoneLogic.contactRow(rowId,rows.size(),i->rows.get(i).id):Math.min(contactSelected,contacts.size());
        restoredRowId=-1;
        int key=contactSearch.take();
        if(page==CONTACTS&&key!=0)searchContacts(key);
    }
    private void loadContacts(){
        clearSearch();
        if(!has(Manifest.permission.READ_CONTACTS)){
            clearContactRows();
            return;
        }
        final int version=++contactsVersion;loading=true;data.contacts((rows,error)->{
            if(version!=contactsVersion)return;loading=false;
            if(!has(Manifest.permission.READ_CONTACTS)){
                contactSearch.cancel();restoredRowId=-1;clearContactRows();ui.invalidate();return;
            }
            if(error!=null){contactSearch.cancel();if(isContactPage()||restoreContact>=0)show("Contacts",error,restoreEdit?EDIT_NUMBER:CONTACTS);return;}
            acceptContactRows(rows);
            if(restoreContact>=0){
                PhoneData.Contact found=null;for(PhoneData.Contact item:rows)if(item.id==restoreContact){found=item;break;}
                boolean missingNumber=false;
                if(found!=null){contact=found;if(restoreEdit){editContact=found;editPhone=null;for(PhoneData.Number phone:found.numbers)if(phone.dataId==restorePhone)editPhone=phone;
                    missingNumber=restorePhone>=0&&editPhone==null;}}
                restoreContact=-1;restorePhone=-1;restoreEdit=false;
                if(found==null){contact=null;editContact=null;editPhone=null;
                    if(page==CONTACT||page==EDIT_NAME||page==EDIT_NUMBER)show("Contacts","The contact being edited was removed. Reopen Contacts.",CONTACTS);}
                else if(missingNumber&&(page==EDIT_NAME||page==EDIT_NUMBER))show("Contacts","The number being edited was removed. Reopen Edit before saving.",CONTACT);
            }
            if(contact!=null){PhoneData.Contact found=null;for(PhoneData.Contact item:rows)if(item.id==contact.id){found=item;break;}
                if(page==CONTACT_MORE||page==DEFAULT_NUMBER){
                    // Refresh by identity. Never apply the old cursor to a replacement row.
                    if(found==null||(found.numbers.size()>1)!=(numberCount()>1)){page=CONTACTS;contact=found;}
                    else{
                        contactSelected=rows.indexOf(found)+1;
                        if(page==DEFAULT_NUMBER){
                            long id=contact.numbers.get(selected).dataId;
                            List<PhoneData.Number> numbers=found.numbers;
                            selected=PhoneLogic.preferredIndex(id,numbers.size(),i->numbers.get(i).dataId);
                            if(found.numbers.get(selected).dataId!=id)page=CONTACTS;
                        }
                        contact=found;
                    }
                }else if(found==null&&page==CONTACT){contact=null;page=CONTACTS;}
                else if(found!=null){
                    contact=found;
                    if(page==CONTACT)selected=Math.min(selected,numberCount()+1);
                }}
            ui.invalidate();
        });
    }
    private void loadRecents(){
        if(!has(Manifest.permission.READ_CALL_LOG)){loading=false;return;}
        final int version=++recentsVersion;int type=filter==1?3:filter==2?2:filter==3?1:0;loading=true;
        data.recents(type,(rows,error)->{if(version!=recentsVersion)return;loading=false;if(error!=null){if(page==RECENTS||page==RECENT)show("Calls",error,RECENTS);return;}
            recents.clear();recents.addAll(rows);recentSelected=Math.min(recentSelected,Math.max(0,recents.size()-1));ui.invalidate();});
    }
    private void startEdit(PhoneData.Contact original,PhoneData.Number number){
        restoreContact=-1;restorePhone=-1;restoreEdit=false;
        editContact=original;editPhone=number;editName=original==null?"":original.name;editNumber=number==null?"":number.value;
        editor.set(editName);editor.numeric=false;editor.sentenceCase=true;editor.hashSeparators=false;editor.maximum=200;page=EDIT_NAME;
    }
    private void saveContact(){
        editNumber=editor.text;String number=PhoneLogic.dialable(editNumber);
        if(!editNumber.isEmpty()&&number.isEmpty()){show("Contacts","Enter a valid telephone number.",EDIT_NUMBER);return;}
        if(editName.trim().isEmpty()&&number.isEmpty()){show("Contacts","Enter a name or number.",EDIT_NUMBER);return;}
        if(!request(Manifest.permission.READ_CONTACTS,Manifest.permission.WRITE_CONTACTS))return;
        if(restoreContact>=0){show("Contacts","Wait for the contact to load before saving.",EDIT_NUMBER);return;}
        writing=true;data.save(editContact,editPhone,editName.trim(),number,(ok,error)->{
            writing=false;if(error!=null)show("Contacts",error,EDIT_NUMBER);else{page=CONTACTS;editContact=null;editPhone=null;loadContacts();}ui.invalidate();});
    }
    private void deleteContact(){
        if(contact==null){page=CONTACTS;return;}
        if(!request(Manifest.permission.READ_CONTACTS,Manifest.permission.WRITE_CONTACTS))return;
        writing=true;data.delete(contact,(ok,error)->{writing=false;if(error!=null)show("Contacts",error,CONTACT);else{contact=null;page=CONTACTS;loadContacts();}ui.invalidate();});
    }
    private TelecomManager telecom(){return ui.activity.getSystemService(TelecomManager.class);}
    private boolean isDefault(){TelecomManager manager=telecom();try{return manager!=null&&ui.activity.getPackageName().equals(manager.getDefaultDialerPackage());}catch(RuntimeException ex){return false;}}
    private void requestRole(){
        try{
            if(isDefault()){show("Phone","Sony phone is already the default phone app.",DIAL);return;}
            Intent intent;
            if(Build.VERSION.SDK_INT>=29){RoleManager roles=ui.activity.getSystemService(RoleManager.class);
                if(roles==null||!roles.isRoleAvailable(RoleManager.ROLE_DIALER)){show("Phone","This device does not offer a default phone role.",DIAL);return;}
                intent=roles.createRequestRoleIntent(RoleManager.ROLE_DIALER);
            }else intent=new Intent(TelecomManager.ACTION_CHANGE_DEFAULT_DIALER).putExtra(TelecomManager.EXTRA_CHANGE_DEFAULT_DIALER_PACKAGE_NAME,ui.activity.getPackageName());
            ui.activity.startActivityForResult(intent,REQUEST_DIALER);
        }catch(RuntimeException ex){show("Phone","The Android default phone picker is unavailable.",DIAL);}
    }
    private void notificationAccess(){
        if(Build.VERSION.SDK_INT>=33&&!request(Manifest.permission.POST_NOTIFICATIONS))return;
        try{
            NotificationManager manager=ui.activity.getSystemService(NotificationManager.class);
            if(Build.VERSION.SDK_INT>=34&&manager!=null&&!manager.canUseFullScreenIntent()){
                ui.activity.startActivity(new Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,Uri.parse("package:"+ui.activity.getPackageName())));
            }else ui.activity.startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,ui.activity.getPackageName()));
        }catch(RuntimeException ex){show("Phone","Call notification settings are unavailable.",DIAL);}
    }
    private void beginCall(String input){
        String number=PhoneLogic.dialable(input);
        if(!PhoneLogic.hasNumber(number)){show("Call","Enter a telephone number first.",page);return;}
        if(PhoneLogic.serviceCode(number)){show("Call","Network service and USSD codes are unavailable in this phone UI.",page);return;}
        pendingNumber=number;
        // The legacy check needs no dangerous permission and recognizes emergency
        // numbers before requesting the dialer role. Recheck subscription-aware
        // rules after READ_PHONE_STATE is available on API 29+.
        try{if(PhoneNumberUtils.isEmergencyNumber(number)){page=EMERGENCY;scroll=0;return;}}
        catch(RuntimeException ex){show("Call","Emergency-number rules are unavailable. Use the Android emergency dialer if needed.",DIAL);return;}
        if(!isDefault()){show("Phone","Choose More > Use as phone app from number entry, then press Call again. Android asks you to approve the default phone role.",DIAL);dial.set(number);return;}
        if(!request(Manifest.permission.CALL_PHONE,Manifest.permission.READ_PHONE_STATE))return;
        try{
            TelephonyManager radio=ui.activity.getSystemService(TelephonyManager.class);
            if(Build.VERSION.SDK_INT>=29&&radio!=null&&radio.isEmergencyNumber(number)){page=EMERGENCY;scroll=0;return;}
            TelecomManager manager=telecom();if(manager==null){show("Call","Telecom calling is unavailable on this device.",DIAL);return;}
            accountCall=null;accounts.clear();accountLabels.clear();
            for(PhoneAccountHandle handle:manager.getCallCapablePhoneAccounts()){
                PhoneAccount account=manager.getPhoneAccount(handle);if(account!=null&&account.isEnabled()&&account.supportsUriScheme("tel")){
                    accounts.add(handle);CharSequence label=account.getLabel();accountLabels.add(label==null?"Calling account "+accounts.size():label.toString());}}
            if(accounts.isEmpty()){show("Call","No enabled calling account or SIM is available. Insert/enable a SIM or configure a phone account in Android.",DIAL);return;}
            PhoneAccountHandle preferred=manager.getDefaultOutgoingPhoneAccount("tel");
            if(accounts.size()>1&&(preferred==null||!accounts.contains(preferred))){selected=0;page=ACCOUNTS;return;}
            place(number,preferred!=null&&accounts.contains(preferred)?preferred:accounts.get(0));
        }catch(SecurityException ex){show("Call","Android denied access to calling accounts. Check phone permissions.",DIAL);}
        catch(RuntimeException ex){show("Call","Calling accounts are unavailable.",DIAL);}
    }
    private void place(String number,PhoneAccountHandle account){
        // This method is reached solely by an explicit CALL/LSK event, never by
        // open(), lifecycle, role completion, or permission completion.
        if(!isDefault()||!has(Manifest.permission.CALL_PHONE)||!has(Manifest.permission.READ_PHONE_STATE)){
            show("Call","Phone role or permission changed. Press Call again after allowing access.",DIAL);return;}
        try{Bundle extras=new Bundle();extras.putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE,account);
            TelecomManager manager=telecom();if(manager==null)throw new IllegalStateException();
            manager.placeCall(Uri.fromParts("tel",number,null),extras);dial.set(number);page=DIAL;
        }catch(SecurityException ex){show("Call","Android refused this call. Phone role, permission or emergency routing may restrict it.",DIAL);}
        catch(RuntimeException ex){show("Call","The call could not be started. Check SIM and network availability.",DIAL);}
    }
    @Override public void permissionResult(int requestCode,String[] permissions,int[] grants){
        if(requestCode!=REQUEST_PERMISSIONS)return;
        if(page==SPEED){speed.refresh();if(active)observe();ui.invalidate();return;}
        boolean denied=grants.length==0;for(int grant:grants)if(grant!=PackageManager.PERMISSION_GRANTED)denied=true;
        if(denied&&page==CONTACTS){contactSearch.cancel();restoredRowId=-1;clearContactRows();}
        if(denied){show("Phone","Permission was not granted. You can enable it in Android app permissions. No call or contact change was made.",page);return;}
        if(active&&(isContactPage()||restoreContact>=0))loadContacts();if(page==RECENTS||page==RECENT)loadRecents();
        if(active)observe();ui.invalidate();
    }
    @Override public void activityResult(int requestCode,int result,Intent intent){
        if(requestCode!=REQUEST_DIALER)return;
        show("Phone",isDefault()?"Default phone enabled. Press Call to place your call. Enable call notification access for incoming calls when the app is closed.":
                "Default phone was not changed. Sony contacts and number entry remain available.",DIAL);
        if(isDefault()&&Build.VERSION.SDK_INT>=33)request(Manifest.permission.POST_NOTIFICATIONS);
    }
    private void observe(){data.observe(has(Manifest.permission.READ_CONTACTS),has(Manifest.permission.READ_CALL_LOG));}
    @Override public void resume(){if(destroyed||active)return;active=true;hadCalls=SonyInCallService.hasCalls();SonyInCallService.listen(callListener);observe();
        if(page==SPEED)speed.refresh();else if(isContactPage()||restoreContact>=0)loadContacts();else if(page==RECENTS)loadRecents();main.post(tick);ui.invalidate();}
    @Override public void pause(){clearSearch();contactsOpened=-1;speed.pause();if(!active)return;
        if(page==CONTACTS){contactsVersion++;loading=false;}
        active=false;SonyInCallService.unlisten(callListener);data.stopObserving();main.removeCallbacks(tick);main.removeCallbacks(refresh);}
    @Override public void destroy(){pause();destroyed=true;data.close();}
    @Override public Bundle save(){Bundle state=new Bundle();state.putInt("page",page==CONTACT_MORE||page==CONTACT_OPTIONS||page==DEFAULT_NUMBER?CONTACTS:page);state.putBundle("dial",dial.save());state.putBundle("editor",editor.save());
        if(page==SPEED){state.putInt("speedDigit",speed.digit());state.putBoolean("speedFromContacts",speedFromContacts);return state;}
        if(state.getInt("page")==CONTACTS){
            state.putInt("pendingSearch",contactSearch.pending());
            state.putLong("selectedRowId",selectedRowId());
        }
        state.putString("editName",editName);state.putString("editNumber",editNumber);
        boolean editing=page==EDIT_NAME||page==EDIT_NUMBER;
        // A new-contact draft must not inherit the previously viewed contact ID.
        state.putLong("contact",restoreContact>=0?restoreContact:editing?(editContact==null?-1:editContact.id):(contact==null?-1:contact.id));
        state.putLong("phoneData",restoreContact>=0?restorePhone:editPhone==null?-1:editPhone.dataId);
        state.putBoolean("operationPending",writing);state.putInt("contactSelected",contactSelected);state.putInt("recentSelected",recentSelected);state.putInt("filter",filter);return state;}
    @Override public void restore(Bundle state){if(state==null)return;dial.restore(state.getBundle("dial"));editor.restore(state.getBundle("editor"));
        editName=state.getString("editName","");editNumber=state.getString("editNumber","");restoreContact=state.getLong("contact",-1);
        contactSelected=Math.max(0,state.getInt("contactSelected"));recentSelected=Math.max(0,state.getInt("recentSelected"));filter=Math.max(0,Math.min(3,state.getInt("filter")));
        int saved=state.getInt("page",DIAL);
        if(saved==SPEED){page=SPEED;speedFromContacts=state.getBoolean("speedFromContacts");speed.open(state.getInt("speedDigit",1));ui.invalidate();return;}
        page=saved==CONTACTS||saved==CONTACT||saved==RECENTS||saved==EDIT_NAME||saved==EDIT_NUMBER?saved:DIAL;
        if(page==CONTACTS){
            clearSearch();contacts.clear();contact=null;
            contactSearch.defer(state.getInt("pendingSearch",0));
            restoredRowId=state.getLong("selectedRowId",-1);
            if(restoredRowId>=0)contactSelected=0;
        }
        if(page==EDIT_NAME)editor.sentenceCase=true;
        // Restore IDs through the same versioned query used for normal refresh;
        // regranting READ_CONTACTS must resolve the original data row before Save.
        restorePhone=state.getLong("phoneData",-1);restoreEdit=page==EDIT_NAME||page==EDIT_NUMBER;
        if(page==CONTACTS?active:restoreContact>=0)loadContacts();if(page==RECENTS)loadRecents();
        if(state.getBoolean("operationPending")){editContact=null;editPhone=null;show("Contacts","A contact change was submitted before this screen restarted. Check Contacts before making another change.",CONTACTS);loadContacts();}
        ui.invalidate();
    }
    /** Standalone call-activity touch support in native LCD coordinates. */
    public void touch(float x,float y){
        if(y>=290){key(x<80?LSK:x>=160?RSK:SELECT,0,0);return;}
        if(SonyInCallService.hasCalls()&&page!=CALL_OPTIONS&&page!=NOTICE)return;
        if(page==CONTACT_MORE){
            int count=contactActions().size(),top=101+31*Math.max(0,6-count);
            if(x>=29&&y>=top&&y<top+31*count){selected=(int)((y-top)/31);key(SELECT,0,0);}
            return;
        }
        if(page==CONTACT_OPTIONS){if(y>=64&&y<95)key(SELECT,0,0);return;}
        if(page==DEFAULT_NUMBER){
            if(y<64||y>=64+7*31)return;
            int item=Math.max(0,selected-6)+(int)((y-64)/31);
            if(item<numberCount()){selected=item;key(SELECT,0,0);}
            return;
        }
        if(y<63)return;int row=(int)((y-63)/32),index;
        switch(page){
            case CONTACTS:
                for(int i=Math.max(0,contactSelected-5);i<=contacts.size();i++){
                    int top=PhoneLogic.contactTop(i,contactSelected),end=top+(i==contactSelected?58:32);
                    if(end>290)break;
                    if(y>=top&&y<end){contactSelected=i;key(SELECT,0,0);break;}
                }
                break;
            case RECENTS:index=Math.max(0,recentSelected-6)+row;if(index<recents.size()){recentSelected=index;key(SELECT,0,0);}break;
            case CONTACT:case EDIT_PICK:if(y<64||y>=64+7*31)return;index=Math.max(0,selected-6)+(int)((y-64)/31);if(index<numberCount()+(page==EDIT_PICK?1:2)){selected=index;key(SELECT,0,0);}break;
            case OPTIONS:case CALL_OPTIONS:index=Math.max(0,selected-6)+row;if(index<(page==OPTIONS?optionLabels().size():callOptions().size())){selected=index;key(SELECT,0,0);}break;
            case ACCOUNTS:index=Math.max(0,selected-6)+row;if(index<accounts.size()){selected=index;ui.invalidate();}break;
            default:break;
        }
    }
}
