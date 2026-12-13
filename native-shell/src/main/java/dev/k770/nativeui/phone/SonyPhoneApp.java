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
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Native Sony phonebook, history, dial input and real Telecom call controls. */
public final class SonyPhoneApp implements SonyApp {
    public static final int REQUEST_PERMISSIONS=7701,REQUEST_DIALER=7702;
    private static final int DIAL=0,CONTACTS=1,CONTACT=2,RECENTS=3,OPTIONS=5,
            EDIT_NAME=6,EDIT_NUMBER=7,DELETE=8,NOTICE=9,ACCOUNTS=10,USSD=11,EMERGENCY=12,EDIT_PICK=13,CONTACT_MORE=14,DEFAULT_NUMBER=15;
    private final SonyUi ui;
    private static final int SPEED=16,CONTACT_OPTIONS=17;
    private static final int CARD=18,GROUPS=19,FIND=20,VIDEO=21,COMMAND=22,ACCEPT=23,VCARD=24,MESSAGE_KIND=25;
    private final VCardPanel exchange;
    private final BookOptions bookOptions;
    private boolean sharingMine;
    private boolean importingCard;
    private final AcceptPanel accepted;
    public boolean screening(boolean refresh){
        if(refresh)accepted.refresh();
        return accepted.screening();
    }
    public boolean voiceEmpty(){return commands.emptyForMenu();}
    private final CommandPanel commands;
    private final VideoPanel video;
    private final ContactPanel card;
    private final ContactGroups groups;
    private final ContactPanel.Source book;
    private final boolean injectedBook;
    private final ContactFinder finder;
    private long currentNumber=-1;
    private boolean fromGroup;
    private boolean speedFromContacts;
    private final SpeedDial speed;
    /** Standby prefill only. Never resolves providers, requests permissions or starts a call. */
    public static String speedNumber(Context context,int digit){return SpeedDial.number(context,digit);}
    private final PhoneData data;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final SonyEditor dial=new SonyEditor("",true),editor=new SonyEditor();
    private final Map<String,String> labels=new HashMap<>();
    private final List<PhoneData.Contact> contacts=new ArrayList<>();
    private final CallHistory history;
    private boolean returnToHistory;
    public boolean emptyCallList(){return page==RECENTS&&!inCall.visible()&&history.emptyPopup();}
    private final List<PhoneAccountHandle> accounts=new ArrayList<>();
    private final List<String> accountLabels=new ArrayList<>();
    private int page=DIAL,selected,contactSelected,optionsFrom=DIAL,noticeFrom=DIAL,scroll;
    private int contactsVersion;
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
    private boolean active,destroyed,loading,writing;
    private final InCallPanel inCall;
    private final UssdPanel ussd;
    private String notice="",noticeTitle="Phone",editName="",editNumber="",pendingNumber="";
    private PhoneData.Contact contact,editContact;
    private PhoneData.Number editPhone;
    private Call accountCall;
    private final SonyInCallService.Listener callListener=this::callsChanged;
    void callsChanged(){
        boolean wasLive=inCall.live();
        inCall.refresh();
        commands.checkCall();
        if(inCall.visible()&&(!wasLive||!inCall.live()||page==ACCOUNTS&&
                (accountCall==null||accountCall!=SonyInCallService.primary()||accountCall.getState()!=Call.STATE_SELECT_PHONE_ACCOUNT))){
            clearPanels();history.pause();returnToHistory=false;ussd.reset();accountCall=null;page=DIAL;selected=0;
        }
        ui.invalidate();
    }
    boolean ringerKey(int key,int repeat){return inCall.ringerKey(key,repeat);}
    public boolean voiceShortcut(){return !inCall.live()&&commands.shortcutEnabled();}
    public void interruptForeground(){bookOptions.interrupt();exchange.interrupt();if(page==ACCEPT)accepted.interrupt();if(page==VIDEO)video.interrupt();commands.interrupt();}
    private boolean callSurface(){
        return inCall.visible()&&!(page==ACCOUNTS&&accountCall!=null);
    }
    private final Runnable refresh=this::refreshVisible;
    private void refreshVisible(){
        if(!active)return;
        if(page==SPEED)speed.refresh();
        else if(isContactPage())loadContacts();
        else if(page==RECENTS)history.refresh();
    }

    public SonyPhoneApp(SonyUi ui){this(ui,null);}
    SonyPhoneApp(SonyUi ui,CallHistory.Source source){this(ui,source,new VoiceCall.Telecom(ui.activity),null);}
    SonyPhoneApp(SonyUi ui,CallHistory.Source source,VoiceCall.Source calls,UssdPanel.Network network){
        this(ui,source,calls,network,null);
    }
    SonyPhoneApp(SonyUi ui,CallHistory.Source source,VoiceCall.Source calls,UssdPanel.Network network,ContactPanel.Source injected){
        this(ui,source,calls,network,injected,new VideoPanel(ui,new VideoPanel.Android(ui.activity),null));
    }
    SonyPhoneApp(SonyUi ui,CallHistory.Source source,VoiceCall.Source calls,UssdPanel.Network network,ContactPanel.Source injected,VideoPanel video){
        this(ui,source,calls,network,injected,video,new CommandStore(ui.activity),new CommandMic(ui.activity),
                new CommandPanel.Access(ui.activity),null);
    }
    SonyPhoneApp(SonyUi ui,CallHistory.Source source,VoiceCall.Source calls,UssdPanel.Network network,
            ContactPanel.Source injected,VideoPanel video,CommandStore store,CommandMic recorder,
            CommandPanel.Access access,dev.k770.nativeui.messages.MmsRecipientPicker.Source contactsSource){
        this(ui,source,calls,network,injected,video,store,recorder,access,contactsSource,
                new AcceptPanel(ui,new AcceptStore(ui.activity),new AcceptPanel.Access(ui.activity),null));
    }
    SonyPhoneApp(SonyUi ui,CallHistory.Source source,VoiceCall.Source calls,UssdPanel.Network network,
            ContactPanel.Source injected,VideoPanel video,CommandStore store,CommandMic recorder,
            CommandPanel.Access access,dev.k770.nativeui.messages.MmsRecipientPicker.Source contactsSource,AcceptPanel accepted){
        this.ui=ui;
        this.accepted=accepted;
        this.video=video;
        inCall=new InCallPanel(ui,calls,this::selectCallAccount);
        commands=new CommandPanel(ui,new CommandPanel.Host(){
            public void dial(String value){open("Dial",new Bundle());dial.set(value);ui.invalidate();}
            public void exit(){ui.exit();}
            public boolean current(VoiceCall expected){return inCall.current(expected);}
            public void respond(VoiceCall expected,boolean answer){inCall.respond(expected,answer);}
            public void refreshCard(){if(page==CARD)card.refreshVoice();}
        },store,recorder,access,contactsSource);
        UssdPanel.Host host=new UssdPanel.Host(){
            public boolean permissions(){
                return network!=null||request(Manifest.permission.CALL_PHONE,Manifest.permission.READ_PHONE_STATE);
            }
            public void close(){page=DIAL;ui.invalidate();}
        };
        ussd=network==null?new UssdPanel(ui,host):new UssdPanel(ui,host,network,60000);
        dial.maximum=128;data=new PhoneData(ui.activity.getContentResolver(),()->{
        main.removeCallbacks(refresh);main.postDelayed(refresh,250);
    });speed=new SpeedDial(ui,data,this::preferred,()->request(Manifest.permission.READ_CONTACTS),this::t);
        injectedBook=injected!=null;
        book=injected!=null?injected:new ContactPanel.Source(){
            final ContactCardStore store=new ContactCardStore(ui.activity.getContentResolver());
            public void contacts(PhoneData.Result<List<PhoneData.Contact>> result){data.contacts(bookOptions.lastName(),result);}
            public void load(PhoneData.Contact who,PhoneData.Result<ContactCard> result){
                data.submit(()->{
                    try{return store.load(who);}
                    catch(ContactCardStore.Limited readOnly){return null;}
                },result);
            }
            public void media(PhoneData.Contact who,PhoneData.Result<ContactMedia> result){
                data.submit(()->ContactMedia.read(ui.activity.getContentResolver(),who),result);
            }
            public void save(ContactCard snapshot,PhoneData.Result<Boolean> result){
                data.submit(()->{store.save(snapshot);return true;},result);
            }
            public boolean androidEdit(PhoneData.Contact who){return ContactMedia.edit(ui.activity,who);}
        };
        card=new ContactPanel(ui,new ContactPanel.Host(){
            public boolean readable(){return has(Manifest.permission.READ_CONTACTS);}
            public boolean writable(){return request(Manifest.permission.READ_CONTACTS,Manifest.permission.WRITE_CONTACTS);}
            public void saveMine(ContactCard draft,PhoneData.Result<Boolean> result){bookOptions.saveMine(draft,result);}
            public void done(boolean saved){closeCard(saved);}
            public void send(PhoneData.Contact who){
                contact=who;card.close();closeGroups();startSend();
            }
            public void voice(String value){commands.card(value);}
            public boolean recorded(String value){return commands.recorded(value);}
            public void dial(String value,boolean call){
                String target=PhoneLogic.dialable(value);
                if(!PhoneLogic.hasNumber(target)||PhoneLogic.serviceCode(target)){
                    show("Contacts","Choose a regular telephone number.",CARD);return;
                }
                clearPanels();dial.set(target);page=DIAL;if(call)beginCall(target);
            }
        },book);
        exchange=new VCardPanel(ui,data,book,new VCardPanel.Host(){
            public void finish(boolean files){
                if(sharingMine){sharingMine=false;page=CONTACT_OPTIONS;ui.invalidate();return;}
                page=CONTACTS;
                if(files)ui.open("FileManager",new Bundle());
                else if(active)loadContacts();
                ui.invalidate();
            }
            public void draft(ContactCard mine){sharingMine=false;draftContact(mine);}
            public void edit(ContactCard draft){
                importingCard=true;page=CARD;card.imported(draft);
            }
        });
        BookOptions.Radio radio=book.radio();
        bookOptions=new BookOptions(ui,data,book,new BookOptions.Host(){
            public void contacts(){page=CONTACTS;loadContacts();ui.invalidate();}
            public void launch(String action){launchOption(action);}
            public void edit(ContactCard draft,boolean personal){
                page=CARD;if(personal)card.personal(draft);else card.imported(draft);
            }
            public void send(ContactCard mine){sharingMine=true;page=VCARD;exchange.sendMine(mine);}
            public void dial(String number){page=DIAL;dial.set(number);ui.invalidate();}
            public boolean allowed(String permission,boolean ask){return ask?request(permission):has(permission);}
        },radio!=null?radio:BookOptions.android(ui.activity));
        groups=new ContactGroups(ui,item->{contact=item;fromGroup=true;startCard(item,false);},
                ()->{closeGroups();page=CONTACT_OPTIONS;});
        finder=new ContactFinder(ui,data,item->{
            contactSelected=PhoneLogic.contactRow(item.id,contacts.size(),i->contacts.get(i).id);
            currentNumber=-1;closeFinder();page=CONTACTS;
        },()->{closeFinder();page=CONTACT_OPTIONS;});
        history=new CallHistory(ui,source!=null?source:new CallHistory.Source(){
            public boolean allowed(){return has(Manifest.permission.READ_CALL_LOG);}
            public void request(){SonyPhoneApp.this.request(Manifest.permission.READ_CALL_LOG);}
            public void query(int type,PhoneData.Result<List<PhoneData.Recent>> done){data.recents(type,done);}
        },new CallHistory.Actions(){
            public void call(String number){beginCall(number);}
            public void edit(String number){returnToHistory=true;dial.set(number);page=DIAL;}
            public void saveNumber(String number){returnToHistory=true;startEdit(null,null);editNumber=number;}
        });
    }
    private void closeGroups(){groups.close();fromGroup=false;}
    private void closeFinder(){finder.close();}
    private void clearPanels(){bookOptions.close();sharingMine=importingCard=false;exchange.close();accepted.close();commands.close();video.close();card.close();closeGroups();closeFinder();}
    private void closeCard(boolean saved){
        card.close();
        if(bookOptions.editorClosed(saved)){page=CONTACT_OPTIONS;return;}
        if(importingCard){importingCard=false;page=VCARD;exchange.editorClosed(saved);return;}
        if(fromGroup&&!saved){fromGroup=false;page=GROUPS;}
        else{closeGroups();page=CONTACTS;}
        if(active)loadContacts();
        if(saved)show("Contacts",t("Contact saved"),CONTACTS);
        ui.invalidate();
    }
    private void startCard(PhoneData.Contact item,boolean edit){
        if(item!=null&&!has(Manifest.permission.READ_CONTACTS)){clearContactRows();return;}
        restoreContact=restorePhone=-1;restoreEdit=false;
        contactsVersion++;loading=false;page=CARD;
        int index=item==null?-1:shownNumber(item);
        commands.preload();
        card.open(item,edit,index<0?-1:item.numbers.get(index).dataId);
    }
    private int shownNumber(PhoneData.Contact item){
        if(currentNumber>=0)for(int i=0;i<item.numbers.size();i++)if(item.numbers.get(i).dataId==currentNumber)return i;
        return preferred(item);
    }
    private void openOptions(){
        contactsVersion++;loading=false;page=CONTACT_OPTIONS;bookOptions.open(0);
    }
    private void launchOption(String action){
        if("Speed dial".equals(action)){page=SPEED;speedFromContacts=true;speed.open(1);}
        else if("Import vCard".equals(action)){contactsVersion++;loading=false;page=VCARD;exchange.pick();}
        else if(request(Manifest.permission.READ_CONTACTS)){
            if("Groups".equals(action)){page=GROUPS;groups.open(contacts);}
            else{page=FIND;finder.open(active?java.util.Collections.emptyList():contacts);}
            if(active)loadContacts();
        }
        ui.invalidate();
    }
    @Override public boolean writingKeys(){return !callSurface()&&(page==CARD&&card.writingKeys()||page==GROUPS&&groups.writingKeys());}
    @Override public boolean drawsOverStatus(){return callSurface()&&!commands.onCall();}
    @Override public String appId(){return "phone";}
    @Override public boolean needsContinuousRedraw(){
        // Empty call history sits over the animated standby wallpaper.
        return emptyCallList()||callSurface()||commands.visible()||page==USSD;
    }
    @Override public boolean open(String id,Bundle args){
        if("Calls".equals(id)||"CallList".equals(id)){
            contactsVersion++;loading=false;restoreContact=restorePhone=-1;contact=null;
            page=RECENTS;selected=0;
            history.open(args!=null&&args.getBoolean("missed"));
            if(active)history.refresh();
        }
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
        else if("Dial".equals(id)){
            page=DIAL;
            String value=args==null?"":args.getString("number","");
            String clean=PhoneLogic.dialable(value);
            dial.set(PhoneLogic.serviceCode(clean)&&!clean.equals(value)?"":clean);
        }
        else if("AllowedCallers_Id".equals(id)){
            contactsVersion++;loading=false;restoreContact=restorePhone=-1;
            clearSearch();contactSearch.cancel();page=ACCEPT;
        }
        else if("VoiceControl_VoiceDial_Id".equals(id)||"VoiceControl_AnswerCalls_Id".equals(id)
                ||"VoiceControl_MagicWord_Id".equals(id)||"VoiceControl_EraseAll_Id".equals(id)
                ||"VoiceShortcut".equals(id)){
            contactsVersion++;loading=false;restoreContact=restorePhone=-1;
            clearSearch();contactSearch.cancel();page=COMMAND;
        }
        else if("MultimediaTelephony".equals(id)){
            contactsVersion++;loading=false;restoreContact=restorePhone=-1;
            clearSearch();contactSearch.cancel();page=VIDEO;
        }
        else if("ImportVCard".equals(id)){
            contactsVersion++;loading=false;restoreContact=restorePhone=-1;
            clearSearch();contactSearch.cancel();page=VCARD;
        }
        else if("SpeedDial".equals(id)){page=SPEED;speedFromContacts=false;speed.open(1);}
        else return false;
        clearPanels();currentNumber=-1;ussd.reset();
        if(page==CONTACTS&&bookOptions.simDefault()&&(args==null||args.getInt("initialDigit",0)==0)
                &&has(Manifest.permission.READ_CONTACTS)){
            contactsVersion++;loading=false;page=CONTACT_OPTIONS;bookOptions.defaultSim();
        }
        if(page==VCARD)exchange.fromFile(args==null?null:args.getParcelable("uri"));
        if(page==ACCEPT)accepted.open();
        if(page==VIDEO)video.open();
        if(page==COMMAND&&!inCall.live())commands.open(id);
        if(!inCall.live())inCall.reset();
        returnToHistory=false;
        if(page!=RECENTS)history.pause();
        ui.invalidate();return true;
    }
    private String t(String text){String found=labels.get(text);if(found!=null)return found;
        try{found=ui.text(text);}catch(IOException ex){found=text;}
        labels.put(text,found);return found;
    }
    private int color()throws IOException{return ui.artwork.color("Text");}
    @Override public void draw(Canvas c)throws IOException{
        if(commands.onCall())commands.checkCall();
        if(commands.visible()&&(!callSurface()||commands.onCall())){commands.draw(c);return;}
        if(callSurface()){inCall.draw(c);return;}
        switch(page){
            case ACCEPT:accepted.draw(c);break;
            case VIDEO:video.draw(c);break;
            case SPEED:speed.draw(c);break;
            case DIAL:drawDial(c);break;
            case CONTACTS:drawContacts(c);break;
            case CARD:card.draw(c);break;
            case VCARD:exchange.draw(c);break;
            case MESSAGE_KIND:ui.list(c,t("Send message"),Arrays.asList(t("Text message"),t("Picture message")),selected,t("Select"),t("Back"));break;
            case GROUPS:groups.draw(c);break;
            case FIND:finder.draw(c);break;
            case CONTACT_OPTIONS:bookOptions.draw(c);break;
            case CONTACT_MORE:
                drawContacts(c);c.drawColor(0x60ffffff);
                ui.contactMore(c,contactActions(),selected,t("Select"),numberCount()==0?2:20,
                        numberCount()>0&&VideoDialer.number(contact.numbers.get(shownNumber(contact)).value).isEmpty()?2:0);
                break;
            case DEFAULT_NUMBER:case CONTACT:case EDIT_PICK:drawNumbers(c);break;
            case RECENTS:history.draw(c);break;
            case OPTIONS:ui.list(c,t("More"),optionLabels(),selected,t("Select"),t("Back"));break;
            case EDIT_NAME:ui.smallEditor(c,t("Edit"),t("Name:"),editor,t("Next"),t("Cancel"),60214);break;
            case EDIT_NUMBER:ui.editor(c,t("Number"),editor,t("Save"),t("Back"));break;
            case DELETE:ui.message(c,t("Delete contact?"),(contact==null?"":contact.name)+"\nThis removes the whole contact and all its numbers. Synced account changes may reach other devices.",scroll,t("Delete"),t("Cancel"));break;
            case NOTICE:ui.message(c,t(noticeTitle),notice,scroll,t("OK"),t("Back"));break;
            case ACCOUNTS:ui.list(c,"Calling account",accountLabels,selected,t("Call"),t("Cancel"));break;
            case USSD:ussd.draw(c);break;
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
                PhoneData.Number number=row.numbers.get(shownNumber(row));
                if(row.numbers.size()>1){
                    ui.text(c,"<",4,y+49,18,ink);ui.text(c,">",215,y+49,18,ink);
                    c.clipRect(18,y,212,y+height);
                }
                c.drawBitmap(ui.artwork.icon(number.icon()),19,y+31,null);
                int right=row.numbers.size()>1?212:231;
                c.clipRect(47,y+28,right,y+height);
                int pan=ui.contactPan(i,number.value,22,right-47);
                ui.text(c,number.value,47-pan,y+49,22,ink);
            }
            c.restoreToCount(clip);y+=height;
        }
        c.restoreToCount(layer);
        int divider=y+PhoneLogic.dividerOffset(age);
        if(age>=47&&divider<290){int clip=c.save();c.clipRect(57,divider,175,divider+1);c.drawColor(color());c.restoreToCount(clip);}
        boolean callable=canOpenMore()&&!contacts.get(contactSelected-1).numbers.isEmpty();
        ui.softkeys(c,contactSelected==0?t("Add"):callable?t("Call"):t("Open"),contactSelected==0?t("Options"):canOpenMore()?t("More"):t("Back"));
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
    @Override public boolean key(int key,int unicode,int repeat){
        if(key==MENU)key=LSK;
        if((key==LSK||key==RSK||key==SELECT||key==CALL||key==END||key==BACK)&&repeat>0)return true;
        if(callSurface()){
            if(commands.onCall()){
                if(!commands.checkCall())return true;
                if(key!=END&&key!=CALL){commands.key(key,unicode,repeat);return true;}
                commands.close();
            }
            if(key==CLEAR&&repeat==0&&inCall.forCommand()!=null){
                commands.incoming(inCall.forCommand());return true;
            }
            inCall.key(key,unicode,repeat);return true;
        }
        if(page==USSD){ussd.key(key,unicode,repeat);return true;}
        if(page==CONTACTS&&repeat==0){
            clearSearch();contactsOpened=-1;
            // A deliberate new key supersedes the shortcut. Held-key repeats do not.
            contactSearch.cancel();restoredRowId=-1;
        }
        if(key==END){if(inCall.live())inCall.key(key,unicode,repeat);else{clearPanels();ui.exit();}return true;}
        if(writing)return true;
        if(commands.visible()){
            if(page==CARD&&(card.existing()||bookOptions.simEditor())&&!has(Manifest.permission.READ_CONTACTS)){
                clearPanels();page=CONTACTS;clearContactRows();
            }else commands.key(key,unicode,repeat);
            return true;
        }
        if(page==CONTACT_OPTIONS){bookOptions.key(key,unicode,repeat);return true;}
        if(page==VCARD){exchange.key(key,repeat);return true;}
        if(page==MESSAGE_KIND){
            if(!has(Manifest.permission.READ_CONTACTS)){contact=null;page=CONTACTS;clearContactRows();}
            else if(key==BACK||key==RSK||key==LEFT){selected=2;page=CONTACT_MORE;}
            else if(key==UP||key==DOWN)selected=1-selected;
            else if(key==LSK||key==SELECT){
                String number=PhoneLogic.historyNumber(contact.numbers.get(shownNumber(contact)).value);
                Bundle args=new Bundle();page=CONTACTS;
                if(selected==0){args.putString(MessagesContract.ADDRESS,number);ui.open("Msg_WriteNew",args);}
                else{args.putString("recipient",number);ui.open("MmsCompose",args);}
            }
            ui.invalidate();return true;
        }
        if(page==CONTACT_MORE&&key==RIGHT&&repeat==0){
            String action=actions().get(selected);
            if(action.equals("Send message")||action.equals("Send contact"))activate(SELECT);
            ui.invalidate();return true;
        }
        if(page==COMMAND){if(key==BACK)ui.exit();return true;}
        if(page==ACCEPT){accepted.key(key,unicode,repeat);return true;}
        if(page==VIDEO){video.key(key,unicode,repeat);return true;}
        if(page==RECENTS){history.key(key);return true;}
        if(page==CARD||page==GROUPS||page==FIND){
            if((page!=CARD||card.existing()||bookOptions.simEditor())&&!has(Manifest.permission.READ_CONTACTS)){
                clearPanels();page=CONTACTS;clearContactRows();
            }else if(page==CARD)card.key(key,unicode,repeat);
            else if(page==GROUPS)groups.key(key,unicode,repeat);
            else finder.key(key,unicode,repeat);
            ui.invalidate();return true;
        }
        if(page==CONTACTS&&(key==LEFT||key==RIGHT)&&canOpenMore()){
            PhoneData.Contact item=contacts.get(contactSelected-1);
            if(!item.numbers.isEmpty())currentNumber=item.numbers.get(cycle(shownNumber(item),key==LEFT?-1:1,item.numbers.size())).dataId;
            ui.invalidate();return true;
        }
        if(page==SPEED){
            if(speedFromContacts&&speed.exitsGrid(key)){page=CONTACTS;loadContacts();}
            else speed.key(key,unicode,repeat);
            ui.invalidate();return true;
        }
        if(page==CONTACTS&&key==RSK&&contactSelected==0){
            openOptions();return true;
        }
        if(page==CONTACTS&&key==RSK&&canOpenMore()){
            contact=contacts.get(contactSelected-1);selected=0;page=CONTACT_MORE;ui.invalidate();return true;
        }
        if(key==BACK||key==RSK){back(key);ui.invalidate();return true;}
        if((page==EDIT_NAME||page==EDIT_NUMBER)&&(key==UP||key==DOWN)){editor.key(key,unicode,repeat);ui.invalidate();return true;}
        if(key==UP||key==DOWN){int delta=key==UP?-1:1;
            if(page==CONTACTS){currentNumber=-1;contactSelected=cycle(contactSelected,delta,contacts.size()+1);}
            else if(page==CONTACT)selected=cycle(selected,delta,numberCount()+2);
            else if(page==CONTACT_MORE)selected=cycle(selected,delta,contactActions().size());
            else if(page==DEFAULT_NUMBER)selected=cycle(selected,delta,numberCount());
            else if(page==EDIT_PICK)selected=cycle(selected,delta,numberCount()+1);
            else if(page==OPTIONS)selected=cycle(selected,delta,optionLabels().size());
            else if(page==ACCOUNTS)selected=cycle(selected,delta,accounts.size());
            else scroll=Math.max(0,scroll+delta);
            ui.invalidate();return true;
        }
        if(page==EDIT_NAME||page==EDIT_NUMBER){
            if(key==LSK||key==SELECT){if(page==EDIT_NAME){editName=editor.text;editor.set(editNumber);editor.numeric=true;editor.maximum=128;page=EDIT_NUMBER;}
                else saveContact();}
            else editor.key(key,unicode,repeat);ui.invalidate();return true;
        }
        if(key==LSK||key==SELECT||key==CALL){activate(key);ui.invalidate();return true;}
        if(page==DIAL){
            if(repeat>0&&unicode>0&&(PhoneLogic.serviceCode(dial.text)||unicode=='*'||unicode=='#'))return true;
            if(repeat>0&&unicode=='0'&&dial.cursor==dial.text.length()&&dial.text.endsWith("0")){
                if(repeat==1)dial.set(dial.text.substring(0,dial.text.length()-1)+"+");
            }else dial.key(key,unicode,repeat);
            ui.invalidate();return true;
        }
        if(page==CONTACTS&&unicode>=32){
            if(repeat==0){
                if(loading&&contacts.isEmpty())contactSearch.defer(unicode);
                else{currentNumber=-1;searchContacts(unicode);}
            }
            ui.invalidate();return true;
        }
        return key!=0||unicode>=32;
    }
    private static int cycle(int value,int delta,int count){return count<=0?0:(value+delta+count)%count;}
    private void activate(int key){switch(page){
        case DIAL:if((key==CALL||key==LSK)&&!dial.text.isEmpty())beginCall(dial.text);else if(key!=CALL)options(DIAL);else open("Calls",null);break;
        case CONTACTS:
            if(contactSelected==0){if(key!=CALL)startCard(null,true);}
            else if(canOpenMore()&&!loading){
                contact=contacts.get(contactSelected-1);
                if((key==LSK||key==CALL)&&numberCount()>0){
                    String value=contact.numbers.get(shownNumber(contact)).value;
                    String target=PhoneLogic.dialable(value);
                    if(!PhoneLogic.hasNumber(target)||PhoneLogic.serviceCode(target))show("Contacts","Choose a regular telephone number.",CONTACTS);
                    else beginCall(value);
                }else if(key!=CALL)startCard(contact,false);
            }
            break;
        case CONTACT:
            if(contact==null){if(restoreContact<0)page=CONTACTS;break;}
            if(selected<numberCount()){if(key==CALL||key==LSK)beginCall(contact.numbers.get(selected).value);else{dial.set(PhoneLogic.dialable(contact.numbers.get(selected).value));page=DIAL;}}
            else if(selected==numberCount()){if(contact.numbers.isEmpty())startEdit(contact,null);else{page=EDIT_PICK;selected=0;}}else{page=DELETE;scroll=0;}
            break;
        case CONTACT_MORE:
            if(key==CALL||loading||contact==null)break;
            if(!has(Manifest.permission.READ_CONTACTS)){clearContactRows();break;}
            switch(actions().get(selected)){
                case "Open contact":startCard(contact,false);break;
                case "Edit contact":startCard(contact,true);break;
                case "Default number":page=DEFAULT_NUMBER;selected=preferred(contact);break;
                case "Send contact":startSend();break;
                case "Make video call":{
                    String number=VideoDialer.number(contact.numbers.get(shownNumber(contact)).value);
                    if(!number.isEmpty()){page=VIDEO;video.fromDial(number);}
                    break;
                }
                case "Send message":{
                    String number=PhoneLogic.historyNumber(contact.numbers.get(shownNumber(contact)).value);
                    if(number.isEmpty())show("Contacts","Choose a regular telephone number.",CONTACTS);
                    else{page=MESSAGE_KIND;selected=0;}
                    break;
                }
                case "Options":openOptions();break;
                case "Delete contact":selected=numberCount()+1;page=DELETE;scroll=0;break;
            }
            break;
        case DEFAULT_NUMBER:
            if(key==CALL||loading||selected>=numberCount())break;
            if(!has(Manifest.permission.READ_CONTACTS)){page=CONTACTS;request(Manifest.permission.READ_CONTACTS);break;}
            currentNumber=-1;defaults().edit().putLong(defaultKey(contact),contact.numbers.get(selected).dataId).apply();
            page=CONTACTS;break;
        case EDIT_PICK:startEdit(contact,selected<numberCount()?contact.numbers.get(selected):null);break;
        case OPTIONS:activateOption();break;
        case DELETE:if(key==LSK||key==SELECT)deleteContact();break;
        case NOTICE:page=noticeFrom;scroll=0;if(page==RECENTS)history.refresh();break;
        case ACCOUNTS:if((key==CALL||key==LSK||accountCall!=null&&key==SELECT)&&selected<accounts.size()){
            if(accountCall!=null){Call target=accountCall;accountCall=null;page=DIAL;
                if(target.getState()==Call.STATE_SELECT_PHONE_ACCOUNT)try{target.phoneAccountSelected(accounts.get(selected),false);}
                catch(RuntimeException ex){callResult("Unable to select calling account");}
            }else place(pendingNumber,accounts.get(selected));}break;
        case EMERGENCY:if(Build.VERSION.SDK_INT>=29&&(key==LSK||key==SELECT)){
            try{TelecomManager telecom=telecom();String system=telecom==null?null:telecom.getSystemDialerPackage();
                if(system==null||system.equals(ui.activity.getPackageName()))throw new IllegalStateException();
                ui.activity.startActivity(new Intent(Intent.ACTION_DIAL,Uri.fromParts("tel",pendingNumber,null)).setPackage(system));}
            catch(RuntimeException ex){show("Emergency call","Emergency dialer unavailable. Use the Android lock-screen Emergency button.",DIAL);}}
            break;
    }}
    private void back(int key){switch(page){
        case DIAL:if(key==RSK&&!dial.text.isEmpty())dial.key(CLEAR,0,0);
            else if(returnToHistory)backToHistory();else ui.exit();break;
        case CONTACTS:ui.exit();break;
        case CONTACT:case CONTACT_MORE:case DEFAULT_NUMBER:page=CONTACTS;break;
        case EDIT_PICK:page=CONTACT;selected=numberCount();break;
        case OPTIONS:page=optionsFrom;break;
        case EDIT_NAME:if(returnToHistory){backToHistory();break;}page=editContact==null?CONTACTS:CONTACT;if(page==CONTACTS)loadContacts();break;
        case EDIT_NUMBER:editNumber=editor.text;editor.set(editName);editor.numeric=false;editor.maximum=200;page=EDIT_NAME;break;
        case DELETE:page=CONTACTS;loadContacts();break;
        case NOTICE:page=noticeFrom;scroll=0;if(page==RECENTS)history.refresh();break;
        case ACCOUNTS:accountCall=null;page=DIAL;break;
        case EMERGENCY:page=DIAL;break;
    }}
    private boolean canOpenMore(){
        return contactSelected>0&&contactSelected<=contacts.size()
                &&has(Manifest.permission.READ_CONTACTS);
    }
    private List<String> actions(){
        if(numberCount()==0)return Arrays.asList("Edit contact","Send contact","Delete contact","Options");
        List<String> rows=new ArrayList<>(Arrays.asList("Open contact","Make video call","Send message","Edit contact","Send contact"));
        if(numberCount()>1)rows.add("Default number");
        rows.add("Delete contact");rows.add("Options");return rows;
    }
    private List<String> contactActions(){
        List<String> rows=new ArrayList<>();
        for(String action:actions())rows.add(action.equals("Make video call")?VideoCallLabels.text(ui,action):t(action));
        return rows;
    }
    private void startSend(){
        contactsVersion++;loading=false;page=VCARD;
        exchange.send(contact,numberCount()==0?-1:contact.numbers.get(preferred(contact)).dataId);
    }
    private void draftContact(ContactCard mine){
        if(mine==null&&!has(Manifest.permission.READ_CONTACTS)){page=CONTACTS;loadContacts();return;}
        String body=mine==null?PhoneLogic.contactText(contact.name,numberCount()==0?"":contact.numbers.get(preferred(contact)).value):
                PhoneLogic.contactText(mine.name,mine.numbers.isEmpty()?"":mine.numbers.get(0).value);
        if(mine!=null)bookOptions.close();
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
    private void options(int from){optionsFrom=from;page=OPTIONS;selected=0;}
    private List<String> optionLabels(){return Arrays.asList(t("Enter number"),t("Contacts"),t("Calls"),t("New contact"),"Use as phone app","Call notification access",VideoCallLabels.text(ui,"Video call"));}
    private void activateOption(){int action=selected;selected=0;switch(action){
        case 0:page=DIAL;break;
        case 1:open("Phonebook",null);break;
        case 2:open("Calls",null);break;
        case 3:returnToHistory=false;startEdit(null,null);break;
        case 4:page=optionsFrom;requestRole();break;
        case 5:page=optionsFrom;notificationAccess();break;
        case 6:
            String input=dial.text;
            dial.set("");open("MultimediaTelephony",null);video.fromDial(input);
            break;
    }}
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
    private void callResult(String error){if(error!=null){if(inCall.live())inCall.failure(error);else show("Call",error,DIAL);}}
    private void show(String title,String message,int returnPage){noticeTitle=title;notice=message;noticeFrom=returnPage;page=NOTICE;scroll=0;ui.invalidate();}
    private boolean has(String permission){return ui.activity.checkSelfPermission(permission)==PackageManager.PERMISSION_GRANTED;}
    private boolean request(String... permissions){List<String> missing=new ArrayList<>();for(String p:permissions)if(!has(p))missing.add(p);
        if(missing.isEmpty())return true;ui.activity.requestPermissions(missing.toArray(new String[0]),REQUEST_PERMISSIONS);return false;}
    private boolean isContactPage(){return page==GROUPS||page==FIND||page==CONTACTS||page==CONTACT||page==CONTACT_MORE||page==DEFAULT_NUMBER;}
    private void clearContactRows(){
        contactsVersion++;loading=false;contacts.clear();contactSelected=0;
        if(isContactPage()){clearPanels();contact=null;page=CONTACTS;}
    }
    private void acceptContactRows(List<PhoneData.Contact> rows){
        long rowId=selectedRowId();
        contacts.clear();contacts.addAll(rows);
        contactSelected=rowId>=0?PhoneLogic.contactRow(rowId,rows.size(),i->rows.get(i).id):Math.min(contactSelected,contacts.size());
        restoredRowId=-1;
        if(page==GROUPS)groups.refresh(contacts);
        if(page==FIND)finder.refresh(contacts);
        int key=contactSearch.take();
        if(page==CONTACTS&&key!=0)searchContacts(key);
    }
    private void loadContacts(){
        clearSearch();
        if(!has(Manifest.permission.READ_CONTACTS)){
            clearContactRows();
            return;
        }
        final int version=++contactsVersion;loading=true;book.contacts((rows,error)->{
            if(version!=contactsVersion)return;loading=false;
            if(!has(Manifest.permission.READ_CONTACTS)){
                contactSearch.cancel();restoredRowId=-1;clearContactRows();ui.invalidate();return;
            }
            if(error!=null){
                contactSearch.cancel();
                boolean visible=isContactPage()||restoreContact>=0;
                clearContactRows();
                if(visible)show("Contacts",error,restoreEdit?EDIT_NUMBER:CONTACTS);
                return;
            }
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
                    if(found==null||found.numbers.isEmpty()!=(numberCount()==0)||(found.numbers.size()>1)!=(numberCount()>1)){page=CONTACTS;contact=found;}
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
    private void backToHistory(){
        returnToHistory=false;page=RECENTS;dial.set("");editor.set("");editName=editNumber="";
        history.refresh();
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
            writing=false;if(error!=null)show("Contacts",error,EDIT_NUMBER);else if(returnToHistory)backToHistory();else{page=CONTACTS;editContact=null;editPhone=null;loadContacts();}ui.invalidate();});
    }
    private void deleteContact(){
        if(contact==null){page=CONTACTS;return;}
        if(!request(Manifest.permission.READ_CONTACTS,Manifest.permission.WRITE_CONTACTS))return;
        writing=true;data.delete(contact,(ok,error)->{writing=false;if(error!=null)show("Contacts",error,CONTACTS);else{contact=null;page=CONTACTS;loadContacts();}ui.invalidate();});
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
        if(PhoneLogic.serviceCode(number)){
            if(!UssdPanel.valid(input)){show("USSD","Enter a carrier request such as *102#.",page);return;}
            dial.set("");pendingNumber="";page=USSD;ussd.open(input);return;
        }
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
        if(requestCode!=REQUEST_PERMISSIONS||page==USSD||page==VIDEO||page==ACCEPT||page==COMMAND||page==VCARD||inCall.visible())return;
        if(page==SPEED){speed.refresh();if(active)observe();ui.invalidate();return;}
        boolean denied=grants.length==0;for(int grant:grants)if(grant!=PackageManager.PERMISSION_GRANTED)denied=true;
        if(page==RECENTS&&permissions!=null&&Arrays.asList(permissions).contains(Manifest.permission.READ_CALL_LOG)){
            if(denied)history.deny();else if(active){observe();history.refresh();}
            return;
        }
        if(denied&&page==CARD&&(card.existing()||bookOptions.simEditor())&&!has(Manifest.permission.READ_CONTACTS)){clearPanels();page=CONTACTS;}
        if(denied&&page==CONTACTS){contactSearch.cancel();restoredRowId=-1;clearContactRows();}
        if(denied){show("Phone","Permission was not granted. You can enable it in Android app permissions. No call or contact change was made.",page);return;}
        if(active&&(isContactPage()||restoreContact>=0))loadContacts();if(active&&page==RECENTS)history.refresh();
        if(active)observe();ui.invalidate();
    }
    @Override public void activityResult(int requestCode,int result,Intent intent){
        if(page==VCARD){exchange.result(requestCode,result,intent);return;}
        if(requestCode!=REQUEST_DIALER||page==VIDEO||page==ACCEPT||page==COMMAND)return;
        show("Phone",isDefault()?"Default phone enabled. Press Call to place your call. Enable call notification access for incoming calls when the app is closed.":
                "Default phone was not changed. Sony contacts and number entry remain available.",DIAL);
        if(isDefault()&&Build.VERSION.SDK_INT>=33)request(Manifest.permission.POST_NOTIFICATIONS);
    }
    private void observe(){if(!injectedBook)data.observe(has(Manifest.permission.READ_CONTACTS),has(Manifest.permission.READ_CALL_LOG));}
    @Override public void resume(){if(destroyed||active)return;active=true;SonyInCallService.listen(callListener);callsChanged();observe();
        if(page==CONTACT_OPTIONS)bookOptions.checkAccess();
        if(page==VCARD)exchange.resume();
        if(page==MESSAGE_KIND){page=CONTACTS;contact=null;}
        if(page==ACCEPT)accepted.resume();
        if(page==VIDEO)video.resume();
        commands.resume();
        if(page==CARD||page==NOTICE&&noticeFrom==CARD){
            if((card.existing()||bookOptions.simEditor())&&!has(Manifest.permission.READ_CONTACTS)){clearPanels();page=CONTACTS;clearContactRows();}
            else card.resume();
        }
        if(page==SPEED)speed.refresh();else if(isContactPage()||restoreContact>=0)loadContacts();else if(page==RECENTS)history.refresh();ui.invalidate();}
    @Override public void pause(){bookOptions.interrupt();exchange.interrupt();clearSearch();contactsOpened=-1;accepted.pause();commands.pause();video.pause();speed.pause();history.pause();if(!active)return;
        if(page==CONTACTS||page==GROUPS||page==FIND){contactsVersion++;loading=false;}
        active=false;SonyInCallService.unlisten(callListener);data.stopObserving();inCall.pause();main.removeCallbacks(refresh);}
    @Override public void destroy(){pause();destroyed=true;clearPanels();accepted.destroy();commands.destroy();video.destroy();inCall.reset();ussd.reset();data.close();}
    @Override public Bundle save(){Bundle state=new Bundle();
        if(page==VCARD||page==MESSAGE_KIND||page==CONTACT_OPTIONS){state.putInt("page",CONTACTS);return state;}
        if(page==ACCEPT){state.putInt("page",ACCEPT);return state;}
        if(page==COMMAND){state.putInt("page",COMMAND);return state;}
        if(page==VIDEO){state.putInt("page",VIDEO);return state;}
        state.putInt("page",page==CONTACT_MORE||page==DEFAULT_NUMBER?CONTACTS:page);if(!PhoneLogic.serviceCode(dial.text))state.putBundle("dial",dial.save());state.putBundle("editor",editor.save());
        if(page==CARD||page==GROUPS||page==FIND){
            // Do not serialize copied provider fields, pending writes or group membership.
            state.clear();state.putInt("page",CONTACTS);
            state.putLong("selectedRowId",selectedRowId());
            state.putBoolean("operationPending",page==CARD&&card.saving());
            return state;
        }
        if(page==RECENTS&&!writing){
            state.remove("dial");state.remove("editor");
            history.save(state);return state;
        }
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
        state.putBoolean("operationPending",writing);state.putInt("contactSelected",contactSelected);if(returnToHistory)history.save(state);
        state.putBoolean("returnToHistory",returnToHistory);
        return state;}
    @Override public void restore(Bundle state){if(state==null)return;dial.restore(state.getBundle("dial"));editor.restore(state.getBundle("editor"));
        editName=state.getString("editName","");editNumber=state.getString("editNumber","");restoreContact=state.getLong("contact",-1);
        contactSelected=Math.max(0,state.getInt("contactSelected"));returnToHistory=state.getBoolean("returnToHistory");
        if(returnToHistory||state.getInt("page")==RECENTS)history.restore(state);
        int saved=state.getInt("page",DIAL);
        if(saved==ACCEPT){open("AllowedCallers_Id",null);return;}
        if(saved==COMMAND){open("VoiceControl_VoiceDial_Id",null);return;}
        if(saved==VIDEO){open("MultimediaTelephony",null);return;}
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
        if(page==CONTACTS?active:restoreContact>=0)loadContacts();if(active&&page==RECENTS)history.refresh();
        if(state.getBoolean("operationPending")){editContact=null;editPhone=null;show("Contacts","A contact change was submitted before this screen restarted. Check Contacts before making another change.",CONTACTS);loadContacts();}
        ui.invalidate();
    }
    /** Standalone call-activity touch support in native LCD coordinates. */
    public void touch(float x,float y){
        if(y>=290){key(x<80?LSK:x>=160?RSK:SELECT,0,0);return;}
        if(callSurface()){inCall.touch(x,y);return;}
        if(page==USSD)return;
        if(page==RECENTS){history.touch(x,y);return;}
        if(page==CONTACT_MORE){
            int count=contactActions().size(),top=101+31*Math.max(0,6-count);
            if(x>=29&&y>=top&&y<top+31*Math.min(6,count)){selected=Math.max(0,selected-5)+(int)((y-top)/31);key(SELECT,0,0);}
            return;
        }
        if(page==CONTACT_OPTIONS){bookOptions.touch(x,y);return;}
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
            case CONTACT:case EDIT_PICK:if(y<64||y>=64+7*31)return;index=Math.max(0,selected-6)+(int)((y-64)/31);if(index<numberCount()+(page==EDIT_PICK?1:2)){selected=index;key(SELECT,0,0);}break;
            case OPTIONS:index=Math.max(0,selected-6)+row;if(index<optionLabels().size()){selected=index;key(SELECT,0,0);}break;
            case ACCOUNTS:index=Math.max(0,selected-6)+row;if(index<accounts.size()){selected=index;ui.invalidate();}break;
            default:break;
        }
    }
}
