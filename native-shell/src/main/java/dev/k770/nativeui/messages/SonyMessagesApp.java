package dev.k770.nativeui.messages;

import android.content.ContentUris;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.ContentObserver;
import android.graphics.Canvas;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Telephony;
import dev.k770.nativeui.SonyApp;
import dev.k770.nativeui.SonyEditor;
import dev.k770.nativeui.SonyUi;
import dev.k770.nativeui.OriginalSymbolPalette;
import java.io.IOException;
import dev.k770.nativeui.settings.SonyClock;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Native 240x320 message application. The original Messaging menu remains the host's. */
public final class SonyMessagesApp implements SonyApp {
    private enum Page { FOLDER,THREAD,READ,FIND,RESULTS,NUMBERS,NUMBER_ACTIONS,NUMBER,BODY,OPTIONS,CONFIRM,NOTICE,SETUP,TEMPLATES,DETAILS,TEMPLATE_SAVED,VOICEMAIL,SMS_SETTINGS,REPORT_SETTINGS,SERVICE_SETTINGS,VOICE_SETTINGS,ALERT_SETTINGS,SETTING_NUMBER,TYPE_CHOOSER,RECIPIENT_CHOOSER,SEND_REVIEW,NUMBER_MORE,REVIEW_MORE,BODY_MORE,BODY_ADD,BODY_INSERT,BODY_COPY,BODY_MARK,VOICE_COPY,VOICE_SAVED,EXIT_CHOOSER,SYMBOLS,CONTACT_ACCESS,CONTACTS,CONTACT_NUMBERS }
    // Visible equivalents measured in original firmware new-popup.png; aliases are not unique-ID proof.
    private static final int[] TYPE_ICONS={60504,60776,60847,60749};
    private static final String[] BODY_MORE_ROWS={"Add symbol","Add item","To picture msg","Writing options","Copy & paste","Info"};
    // Native choices. The reference shows these More softkeys, but not their open menus.
    private static final String[] NUMBER_MORE_ROWS={"Copy all","Paste","Contacts look-up"};
    private static final String[] REVIEW_MORE_ROWS={"Edit number","Remove recipient","Contacts look-up","Edit message"};
    private final SonyUi ui;
    private final MessageRepository repo;
    private final MessageSettings settings;
    private final MessageTonePanel tones;
    public void stopTonePreview(){tones.stop();}
    public static String alertSummary(SonyUi ui){
        MessageSettings settings=new MessageSettings(ui.activity.getSharedPreferences("sony_messages",0));
        return MessageToneLabels.text(ui,MessageTones.label(settings.choice()));
    }
    private final SonyEditor number=new SonyEditor("",true),body=new SonyEditor();
    // Session-local only. Never read or publish Android clipboard contents.
    private String copied="";
    private int copyIndex,mark=-1,insertRow,addRow;
    private static final String[] ADD_ITEMS={"Picture","Sound effect","Animation","Melody","Templates","Picture (other)"};
    private List<String> insertTemplates=Collections.emptyList();
    private final SonyEditor settingNumber=new SonyEditor("",true);
    private final Handler main=new Handler(Looper.getMainLooper());
    private char separator;
    private final Runnable expireSeparator=this::hideSeparator;
    private void hideSeparator(){separator=0;ui.invalidate();}
    private void clearSeparator(){
        if(separator!=0){main.removeCallbacks(expireSeparator);separator=0;}
    }
    private final Map<String,String> labels=new HashMap<>();
    private final List<MessageRepository.Message> all=new ArrayList<>(),visible=new ArrayList<>();
    private final MessageListView list;
    private final MailFinder finder;
    private boolean readingHit, numberPresented;
    private MailFinder.Snapshot numberSource, drawnMessage;
    private List<String> phoneChoices = Collections.emptyList();
    private int phoneChoice, phoneAction;
    private final MessageReader reader;
    private final TemplatePanel panel;
    private Page panelBack=Page.FOLDER,detailBack=Page.FOLDER;
    private boolean threadRows,marking,showSize;
    private int folderSelection;
    private long anchor=Long.MIN_VALUE;
    private final HashSet<Long> marked=new HashSet<>(),unreadThreads=new HashSet<>();
    private final List<MessageRepository.Message> deletion=new ArrayList<>();
    private MessageRepository.Message reviewed;
    private List<String> insertNames=Collections.emptyList();
    private final List<String> options=new ArrayList<>();
    private Page page=Page.FOLDER,returnPage=Page.FOLDER,noticeReturn=Page.FOLDER;
    private String folder="Msg_Inbox",problem="",notice="",confirm="";
    private int selected,scroll,optionIndex;
    private long threadId=-1,messageId=-1,draftId=-1,pendingMessage=-1,pendingThread=-1;
    private boolean active,destroyed,observing,loading,sending,busy,reloadAgain;
    private int generation,session,voicemailGeneration;
    private String settingTarget="";
    private Page settingParent=Page.SERVICE_SETTINGS;
    private boolean voicemailLoading;
    private int typeSelection;
    private int recipientSelection=1;
    private Page contactOrigin=Page.RECIPIENT_CHOOSER;
    private boolean chooserExits=true;
    private Page chooserReturn=Page.FOLDER;
    private boolean reviewPresented;
    private int exitSelection;
    private int symbolSelection;
    private List<MessageContacts.Contact> contacts=Collections.emptyList(),shownContacts=Collections.emptyList();
    private String contactFilter="",contactProblem="";
    private int contactSelection,contactNumberSelection,contactGeneration;
    private long contactId=-1;
    private boolean contactsLoading,contactRequested,contactDenied;
    private long contactDataId=-1;
    private void forgetContacts(){
        contactGeneration++;contactsLoading=false;contacts=shownContacts=Collections.emptyList();
    }
    private void resumeContacts(){
        if(contactsLoading)return;
        if(page==Page.CONTACT_ACCESS&&contactDenied){
            contactDenied=false;showNotice("Contacts permission denied.",contactBack());
        }else if(page==Page.CONTACTS||page==Page.CONTACT_NUMBERS||
                page==Page.CONTACT_ACCESS&&SmsAccess.canReadContacts(ui.activity)){
            contactRequested=false;openContacts();
        }
    }
    private final Runnable dismissSaved=()->dismissTemplate();
    private void dismissTemplate(){
        if(page==Page.TEMPLATE_SAVED){page=panelBack;ui.invalidate();}
    }
    private final Runnable reload=()->refresh();
    private final SharedPreferences.OnSharedPreferenceChangeListener preferenceListener;
    private final ContentObserver observer=new ContentObserver(main){@Override public void onChange(boolean self){main.removeCallbacks(reload);main.postDelayed(reload,150);}};

    private final dev.k770.nativeui.writing.WritingSession writing;
    @Override public boolean writingKeys(){return page==Page.BODY&&!busy&&!sending;}
    public SonyMessagesApp(SonyUi ui){this(ui,new MessageRepository(ui.activity));}
    SonyMessagesApp(SonyUi ui,MessageRepository repository){
        this.ui=ui;repo=repository;
        list=new MessageListView(ui);finder=new MailFinder(ui,list);reader=new MessageReader(ui);
        panel=new TemplatePanel(ui,repo,list,reader,new TemplatePanel.Host(){
            public void compose(String value){
                repo.archiveJournal();number.set("");body.set(value);draftId=-1;
                writing.reset();page=Page.BODY;saveEditorLocally();
            }
            public void done(boolean saved){
                if("Msg_Templates".equals(folder)){ui.exit();return;}
                page=panelBack;
                if(saved){
                    page=Page.TEMPLATE_SAVED;main.removeCallbacks(dismissSaved);main.postDelayed(dismissSaved,1500);
                }
            }
        });
        writing=new dev.k770.nativeui.writing.WritingSession(ui,body);settings=new MessageSettings(repo.preferences);
        tones=new MessageTonePanel(ui,settings);
        number.maximum=64;settingNumber.maximum=64;body.maximum=4000;body.sentenceCase=true;body.hashSeparators=true;preferenceListener=(preferences,key)->{if("mms.pending".equals(key))main.post(()->{rebuild();ui.invalidate();});};}
    @Override public String appId(){return "messages";}
    @Override public boolean needsContinuousRedraw(){return writingKeys();}
    @Override public boolean open(String entry,Bundle args){
        if("Settings_Sounds_SetMessageAlert_Id".equals(entry)){
            if(args!=null&&args.getBoolean("phone-wide"))return false;
            entry="Msg_Sett_MessageAlert";
        }
        if(!handles(entry))return false;
        clearSeparator();
        saveEditorLocally();resetBrowser();labels.clear();writing.reset();body.resetCase();session++;forgetContacts();contactRequested=contactDenied=false;folder=entry;selected=0;scroll=0;optionIndex=0;problem="";messageId=-1;threadId=-1;pendingMessage=-1;pendingThread=-1;voicemailLoading=false;
        if(MessageSettingsPolicy.handles(entry)){page=settingsPage(entry);
            if(page==Page.VOICE_SETTINGS)editVoicemail();
            if(page==Page.ALERT_SETTINGS)tones.open();
            ui.invalidate();return true;}
        if("Msg_WriteNew".equals(entry)){
            String address=args==null?null:args.getString(MessagesContract.ADDRESS);
            String content=args==null?null:args.getString(MessagesContract.BODY);
            boolean external=address!=null||content!=null;
            if(external){repo.archiveJournal();number.set(address==null?"":clip(address,64));body.set(content==null?"":clip(content,4000));draftId=-1;page=Page.BODY;}
            else openTypeChooser(true,Page.FOLDER);
        }else if("Msg_Templates".equals(entry)){
            page=Page.TEMPLATES;panel.open(null,args==null?null:args.getString("pictureTemplate"));
            if(active)panel.resume();
        }
        else if("Msg_VoiceMail".equals(entry)){page=Page.VOICEMAIL;}
        else {page=Page.FOLDER;if(args!=null){pendingMessage=args.getLong(MessagesContract.MESSAGE_ID,-1);pendingThread=args.getLong(MessagesContract.THREAD_ID,-1);}}
        if(args!=null&&args.getBoolean("mmsEnrollment",false)){returnPage=Page.FOLDER;page=Page.SETUP;optionIndex=0;}
        refresh();ui.invalidate();return true;
    }
    private void resetBrowser(){
        drawnMessage=null;reader.links(null);
        forgetNumbers();finder.reset();readingHit=false;
        tones.stop();panel.pause();
        main.removeCallbacks(dismissSaved);generation++;loading=reloadAgain=false;visible.clear();all.clear();deletion.clear();reviewed=null;
        threadRows=marking=showSize=false;marked.clear();folderSelection=0;anchor=Long.MIN_VALUE;
        panelBack=detailBack=Page.FOLDER;
    }
    private static boolean handles(String entry){return MessageSettingsPolicy.handles(entry)||"Msg_WriteNew".equals(entry)||"Msg_Inbox".equals(entry)||"Msg_Drafts".equals(entry)||"Msg_Outbox".equals(entry)||"Msg_SentItems".equals(entry)||"Msg_SavedItems".equals(entry)||"Msg_Templates".equals(entry)||"Msg_VoiceMail".equals(entry);}
    private static Page settingsPage(String entry){switch(entry){case "Msg_Sett_SMS":return Page.SMS_SETTINGS;case "Msg_Sett_Unified_DeliveryReport":return Page.REPORT_SETTINGS;case "Msg_Sett_SMS_ServiceCentre":return Page.SERVICE_SETTINGS;case "Msg_Sett_VoiceMail":return Page.VOICE_SETTINGS;default:return Page.ALERT_SETTINGS;}}
    private static String clip(String value,int maximum){return value.length()>maximum?value.substring(0,maximum):value;}
    private String t(String english){String value=labels.get(english);if(value==null){try{value=ui.text(english);}catch(IOException e){value=english;}labels.put(english,value);}return value;}
    private String title(){String symbol;
        switch(folder){case "Msg_Drafts":symbol="MENU_MSG_DRAFTS_TXT";break;case "Msg_Outbox":symbol="MENU_MSG_OUTBOX_TXT";break;case "Msg_SentItems":symbol="MENU_MSG_SENT_ITEMS_TXT";break;case "Msg_SavedItems":symbol="MENU_MSG_SAVED_ITEMS_TXT";break;case "Msg_Templates":symbol="MENU_MSG_TEMPLATES_TXT";break;case "Msg_WriteNew":symbol="MENU_MSG_WRITE_NEW_MESSAGE_TXT";break;case "Msg_VoiceMail":symbol="MENU_CHECK_VOICE_MAIL_TXT";break;default:symbol="MENU_MSG_INBOX_TXT";}
        String settingSymbol=MessageSettingsPolicy.labelSymbol(folder);if(settingSymbol!=null)symbol=settingSymbol;
        try{return ui.label(symbol);}catch(IOException e){return t("Messages");}
    }
    @Override public void resume(){
        if(!active&&page==Page.TEMPLATES)panel.resume();
        active=true;resumeContacts();repo.preferences.registerOnSharedPreferenceChangeListener(preferenceListener);registerObserver();refresh();
    }
    @Override public void pause(){
        forgetNumbers();reader.links(null);drawnMessage=null;
        if(page==Page.RESULTS||readingHit&&page==Page.READ)page=Page.FIND;
        if(page==Page.FIND)finder.cancel();else finder.reset();
        readingHit=false;
        tones.stop();panel.pause();main.removeCallbacks(dismissSaved);dismissTemplate();clearSeparator();active=false;generation++;loading=reloadAgain=false;reviewPresented=false;voicemailGeneration++;voicemailLoading=false;forgetContacts();repo.preferences.unregisterOnSharedPreferenceChangeListener(preferenceListener);saveEditorLocally();unregisterObserver();main.removeCallbacks(reload);}
    @Override public void destroy(){destroyed=true;generation++;pause();}
    private void registerObserver(){if(observing||!SmsAccess.canRead(ui.activity))return;try{ui.activity.getContentResolver().registerContentObserver(Telephony.Sms.CONTENT_URI,true,observer);observing=true;}catch(SecurityException ignored){}}
    private void unregisterObserver(){if(observing){ui.activity.getContentResolver().unregisterContentObserver(observer);observing=false;}}
    private void refresh(){
        if(destroyed)return;
        if(MessageSettingsPolicy.handles(folder)||"Msg_Templates".equals(folder))return;
        if(!SmsAccess.canRead(ui.activity)){generation++;reloadAgain=false;loading=false;problem="Allow SMS access to read messages.";all.clear();all.addAll(repo.localDrafts());rebuild();ui.invalidate();return;}
        if(loading){reloadAgain=true;return;}loading=true;final int request=++generation;
        final long requested=pendingMessage;final int loadSession=session;
        MessageRepository.async(()->{
            List<MessageRepository.Message> result=repo.load();
            // Notification deep-links can name rows older than the bounded folder snapshot.
            if(requested>0){boolean found=false;for(MessageRepository.Message m:result)if(m.id==requested)found=true;if(!found){MessageRepository.Message m=repo.find(requested);if(m!=null)result.add(m);}}
            return result;
        },(messages,error)->{
            if(destroyed||request!=generation)return;loading=false;if(loadSession!=session){refresh();return;}problem=error==null?"":error;
            if(!SmsAccess.canRead(ui.activity)){refresh();return;}
            acceptRows(messages==null?repo.localDrafts():messages);
            if(page==Page.FOLDER&&(pendingMessage>0||pendingThread>0)){
                if(pendingMessage>0){MessageRepository.Message m=message(pendingMessage);pendingMessage=-1;pendingThread=-1;if(m!=null){threadId=m.thread;threadRows=true;anchor=m.id;messageId=m.id;page=Page.READ;scroll=0;rebuild();markRead(m);}else problem="Message no longer available.";}
                else {threadId=pendingThread;pendingThread=-1;threadRows=true;page=Page.THREAD;selected=0;rebuild();}
            }
            ui.invalidate();if(reloadAgain){reloadAgain=false;refresh();}
        });
    }
    private MessageRepository.Message message(long id){if(id==-1&&drafts()&&hasJournal())return journalRow();for(MessageRepository.Message m:all)if(m.id==id)return m;return null;}
    private boolean inFolder(MessageRepository.Message m){switch(folder){case "Msg_Drafts":return m.type==Telephony.Sms.MESSAGE_TYPE_DRAFT;case "Msg_Outbox":return m.type==Telephony.Sms.MESSAGE_TYPE_OUTBOX||m.type==Telephony.Sms.MESSAGE_TYPE_QUEUED||m.type==Telephony.Sms.MESSAGE_TYPE_FAILED;case "Msg_SentItems":return m.type==Telephony.Sms.MESSAGE_TYPE_SENT;case "Msg_SavedItems":return m.saved;default:return m.type==Telephony.Sms.MESSAGE_TYPE_INBOX;}}
    private boolean drafts(){return "Msg_Drafts".equals(folder);}
    private boolean inbox(){return "Msg_Inbox".equals(folder);}
    private MessageRepository.Message journalRow(){
        MessageRepository.Message m=new MessageRepository.Message();
        m.id=-1;m.type=Telephony.Sms.MESSAGE_TYPE_DRAFT;m.read=true;
        m.body=repo.preferences.getString("draft.body","");m.address=repo.preferences.getString("draft.address","");
        m.date=repo.preferences.getLong("draft.date",0);return m;
    }
    private long focus(){
        MessageRepository.Message m=selectedMessage();
        if(m==null)return !visible.isEmpty()&&mmsFolder()?Long.MAX_VALUE:Long.MIN_VALUE;
        return inbox()&&!threadRows?m.thread:m.id;
    }
    void acceptRows(List<MessageRepository.Message> messages){
        all.clear();all.addAll(messages);rebuild();
    }
    private void rebuild(){
        long keep=anchor!=Long.MIN_VALUE?anchor:focus();
        visible.clear();unreadThreads.clear();
        if(threadRows){
            for(MessageRepository.Message m:all)if(m.thread==threadId&&m.type!=Telephony.Sms.MESSAGE_TYPE_DRAFT)visible.add(m);
        }else if(inbox()){
            LinkedHashMap<Long,MessageRepository.Message> threads=new LinkedHashMap<>();
            for(MessageRepository.Message m:all)if(inFolder(m)){
                if(!m.read)unreadThreads.add(m.thread);
                if(!threads.containsKey(m.thread))threads.put(m.thread,m);
            }
            visible.addAll(threads.values());
        }else{
            boolean journal=drafts()&&hasJournal();
            long journalId=journal?repo.preferences.getLong("draft.id",-1):-1;
            if(journal&&!marking)visible.add(journalRow());
            for(MessageRepository.Message m:all)if(inFolder(m)&&(!journal||m.id!=journalId))visible.add(m);
        }
        if(keep==Long.MAX_VALUE&&mmsFolder())selected=visible.size()+extraRows()-1;
        for(int i=0;i<visible.size();i++){
            MessageRepository.Message m=visible.get(i);
            if((inbox()&&!threadRows?m.thread:m.id)==keep){selected=i;break;}
        }
        anchor=Long.MIN_VALUE;
        selected=Math.min(Math.max(0,selected),Math.max(0,visible.size()+extraRows()-1));
        if(page==Page.RESULTS)runSearch(finder.selected());
    }
    private String status(MessageRepository.Message m){
        if(m.type==Telephony.Sms.MESSAGE_TYPE_FAILED)return t("Not sent")+(m.error==null||m.error.isEmpty()?"":": "+m.error);
        if(m.type==Telephony.Sms.MESSAGE_TYPE_OUTBOX||m.type==Telephony.Sms.MESSAGE_TYPE_QUEUED)return t("Sending");
        if(m.type==Telephony.Sms.MESSAGE_TYPE_DRAFT)return t("Draft");
        if(m.type==Telephony.Sms.MESSAGE_TYPE_SENT){if(m.status==Telephony.Sms.STATUS_COMPLETE)return t("Delivered");if(m.status==Telephony.Sms.STATUS_FAILED)return t("Delivery failed");return t("Sent")+(m.status==Telephony.Sms.STATUS_PENDING?"; delivery unconfirmed":"");}
        return m.read?t("Read"):t("Unread");
    }
    @Override public void draw(Canvas c)throws IOException{
        ui.background(c);
        switch(page){
            case TYPE_CHOOSER:ui.popup(c,settingLabel("MENU_MSG_WRITE_NEW_MESSAGE_TXT"),translated("Text message","Picture msg","Voice message","Email"),typeSelection,TYPE_ICONS,t("Select"),"");break;
            case RECIPIENT_CHOOSER:ui.list(c,t("Send to"),translated("Enter phone no.","Contacts look-up"),recipientSelection,t("Select"),"");break;
            case CONTACT_ACCESS:ui.message(c,t("Contacts look-up"),voiceRoute()?"Allow access to contacts to choose a voicemail number.":contactOrigin==Page.NUMBER_MORE?"Allow access to contacts to fill in the phone number.":"Allow access to contacts to choose a recipient. Selecting a number only opens Send review.",0,t("Allow"),t("Back"));break;
            case CONTACTS:drawContacts(c);break;
            case CONTACT_NUMBERS:{MessageContacts.Contact contact=contactById();List<String> rows=new ArrayList<>();if(contact!=null)for(MessageContacts.Number value:contact.numbers)rows.add(value.value);ui.list(c,contact==null?t("Contacts"):contact.name,rows,contactNumberSelection,t("Select"),t("Back"));break;}
            case NUMBER_MORE:
            case NUMBER:
                ui.smallEditor(c,t("Phone number"),t("Number:"),number,t("OK"),t("More"),60185);
                if(page==Page.NUMBER_MORE)ui.messageMore(c,translated(NUMBER_MORE_ROWS),optionIndex,numberOptionEnabled()?t("Select"):"","");
                break;
            case BODY:
                ui.messageEditor(c,body,t("Continue"),t("More"));
                writing.draw(c,false);
                if(separator!=0)ui.separatorPreview(c,separator,writing.standard());
                break;
            case BODY_ADD:
                ui.messageEditor(c,body,t("Continue"),t("More"));
                ui.messageMore(c,translated(ADD_ITEMS),addRow,t("Select"),"");break;
            case BODY_INSERT:{
                List<String> names=new ArrayList<>();names.add(t("My signature"));
                names.addAll(insertNames);
                ui.list(c,t("Templates"),names,insertRow,t("Insert"),t("Back"));break;
            }
            case BODY_COPY:ui.messageEditor(c,body,t("Continue"),t("More"));drawCopy(c,false);break;
            case BODY_MARK:drawMark(c);break;
            case BODY_MORE:ui.messageEditor(c,body,t("Continue"),t("More"));ui.messageMore(c,translated(BODY_MORE_ROWS),optionIndex,t("Select"),"");break;
            case EXIT_CHOOSER:ui.messageEditor(c,body,t("Continue"),t("More"));ui.messageExit(c,exitSelection,t("Select"),"");break;
            case SYMBOLS:ui.messageEditor(c,body,t("Continue"),t("More"));ui.symbolPalette(c,symbolSelection,t("Insert"),"");break;
            case REVIEW_MORE:
            case SEND_REVIEW:
                ui.messageReview(c,number.text,t("Send"),t("More"));
                if(page==Page.REVIEW_MORE)ui.messageMore(c,translated(REVIEW_MORE_ROWS),optionIndex,t("Select"),"");
                else reviewPresented=active;
                break;
            case DETAILS:drawDetails(c);break;
            case FIND:finder.drawInput(c,threadRows?t("Messages"):title());break;
            case RESULTS:finder.drawResults(c);break;
            case NUMBERS:case NUMBER_ACTIONS:drawNumbers(c);break;
            case FOLDER:case THREAD:drawFolder(c);break;
            case READ:drawRead(c);break;
            case OPTIONS:
                if(returnPage==Page.READ)drawRead(c);else drawFolder(c);
                ui.dimMessages(c);ui.messageMore(c,translate(options),optionIndex,t("Select"),"");break;
            case SETUP:ui.list(c,t("Messages"),translated("Set as default SMS app","Allow SMS access","Refresh"),optionIndex,t("Select"),t("Back"));break;
            case CONFIRM:
                if(returnPage==Page.READ)drawRead(c);else drawFolder(c);
                if(confirm.length()>25)ui.message(c,t("Messages"),t(confirm),0,t("Yes"),t("No"));
                else ui.messageDelete(c,reviewed==null?"":oneLine(reviewed.summary()),t(confirm),t("Yes"),t("No"));
                break;
            case NOTICE:ui.message(c,t("Messages"),notice,scroll,t("OK"),t("Back"));break;
            case TEMPLATES:panel.draw(c);break;
            case TEMPLATE_SAVED:
                if(panelBack==Page.READ)drawRead(c);else drawFolder(c);
                ui.messageSaved(c,t("Template saved"));break;
            case VOICEMAIL:ui.message(c,title(),settings.voicemail().isEmpty()?"Open the native dial editor with the SIM voicemail number, if available. Set an app number in Messaging settings. No call is placed automatically.":"App voicemail number: "+settings.voicemail()+"\nOpen the native dial editor to review it. No call is placed automatically.",scroll,voicemailLoading?t("Please wait"):t("Open"),t("Back"));break;
            case SMS_SETTINGS:case REPORT_SETTINGS:case SERVICE_SETTINGS:case VOICE_SETTINGS:case ALERT_SETTINGS:drawSettings(c);break;
            case VOICE_SAVED:ui.message(c,t("Voicemail number"),t("Number saved."),0,t("OK"),"");break;
            case VOICE_COPY:
            case SETTING_NUMBER:
                if(voiceRoute()){
                    ui.smallEditor(c,settingLabel("SMS_UI_VOICEMAIL_MENU_SET_VM_NO_TXT"),t("Number:"),settingNumber,t(settingNumber.text.isEmpty()?"Look up":"OK"),t("More"),60185);
                    if(page==Page.VOICE_COPY)drawCopy(c,true);
                    break;
                }
                ui.editor(c,t("Service centre"),settingNumber,t("Save"),t("Cancel"));break;
        }
    }
    private List<String> translated(String...strings){List<String> out=new ArrayList<>();for(String s:strings)out.add(t(s));return out;}
    private void drawContacts(Canvas c)throws IOException{
        if(contactsLoading){ui.message(c,t("Contacts look-up"),t("Loading..."),0,"",t("Back"));return;}
        if(!contactProblem.isEmpty()){ui.message(c,t("Contacts look-up"),contactProblem,0,t("Retry"),t("Back"));return;}
        List<String> rows=new ArrayList<>();for(MessageContacts.Contact contact:shownContacts)rows.add(contact.name.isEmpty()?contact.numbers.get(0).value:contact.name);
        if(rows.isEmpty())ui.message(c,t("Contacts look-up"),contactFilter.isEmpty()?t("No contacts"):t("No match"),0,t("Refresh"),t("Back"));
        else ui.list(c,t("Contacts look-up")+(contactFilter.isEmpty()?"":" "+contactFilter),rows,contactSelection,t("Select"),t("Back"));
    }
    private MessageContacts.Contact contactById(){for(MessageContacts.Contact contact:contacts)if(contact.id==contactId)return contact;return null;}
    private void filterContacts(){shownContacts=MessageContacts.filter(contacts,contactFilter);contactSelection=Math.max(0,Math.min(contactSelection,shownContacts.size()-1));}
    private void startContactLookup(){
        contactOrigin=page;
        contactFilter="";contactSelection=0;contactId=contactDataId=-1;contactDenied=false;
        openContacts();
    }
    private void openContacts(){
        forgetContacts();
        if(!SmsAccess.canReadContacts(ui.activity)){page=Page.CONTACT_ACCESS;contactsLoading=false;return;}
        page=Page.CONTACTS;contactProblem="";contactsLoading=true;final int request=++contactGeneration;final int openedSession=session;
        MessageRepository.async(repo::contacts,(rows,error)->{
            if(destroyed||!active||request!=contactGeneration||openedSession!=session||page!=Page.CONTACTS)return;
            if(!SmsAccess.canReadContacts(ui.activity)){forgetContacts();page=Page.CONTACT_ACCESS;ui.invalidate();return;}
            contactsLoading=false;if(error!=null){contacts=Collections.emptyList();shownContacts=Collections.emptyList();contactProblem=error;}
            else{contacts=rows==null?Collections.emptyList():rows;filterContacts();
                MessageContacts.Contact restored=contactById();
                if(restored!=null&&shownContacts.contains(restored)){
                    contactSelection=shownContacts.indexOf(restored);
                    for(int i=0;i<restored.numbers.size();i++)if(restored.numbers.get(i).dataId==contactDataId){
                        contactNumberSelection=i;page=Page.CONTACT_NUMBERS;break;
                    }
                }
                if(page!=Page.CONTACT_NUMBERS)contactId=contactDataId=-1;
            }
            ui.invalidate();
        });
    }
    private void chooseContactNumber(String value){
        if(voiceRoute()){
            try{settingNumber.set(MessageSettingsPolicy.voicemail(value));forgetContacts();page=Page.SETTING_NUMBER;}
            catch(IllegalArgumentException invalid){showNotice(invalid.getMessage(),Page.CONTACTS);}
            return;
        }
        String recipient=MessageRules.recipient(value);if(recipient==null){showNotice("This contact number cannot receive an SMS.",Page.CONTACTS);return;}
        forgetContacts();number.set(recipient);body.commit();
        page=contactOrigin==Page.NUMBER_MORE?Page.NUMBER:Page.SEND_REVIEW;
        reviewPresented=false;saveEditorLocally();
    }
    private void contactKey(int key,int unicode,int repeat){
        if(key==BACK||key==RSK||key==END){contactId=contactDataId=-1;
            if(page==Page.CONTACT_NUMBERS)page=Page.CONTACTS;
            else{forgetContacts();page=contactBack();}return;}
        if(!SmsAccess.canReadContacts(ui.activity)){forgetContacts();page=Page.CONTACT_ACCESS;return;}
        if(page==Page.CONTACT_NUMBERS){MessageContacts.Contact contact=contactById();if(contact==null){page=Page.CONTACTS;return;}
            if(key==UP||key==DOWN){contactNumberSelection=cycle(contactNumberSelection,key==UP?-1:1,contact.numbers.size());contactDataId=contact.numbers.get(contactNumberSelection).dataId;}
            else if((key==LSK||key==SELECT)&&repeat==0)chooseContactNumber(contact.numbers.get(contactNumberSelection).value);return;
        }
        if(contactsLoading)return;
        if(key==UP||key==DOWN)contactSelection=cycle(contactSelection,key==UP?-1:1,shownContacts.size());
        else if(key==CLEAR){if(!contactFilter.isEmpty())contactFilter=contactFilter.substring(0,contactFilter.offsetByCodePoints(contactFilter.length(),-1));filterContacts();}
        else if((key==LSK||key==SELECT)&&repeat==0){
            if(!contactProblem.isEmpty()||shownContacts.isEmpty()){openContacts();return;}
            MessageContacts.Contact contact=shownContacts.get(contactSelection);contactId=contact.id;
            if(contact.numbers.size()==1)chooseContactNumber(contact.numbers.get(0).value);else{contactNumberSelection=0;contactDataId=contact.numbers.get(0).dataId;page=Page.CONTACT_NUMBERS;}
        }else if(unicode>=32&&unicode<=Character.MAX_CODE_POINT&&Character.isLetterOrDigit(unicode)&&contactFilter.length()<64){contactFilter+=new String(Character.toChars(unicode));contactSelection=0;filterContacts();}
    }
    private List<String> translate(List<String> strings){List<String> out=new ArrayList<>();for(String s:strings)out.add("Find".equals(s)||"Use number".equals(s)?mail(s):t(s));return out;}
    private static String oneLine(String s){
        return s==null?"":s.replace('\n',' ').replace('\r',' ').replace('\u2029',' ');
    }
    private String address(MessageRepository.Message m){
        return m.address==null||m.address.isEmpty()?t("(no recipient)"):oneLine(m.address);
    }
    private String stamp(MessageRepository.Message m){
        return m.date<=0?"":SonyClock.date(ui.activity,m.date)+" "+SonyClock.time(ui.activity,m.date,true);
    }
    private void drawFolder(Canvas c)throws IOException{
        ArrayList<String> top=new ArrayList<>(),bottom=new ArrayList<>();
        int[] icons=new int[visible.size()+extraRows()];
        boolean conversations=inbox()&&!threadRows;
        for(MessageRepository.Message m:visible){
            boolean unread=conversations?unreadThreads.contains(m.thread):!m.read;
            String name=address(m),preview=oneLine(m.body);
            if(preview.isEmpty())preview=t("(no subject)");
            icons[top.size()]=marking?(marked.contains(m.id)?58916:58912):list.icon(m.type,!unread,m.saved);
            top.add(drafts()?preview:name);
            bottom.add(showSize&&drafts()?size(m):drafts()?name:preview);
        }
        if(accessRow()){
            icons[top.size()]=60236;top.add(t("SMS setup"));bottom.add(problem);
        }
        if(mmsFolder()){
            icons[top.size()]=60776;top.add(t("Multimedia messages"));bottom.add("");
        }
        if(top.isEmpty()){
            String text=loading?t("Please wait"):!problem.isEmpty()?problem:t("No messages");
            ui.message(c,title(),text,0,t("More"),t("Back"));
        }else{
            MessageRepository.Message current=selectedMessage();
            String action=marking?(current!=null&&marked.contains(current.id)?"Unmark":"Mark"):
                    current==null||conversations?"Open":drafts()?"Edit":"View";
            list.draw(c,threadRows?t("Messages"):title(),top,bottom,icons,selected,t(action),t(marking&&marked.isEmpty()?"Mark all":"More"));
        }
    }
    private static String size(MessageRepository.Message m){
        return (m.body==null?0:m.body.getBytes(java.nio.charset.StandardCharsets.UTF_8).length)+" B";
    }
    private void drawDetails(Canvas c)throws IOException{
        reader.links(null);
        MessageRepository.Message m=message(messageId);
        if(m==null){ui.message(c,t("Details"),t("Message no longer available"),0,t("OK"),"");return;}
        scroll=reader.draw(c,t("Details"),address(m)+"\n"+stamp(m)+"\n"+status(m)+"\n"+size(m),scroll,t("OK"),"");
    }
    private void drawRead(Canvas c)throws IOException{
        MessageRepository.Message m=message(messageId);
        if(m==null){ui.message(c,t("Messages"),t("Message no longer available"),0,t("OK"),t("Back"));return;}
        if(drawnMessage==null||!drawnMessage.matches(m)){
            reader.clearFocus();
            drawnMessage=new MailFinder.Snapshot(m);
        }
        reader.links(m.body);
        String content=m.body==null?"":m.body;
        if(!drafts())content=status(m)+"\n"+content;
        scroll=reader.draw(c,"",address(m)+"\n"+stamp(m)+"\n"+content,scroll,t(drafts()?"Edit":"Reply"),t("More"));
        if(reader.focused()){
            boolean enabled=reader.number()!=null;
            ui.softkeys(c,enabled?mail("Call"):"",t("More"));
            if(!enabled)ui.text(c,mail("Call"),3,313,22,0x70ffffff);
        }
    }
    private void leaveSearch() {
        if (readingHit) { finder.reset(); readingHit = false; }
    }

    private void runSearch(long keep) {
        readingHit = false;
        page = Page.RESULTS;
        if (inbox() && !threadRows) {
            // Search every incoming text, including older members of a collapsed conversation.
            List<MessageRepository.Message> incoming = new ArrayList<>();
            for (MessageRepository.Message m : all) if (inFolder(m)) incoming.add(m);
            finder.search(incoming, keep);
        } else finder.search(visible, keep);
    }

    private void openHit(int delta) {
        MailFinder.Snapshot hit = finder.open(delta);
        if (hit == null) return;
        MessageRepository.Message row = message(hit.id);
        if (!hit.matches(row) || !threadRows && !inFolder(row)
                || threadRows && (row.thread!=threadId || row.type==Telephony.Sms.MESSAGE_TYPE_DRAFT)) {
            runSearch(hit.id);
            return;
        }
        readingHit = true;
        read(row);
    }

    private void findKey(int key, int unicode, int repeat) {
        if (page == Page.FIND) {
            if (key == BACK || key == RSK) {
                finder.reset();
                page = threadRows ? Page.THREAD : Page.FOLDER;
            } else if (key == SELECT || key == LSK) {
                if (repeat == 0 && finder.ready()) runSearch(Long.MIN_VALUE);
            } else finder.edit(key, unicode, repeat);
        } else if (key == BACK || key == RSK || key == CLEAR) {
            finder.cancel();
            page = Page.FIND;
        } else if (key == UP || key == DOWN) finder.move(key == UP ? -1 : 1);
        else if (repeat == 0 && (key == SELECT || key == LSK)) openHit(0);
    }

    private void forgetNumbers() {
        numberSource = null;
        phoneChoices = Collections.emptyList();
        numberPresented = false;
        if (page == Page.NUMBERS || page == Page.NUMBER_ACTIONS) page = Page.READ;
    }

    private void selectedNumber() {
        String linked = reader.number();
        if (linked == null || drawnMessage == null || !drawnMessage.matches(message(messageId))) return;
        useNumber();
        int at = phoneChoices.indexOf(linked);
        if (at >= 0) {
            phoneChoice = at;
            phoneAction = 0;
            page = Page.NUMBER_ACTIONS;
        }
    }

    private void useNumber() {
        MessageRepository.Message source = message(messageId);
        if (source == null) { goBack(); return; }
        numberSource = new MailFinder.Snapshot(source);
        phoneChoices = MailNumbers.find(source.address, source.body);
        phoneChoice = phoneAction = 0;
        numberPresented = false;
        page = Page.NUMBERS;
    }

    private String mail(String value) { return MailActionLabels.text(ui, value); }

    private void drawNumbers(Canvas c) throws IOException {
        numberPresented = false;
        if (!numberSource.matches(message(messageId))) {
            ui.message(c, mail("Numbers"), "Message changed. Open it again.", 0, "", mail("Back"));
            return;
        }
        if (phoneChoices.isEmpty()) {
            ui.message(c, mail("Numbers"), mail("No matches"), 0, mail("OK"), mail("Back"));
            return;
        }
        String chosen = phoneChoices.get(phoneChoice);
        boolean address = chosen.equals(MailNumbers.address(numberSource.address));
        String source = address ? (numberSource.type == Telephony.Sms.MESSAGE_TYPE_INBOX ? "Sender" : "Recipient") : "Message";
        if (page == Page.NUMBERS) {
            ui.list(c, mail(source), phoneChoices, phoneChoice, mail("Select"), mail("Back"));
        } else {
            // Keep the entire normalized number above the popup while choosing the destination.
            ui.title(c, mail(source));
            ui.centered(c, chosen, 119, 21, ui.artwork.color("Text"));
            ui.messageMore(c, java.util.Arrays.asList(mail("Call"), mail("Send message"), mail("Save number")),
                    phoneAction, mail("Select"), mail("Back"));
        }
        numberPresented = active;
    }

    private void numberKey(int key, int repeat) {
        boolean actions = page == Page.NUMBER_ACTIONS;
        if (!numberSource.matches(message(messageId)) || phoneChoices.isEmpty()) {
            if (key == BACK || key == RSK || key == SELECT || key == LSK) forgetNumbers();
            return;
        }
        if (key == UP || key == DOWN) {
            int delta = key == UP ? -1 : 1;
            if (actions) phoneAction = cycle(phoneAction, delta, 3);
            else phoneChoice = cycle(phoneChoice, delta, phoneChoices.size());
            numberPresented = false;
        } else if (key == BACK || key == RSK) {
            if (actions) { page = Page.NUMBERS; numberPresented = false; }
            else forgetNumbers();
        } else if (active && repeat == 0 && numberPresented && (key == SELECT || key == LSK)) {
            numberPresented = false;
            if (!actions) { page = Page.NUMBER_ACTIONS; phoneAction = 0; return; }
            String chosen = phoneChoices.get(phoneChoice);
            forgetNumbers();
            if (phoneAction == 1) {
                repo.archiveJournal();
                finder.reset();
                readingHit = false;
                draftId = -1;
                number.set(chosen);
                body.set("");
                writing.reset();
                body.resetCase();
                page = Page.BODY;
                saveEditorLocally();
            } else {
                Bundle args = new Bundle();
                args.putString("number", chosen);
                ui.open(phoneAction == 0 ? "Dial" : "NewContact", args);
            }
        }
    }

    @Override public boolean key(int key,int unicode,int repeat){
        if(destroyed)return false;
        clearSeparator();
        if(page==Page.TEMPLATE_SAVED){if(repeat==0)dismissTemplate();return true;}
        if(page==Page.TEMPLATES){panel.key(key,unicode,repeat);ui.invalidate();return true;}
        if(page==Page.VOICE_SAVED){
            if(key==BACK||key==END||((key==SELECT||key==LSK)&&repeat==0))ui.exit();
            return true;
        }
        if(page==Page.BODY_COPY||page==Page.VOICE_COPY||page==Page.BODY_MARK){
            copyKey(key,repeat);ui.invalidate();return true;
        }
        if(isSettingsPage(page))return settingsKey(key,unicode,repeat);
        if(sending||busy){if(key==BACK||key==END){ui.exit();return true;}return true;}
        if(page==Page.FIND||page==Page.RESULTS||page==Page.NUMBERS||page==Page.NUMBER_ACTIONS){
            if(key==END)return false;
            if(page==Page.FIND||page==Page.RESULTS)findKey(key,unicode,repeat);
            else numberKey(key,repeat);
            ui.invalidate();return true;
        }
        if(page==Page.TYPE_CHOOSER){
            if(key==UP||key==DOWN)typeSelection=cycle(typeSelection,key==UP?-1:1,4);
            else if(key==LSK||key==SELECT){
                if(typeSelection==0){repo.archiveJournal();number.set("");body.set("");draftId=-1;page=Page.BODY;}
                else if(typeSelection==3)ui.open("Msg_Email_WriteNew",new Bundle());
                else{Bundle args=new Bundle();args.putBoolean("voice",typeSelection==2);ui.open("MmsCompose",args);}
            }else if(key==BACK||key==END||key==RSK){if(chooserExits)ui.exit();else page=chooserReturn;}
            ui.invalidate();return true;
        }
        if(page==Page.RECIPIENT_CHOOSER){
            if(key==UP||key==DOWN)recipientSelection=cycle(recipientSelection,key==UP?-1:1,2);
            else if(key==LSK||key==SELECT){if(recipientSelection==0)page=Page.NUMBER;else startContactLookup();}
            else if(key==BACK||key==END||key==RSK)page=Page.BODY;
            ui.invalidate();return true;
        }
        if(page==Page.CONTACT_ACCESS){
            if(key==BACK||key==RSK||key==END){contactRequested=false;page=contactBack();}
            else if((key==LSK||key==SELECT)&&repeat==0&&!contactRequested){try{contactRequested=true;SmsAccess.requestContacts(ui.activity);}catch(RuntimeException denied){contactRequested=false;showNotice("Contacts permission is unavailable.",contactBack());}}
            ui.invalidate();return true;
        }
        if(page==Page.CONTACTS||page==Page.CONTACT_NUMBERS){contactKey(key,unicode,repeat);ui.invalidate();return true;}
        if(writingKeys()&&writing.key(key,unicode,repeat)){saveEditorLocally();ui.invalidate();return true;}
        if(page==Page.BODY&&key==17&&unicode=='*'){
            if(repeat==0){body.cycleCase();ui.invalidate();}return true;
        }
        if(page==Page.BODY_ADD||page==Page.BODY_INSERT){
            boolean adding=page==Page.BODY_ADD;
            if(key==UP||key==DOWN){
                int delta=key==DOWN?1:-1;
                if(adding)addRow=cycle(addRow,delta,ADD_ITEMS.length);
                else insertRow=cycle(insertRow,delta,insertTemplates.size()+1);
            }else if(key==BACK||key==RSK||key==END)page=adding?Page.BODY_MORE:Page.BODY_ADD;
            else if((key==LSK||key==SELECT)&&repeat==0){
                if(adding){
                    if(addRow==4){insertTemplates=repo.templates();insertNames=repo.templateTitles();insertRow=0;page=Page.BODY_INSERT;}
                    else showNotice("This EMS attachment is not available. Use To picture msg for multimedia.",Page.BODY_ADD);
                }else{
                    String insertion=insertRow==0?ui.selectedSignature():insertTemplates.get(insertRow-1);
                    if(insertion.isEmpty())showNotice("Select My signature in Messaging settings first.",Page.BODY_INSERT);
                    else if(!body.insertText(insertion))showNotice("Text is too long.",Page.BODY_INSERT);
                    else{page=Page.BODY;saveEditorLocally();insertTemplates=Collections.emptyList();}
                }
            }
            ui.invalidate();return true;
        }
        if(page==Page.BODY_MORE){
            if(key==UP||key==DOWN)optionIndex=cycle(optionIndex,key==UP?-1:1,BODY_MORE_ROWS.length);
            else if(key==BACK||key==END||key==RSK)page=Page.BODY;
            else if((key==LSK||key==SELECT)&&repeat==0){
                if(optionIndex==0){
                    body.commit();symbolSelection=0;page=Page.SYMBOLS;
                }else if(optionIndex==1){
                    body.commit();addRow=0;page=Page.BODY_ADD;
                }else if(optionIndex==5){
                    showNotice("Writing tips\nPress * to switch case. Hold # for writing language. Press # for a space. Repeat # for a line or paragraph break. Hold a number key for its digit.",Page.BODY_MORE);
                }else if(optionIndex==2){
                    body.commit();
                    page=Page.BODY;
                    saveEditorLocally();
                    Bundle args=new Bundle();
                    args.putString("body",body.text);
                    args.putString("recipient",number.text);
                    ui.open("MmsCompose",args);
                }else if(optionIndex==4){
                    copyIndex=0;page=Page.BODY_COPY;
                }else if(optionIndex==3){
                    body.commit();page=Page.BODY;writing.options();
                }else{
                    showNotice(BODY_MORE_ROWS[optionIndex]+" is not available in this native message composer.",Page.BODY_MORE);
                }
            }
            ui.invalidate();return true;
        }
        if(page==Page.SYMBOLS){
            int row=symbolSelection/OriginalSymbolPalette.COLUMNS,column=symbolSelection%OriginalSymbolPalette.COLUMNS;
            // Only the recovered first page is available. Do not invent later pages.
            if(key==UP)row=Math.max(0,row-1);else if(key==DOWN)row=Math.min(OriginalSymbolPalette.ROWS-1,row+1);
            else if(key==LEFT)column=Math.max(0,column-1);else if(key==RIGHT)column=Math.min(OriginalSymbolPalette.COLUMNS-1,column+1);
            else if(key==BACK||key==END||key==RSK)page=Page.BODY;
            else if((key==LSK||key==SELECT)&&repeat==0){String literal=OriginalSymbolPalette.plainText(symbolSelection);
                if(literal==null)showNotice("Text insertion for this original emoticon is not available.",Page.SYMBOLS);
                else if(!body.insertText(literal))showNotice("Message is full.",Page.SYMBOLS);
                else{page=Page.BODY;saveEditorLocally();}
            }
            symbolSelection=row*OriginalSymbolPalette.COLUMNS+column;ui.invalidate();return true;
        }
        if(page==Page.EXIT_CHOOSER){
            if(key==UP||key==DOWN)exitSelection=cycle(exitSelection,key==UP?-1:1,3);
            else if(key==BACK||key==END||key==RSK)page=Page.BODY;
            else if((key==LSK||key==SELECT)&&repeat==0){
                if(exitSelection==0){page=Page.BODY;persistDraft(true);}
                else if(exitSelection==1){repo.clearJournal();number.set("");body.set("");draftId=-1;page=Page.FOLDER;ui.exit();}
                else page=Page.BODY;
            }
            ui.invalidate();return true;
        }
        if(page==Page.NUMBER_MORE||page==Page.REVIEW_MORE){
            recipientMoreKey(key,repeat);ui.invalidate();return true;
        }
        if(page==Page.SEND_REVIEW){
            // A fresh explicit Send press after displaying the review is required. Neither
            // Select/Call nor a held OK key advancing from the numeric editor can dispatch.
            if(key==LSK&&repeat==0&&reviewPresented)send();
            else if((key==RSK||key==MENU)&&repeat==0){reviewPresented=false;optionIndex=0;page=Page.REVIEW_MORE;}
            else if(key==BACK||key==END)page=Page.NUMBER;
            ui.invalidate();return true;
        }
        if(page==Page.NUMBER||page==Page.BODY){
            SonyEditor editor=page==Page.NUMBER?number:body;
            if(key==LSK||key==SELECT){editor.commit();if(page==Page.NUMBER){if(MessageRules.recipient(number.text)==null)showNotice("Enter one phone number.",Page.NUMBER);else{page=Page.SEND_REVIEW;reviewPresented=false;}}
                else{page=Page.RECIPIENT_CHOOSER;recipientSelection=1;}
                ui.invalidate();return true;}
            if(key==RSK||key==MENU){editor.commit();if(page==Page.BODY){optionIndex=0;page=Page.BODY_MORE;}else if(page==Page.NUMBER){if(repeat==0){optionIndex=0;page=Page.NUMBER_MORE;}}ui.invalidate();return true;}
            if(key==BACK||key==END){if(page==Page.NUMBER)page=Page.RECIPIENT_CHOOSER;else{body.commit();saveEditorLocally();exitSelection=0;page=Page.EXIT_CHOOSER;}ui.invalidate();return true;}
            String previous=editor.text;
            if(editor.key(key,unicode,repeat)){
                // Follow the actual edit, including cycling at capacity. No second tap counter.
                if(page==Page.BODY&&key==18&&unicode=='#'&&repeat==0&&editor.hashSeparators
                        &&editor.cursor>0&&!previous.equals(editor.text)){
                    separator=editor.text.charAt(editor.cursor-1);writing.afterSeparator();
                    main.postDelayed(expireSeparator,900); // SonyEditor's multi-tap window
                }
                saveEditorLocally();ui.invalidate();
            }
            return true;
        }
        if(page==Page.CONFIRM){
            if(repeat==0&&(key==SELECT||key==LSK))confirmYes();
            else if(key==RSK||key==BACK||key==END){page=returnPage;deletion.clear();reviewed=null;}
            ui.invalidate();return true;
        }
        if(repeat>0&&(key==LSK||key==SELECT||key==RSK||key==CLEAR))return true;
        if(key==UP||key==DOWN){int delta=key==UP?-1:1;if(page==Page.READ){if(!reader.step(delta))scroll=Math.max(0,scroll+delta);}
            else if(page==Page.DETAILS||page==Page.NOTICE||page==Page.VOICEMAIL)scroll=Math.max(0,scroll+delta);
            else if(page==Page.OPTIONS)optionIndex=cycle(optionIndex,delta,options.size());else if(page==Page.SETUP)optionIndex=cycle(optionIndex,delta,3);
            else selected=cycle(selected,delta,visible.size()+extraRows());ui.invalidate();return true;}
        if(key==BACK||key==END){goBack();ui.invalidate();return true;}
        if(page==Page.NOTICE){if(key==LSK||key==RSK||key==SELECT){page=noticeReturn;scroll=0;}ui.invalidate();return true;}
        if(page==Page.SETUP){if(key==RSK){page=returnPage;}else if(key==LSK||key==SELECT){try{if(optionIndex==0)SmsAccess.requestRole(ui.activity);else if(optionIndex==1)SmsAccess.requestPermissions(ui.activity);else{registerObserver();refresh();page=returnPage;}}catch(RuntimeException e){showNotice(MessageRepository.explain(e),Page.SETUP);}}ui.invalidate();return true;}
        if(page==Page.OPTIONS){if(key==RSK)page=returnPage;else if(key==LSK||key==SELECT)option(options.get(optionIndex));ui.invalidate();return true;}
        if(page==Page.VOICEMAIL){if(key==LSK||key==SELECT)openVoicemail();else if(key==RSK)closeVoicemail();return true;}
        if(page==Page.DETAILS){if(key==LSK||key==SELECT||key==RSK)goBack();ui.invalidate();return true;}
        if(page==Page.READ){
            MessageRepository.Message m=message(messageId);
            if(m==null)goBack();
            else if(reader.focused()&&(key==LSK||key==SELECT||key==CALL)){if(repeat==0)selectedNumber();}
            else if(key==LSK||key==SELECT){if(drafts())editDraft(m);else reply(false);}
            else if(key==RSK||key==MENU)showOptions();
            else if(key==CALL&&repeat==0)useNumber();
            else if(key==CLEAR)askDelete();
            else if(readingHit&&(key==LEFT||key==RIGHT))openHit(key==LEFT?-1:1);
            else if(key==LEFT||key==RIGHT){
                MessageRepository.Message focused=selectedMessage();
                if(focused==null||focused.id!=messageId)return true;
                int next=selected+(key==LEFT?-1:1);
                if(next>=0&&next<visible.size()){selected=next;read(visible.get(next));}
            }
            ui.invalidate();return true;
        }
        if(page==Page.FOLDER||page==Page.THREAD){
            boolean empty=visible.isEmpty()&&extraRows()==0;
            if(!marking&&repeat==0&&unicode>=32&&Character.isLetterOrDigit(unicode)){
                finder.reset();page=Page.FIND;finder.edit(key,unicode,repeat);
            }
            else if(marking&&key==RSK&&marked.isEmpty()){for(MessageRepository.Message m:visible)marked.add(m.id);}
            else if(key==RSK&&empty)goBack();
            else if(key==RSK||key==MENU||empty&&(key==SELECT||key==LSK))showOptions();
            else if(key==SELECT||key==LSK){
                if(marking){MessageRepository.Message m=selectedMessage();if(m!=null&&!marked.add(m.id))marked.remove(m.id);}
                else openSelected();
            }else if(key==CLEAR){
                if(marking)askDrafts(false);
                else{MessageRepository.Message m=selectedMessage();if(m!=null){messageId=m.id;askDelete();}}
            }
            ui.invalidate();return true;
        }
        return true;
    }
    private void openTypeChooser(boolean exits,Page back){typeSelection=0;chooserExits=exits;chooserReturn=back;page=Page.TYPE_CHOOSER;}
    private static boolean isSettingsPage(Page value){return value==Page.SMS_SETTINGS||value==Page.REPORT_SETTINGS||value==Page.SERVICE_SETTINGS||value==Page.VOICE_SETTINGS||value==Page.ALERT_SETTINGS||value==Page.SETTING_NUMBER;}
    private String settingLabel(String symbol){try{return ui.label(symbol);}catch(IOException ignored){return t("Messages");}}
    private String marked(String label,boolean current){return (current?"* ":"")+label;}
    private void drawSettings(Canvas c)throws IOException{
        List<String> rows=new ArrayList<>();String heading=title();
        switch(page){
            case SMS_SETTINGS:
                rows.add(settingLabel("MSG_UI_DELIVERY_REPORT_TXT")+": "+t(settings.reports()?"On":"Off"));
                rows.add(t("Service centre"));break;
            case REPORT_SETTINGS:
                heading=settingLabel("MSG_UI_DELIVERY_REPORT_TXT");rows.add(marked(t("On"),settings.reports()));rows.add(marked(t("Off"),!settings.reports()));rows.add(t("Help"));break;
            case ALERT_SETTINGS:tones.draw(c);return;
            case SERVICE_SETTINGS:
                rows.add(marked("Network default",settings.serviceCentre().isEmpty()));rows.add(marked("Set app override",!settings.serviceCentre().isEmpty()));rows.add(t("Current setting"));rows.add(t("Help"));break;
            case VOICE_SETTINGS:
                rows.add(marked("SIM/default voicemail",settings.voicemail().isEmpty()));rows.add(marked("Set app number",!settings.voicemail().isEmpty()));rows.add(t("Current setting"));rows.add(t("Help"));break;
            default:break;
        }
        ui.list(c,heading,rows,optionIndex,t("Select"),t("Back"));
    }
    private boolean voiceRoute(){return "Msg_Sett_VoiceMail".equals(folder);}
    private Page contactBack(){return voiceRoute()?Page.SETTING_NUMBER:contactOrigin;}
    private boolean numberOptionEnabled(){
        return optionIndex==0?!number.text.isEmpty():optionIndex!=1||!copied.isEmpty();
    }
    private void recipientMoreKey(int key,int repeat){
        boolean numeric=page==Page.NUMBER_MORE;
        if(key==UP||key==DOWN){
            optionIndex=cycle(optionIndex,key==UP?-1:1,numeric?NUMBER_MORE_ROWS.length:REVIEW_MORE_ROWS.length);
            return;
        }
        if(key==BACK||key==END||key==RSK){page=numeric?Page.NUMBER:Page.SEND_REVIEW;return;}
        if(repeat!=0||(key!=LSK&&key!=SELECT))return;
        if(optionIndex==2){startContactLookup();return;}
        if(!numeric){
            if(optionIndex==0)page=Page.NUMBER;
            else if(optionIndex==1){
                number.set("");recipientSelection=1;page=Page.RECIPIENT_CHOOSER;saveEditorLocally();
            }else page=Page.BODY;
            return;
        }
        if(!numberOptionEnabled())return;
        if(optionIndex==0){copied=number.text;showNotice(t("Copied"),Page.NUMBER);return;}
        String fragment=MessageRules.recipient(copied);
        if(fragment==null||MessageRules.recipient(number.text.substring(0,number.cursor)+fragment+number.text.substring(number.cursor))==null){
            showNotice("Enter one phone number.",Page.NUMBER);return;
        }
        if(!number.insertText(fragment)){showNotice("Number is too long.",Page.NUMBER);return;}
        page=Page.NUMBER;saveEditorLocally();
    }
    private void editVoicemail(){
        settingParent=Page.VOICE_SETTINGS;settingTarget="voicemail";
        settingNumber.maximum=64;settingNumber.set(settings.voicemail());page=Page.SETTING_NUMBER;
    }
    private void drawCopy(Canvas c,boolean voice)throws IOException{
        List<String> rows=voice?translated("Copy all","Paste"):translated("Copy all","Mark & copy","Paste");
        ui.messageMore(c,rows,copyIndex,copyEnabled(voice)?t("Select"):"",voice?t("Settings"):"");
    }
    private boolean copyEnabled(boolean voice){
        return copyIndex==(voice?1:2)?!copied.isEmpty():!(voice?settingNumber:body).text.isEmpty();
    }
    private void drawMark(Canvas c)throws IOException{
        ui.messageEditor(c,body,mark<0?t("Mark"):mark==body.cursor?"":t("Copy"),"",mark);
    }
    private void copyKey(int key,int repeat){
        boolean accept=(key==SELECT||key==LSK)&&repeat==0;
        boolean cancel=key==BACK||key==END||key==RSK;
        if(page==Page.BODY_MARK){
            if(cancel){page=Page.BODY;return;}
            if(key==LEFT||key==RIGHT||key==UP||key==DOWN)body.key(key,0,repeat);
            else if(accept){
                if(mark<0)mark=body.cursor;
                else if(mark!=body.cursor){
                    int end=Math.max(mark,body.cursor);
                    copied=body.text.substring(Math.min(mark,body.cursor),end);
                    body.cursor=end;showNotice(t("Copied"),Page.BODY);
                }
            }
            return;
        }
        boolean voice=page==Page.VOICE_COPY;
        SonyEditor editor=voice?settingNumber:body;
        Page back=voice?Page.SETTING_NUMBER:Page.BODY;
        if(voice&&key==RSK){
            if(repeat==0){optionIndex=settings.voicemail().isEmpty()?0:1;page=Page.VOICE_SETTINGS;}
            return;
        }
        if(cancel){page=voice?back:Page.BODY_MORE;return;}
        if(key==UP||key==DOWN){copyIndex=cycle(copyIndex,key==UP?-1:1,voice?2:3);return;}
        if(!accept||!copyEnabled(voice))return;
        if(copyIndex==0){copied=editor.text;showNotice(t("Copied"),back);return;}
        if(!voice&&copyIndex==1){mark=-1;page=Page.BODY_MARK;return;}
        if(voice){
            String candidate=editor.text.substring(0,editor.cursor)+copied+editor.text.substring(editor.cursor);
            try{MessageSettingsPolicy.voicemail(candidate);}
            catch(IllegalArgumentException invalid){showNotice(invalid.getMessage(),back);return;}
            if(!copied.matches("[0-9+*#]+")){showNotice("Enter a voicemail number.",back);return;}
        }
        if(!editor.insertText(copied)){showNotice("Text is too long.",back);return;}
        page=back;if(!voice)saveEditorLocally();
    }
    private boolean settingsKey(int key,int unicode,int repeat){
        if(page==Page.ALERT_SETTINGS){
            boolean handled=tones.key(key,unicode,repeat);
            ui.invalidate();
            return handled;
        }
        if(page==Page.SETTING_NUMBER){
            if(voiceRoute()&&(key==RSK||key==MENU)){
                settingNumber.commit();copyIndex=0;page=Page.VOICE_COPY;
            }else if(voiceRoute()&&(key==BACK||key==END)){settingNumber.set(settings.voicemail());ui.exit();}
            else if(key==LSK||key==SELECT){
                if(repeat!=0)return true;
                if(voiceRoute()&&settingNumber.text.isEmpty()){
                    startContactLookup();ui.invalidate();return true;
                }
                settingNumber.commit();try{
                    if(settingNumber.text.trim().isEmpty())throw new IllegalArgumentException("Enter a number. Choose the default option on the previous screen to remove an override.");
                    if("smsc".equals(settingTarget)){settings.serviceCentre(settingNumber.text);showNotice("App service centre override saved: "+settings.serviceCentre()+"\nUsed only when this app sends an SMS. Carrier/SIM settings were not changed.",settingParent);}
                    else {settings.voicemail(settingNumber.text);page=Page.VOICE_SAVED;}
                }catch(RuntimeException e){showNotice(e.getMessage()==null?"Could not save setting.":e.getMessage(),Page.SETTING_NUMBER);}
            }else if(key==RSK||key==BACK||key==END){settingNumber.commit();page=settingParent;}
            else settingNumber.key(key,unicode,repeat);
            ui.invalidate();return true;
        }
        if(key==UP||key==DOWN){optionIndex=cycle(optionIndex,key==UP?-1:1,page==Page.SMS_SETTINGS?2:page==Page.REPORT_SETTINGS?3:4);}
        else if(key==RSK||key==BACK||key==END){
            if("Msg_Sett_SMS".equals(folder)&&page!=Page.SMS_SETTINGS){optionIndex=page==Page.SERVICE_SETTINGS?1:0;page=Page.SMS_SETTINGS;}
            else ui.exit();
        }else if(key==LSK||key==SELECT){
            try{
                if(page==Page.SMS_SETTINGS){page=optionIndex==0?Page.REPORT_SETTINGS:Page.SERVICE_SETTINGS;optionIndex=0;}
                else if(page==Page.REPORT_SETTINGS){
                    if(optionIndex<2){settings.reports(optionIndex==0);showNotice("Delivery reports "+(settings.reports()?"On":"Off")+" for future SMS. Carrier support is required. Existing messages keep their original tracking choice.",Page.REPORT_SETTINGS);}
                    else showNotice("On requests a delivery report for each part of future SMS. Off still tracks sending errors, but does not request or imply delivery. Missing reports remain unconfirmed. Carrier support is required.",Page.REPORT_SETTINGS);
                }else if(page==Page.SERVICE_SETTINGS||page==Page.VOICE_SETTINGS){
                    boolean centre=page==Page.SERVICE_SETTINGS;Page back=page;
                    if(optionIndex==0){if(centre){settings.serviceCentre("");showNotice("Network default selected. Future SMS pass no app service centre override to Android. The carrier/SIM service centre is not read or changed.",back);}else{settings.voicemail("");showNotice("SIM/default voicemail selected. Check voicemail uses the SIM number if Android permits reading it, otherwise opens an empty native dial editor.",back);}}
                    else if(optionIndex==1){if(centre){settingParent=page;settingTarget="smsc";settingNumber.maximum=32;settingNumber.set(settings.serviceCentre());page=Page.SETTING_NUMBER;}else editVoicemail();}
                    else if(optionIndex==2){String value=centre?settings.serviceCentre():settings.voicemail();showNotice(centre?(value.isEmpty()?"Network default. No app override. Carrier/SIM service centre is not read.":"App service centre override: "+value+"\nCarrier/SIM service centre is not read or changed."):(value.isEmpty()?"SIM/default voicemail. No app override. The SIM number is looked up only when opening Check voicemail.":"App voicemail number: "+value),back);}
                    else showNotice(centre?"This app can pass a service centre number to Android when sending SMS. Network default passes no override. Android, the modem or carrier may reject or ignore an override. This does not read or update the SIM/carrier SMSC.":"Set an app voicemail number, or use the SIM/default number when Android permits reading it. Check voicemail always opens the native dial editor for review. Saving a number never places a call or changes SIM voicemail settings.",back);
                }
            }catch(RuntimeException e){showNotice(e.getMessage()==null?"Could not save setting.":e.getMessage(),page);}
        }
        ui.invalidate();return true;
    }
    private void openVoicemail(){
        if(voicemailLoading)return;
        final int requestSession=session,request=++voicemailGeneration;final String override=settings.voicemail();voicemailLoading=true;ui.invalidate();
        MessageRepository.async(()->{
            if(!override.isEmpty())return MessageSettingsPolicy.voicemailToDial(override,null);
            String sim="";
            try{if(ui.activity.checkSelfPermission(android.Manifest.permission.READ_PHONE_STATE)==android.content.pm.PackageManager.PERMISSION_GRANTED){android.telephony.TelephonyManager phone=ui.activity.getSystemService(android.telephony.TelephonyManager.class);if(phone!=null)sim=phone.getVoiceMailNumber();}}catch(SecurityException ignored){}
            return MessageSettingsPolicy.voicemailToDial(null,sim);
        },(value,error)->{
            if(destroyed||request!=voicemailGeneration||requestSession!=session||page!=Page.VOICEMAIL||!active)return;
            voicemailLoading=false;if(error!=null){showNotice(error,Page.VOICEMAIL);return;}
            Bundle args=new Bundle();args.putString("number",value==null?"":value);ui.open("Dial",args);
        });
    }
    private void closeVoicemail(){voicemailGeneration++;voicemailLoading=false;ui.exit();}
    private static int cycle(int value,int delta,int count){return count<=0?0:(value+delta+count)%count;}
    private boolean hasJournal(){return !repo.preferences.getString("draft.address","").isEmpty()||!repo.preferences.getString("draft.body","").isEmpty();}
    private boolean mmsFolder(){return !threadRows&&!marking&&(inbox()||drafts());}
    private boolean accessRow(){return inbox()&&!threadRows&&visible.isEmpty()&&!problem.isEmpty();}
    private int extraRows(){return mmsFolder()?(accessRow()?2:1):0;}
    private static boolean composePage(Page value){return value==Page.NUMBER||value==Page.NUMBER_MORE||value==Page.REVIEW_MORE||value==Page.BODY||value==Page.SEND_REVIEW||value==Page.RECIPIENT_CHOOSER||value==Page.BODY_ADD||value==Page.BODY_INSERT||value==Page.BODY_COPY||value==Page.BODY_MARK||value==Page.BODY_MORE||value==Page.EXIT_CHOOSER||value==Page.SYMBOLS||value==Page.CONTACT_ACCESS||value==Page.CONTACTS||value==Page.CONTACT_NUMBERS;}
    private boolean isComposing(){return !voiceRoute()&&(composePage(page)||page==Page.NOTICE&&composePage(noticeReturn));}
    private void saveEditorLocally(){if(isComposing()&&!sending)repo.journal(number.text,body.text,draftId);}
    private MessageRepository.Message selectedMessage(){
        return selected>=0&&selected<visible.size()?visible.get(selected):null;
    }
    private void editDraft(MessageRepository.Message m){
        if(m==null)return;
        if(m.body!=null&&m.body.length()>4000){showNotice("Draft exceeds 4000 characters.",page);return;}
        leaveSearch();
        if(m.id!=-1)repo.archiveJournal();
        draftId=m.id==-1?repo.preferences.getLong("draft.id",-1):m.id;
        number.set(m.address);body.set(m.body);writing.reset();page=Page.BODY;saveEditorLocally();
    }
    private void read(MessageRepository.Message m){
        reader.clearFocus();messageId=m.id;page=Page.READ;scroll=0;markRead(m);
    }
    private void openSelected(){
        if(accessRow()&&selected==0){returnPage=Page.FOLDER;page=Page.SETUP;optionIndex=0;return;}
        if(mmsFolder()&&selected==visible.size()+extraRows()-1){
            Bundle args=new Bundle();args.putBoolean("drafts",drafts());ui.open("MmsInbox",args);return;
        }
        MessageRepository.Message m=selectedMessage();if(m==null)return;
        leaveSearch();
        if(drafts())editDraft(m);
        else if(page==Page.FOLDER&&inbox()){
            threadId=m.thread;folderSelection=selected;threadRows=true;page=Page.THREAD;
            visible.clear();selected=0;rebuild();
        }else read(m);
    }
    private void markRead(MessageRepository.Message m){if(!active||m.read||m.type!=Telephony.Sms.MESSAGE_TYPE_INBOX||!SmsAccess.isDefault(ui.activity))return;
        MessageRepository.async(()->{repo.markRead(m.id);return true;},(ok,error)->{if(destroyed)return;if(error==null){m.read=true;rebuild();ui.invalidate();}else problem=error;});}
    private void showOptions(){
        options.clear();returnPage=page;optionIndex=0;
        MessageRepository.Message m=page==Page.READ?message(messageId):selectedMessage();
        if(m!=null)messageId=m.id;
        if(marking)Collections.addAll(options,"Delete marked","Mark all","Unmark all","Done");
        else if(drafts()&&m!=null){
            Collections.addAll(options,"Send message",page==Page.READ?"Edit":"View","Details","Save message",
                    m.id==-1?"Discard unfinished message":"Delete");
            if(page!=Page.READ){
                if(visible.size()>(hasJournal()?1:0))Collections.addAll(options,"Delete saved drafts","Mark several");
                Collections.addAll(options,showSize?"Show recipient":"Show size","Write new","Refresh","SMS setup");
            }
        }else if(page==Page.READ&&m!=null){
            Collections.addAll(options,"Reply","Forward",m.saved?"Remove from saved":"Save message","Delete",
                    "Details","Save as template");
            if(m.type==Telephony.Sms.MESSAGE_TYPE_FAILED)options.add("Edit and resend");
        }else{
            Collections.addAll(options,"Write new","Refresh","SMS setup");
            if(m!=null&&(!inbox()||threadRows))Collections.addAll(options,"Details","Save as template");
        }
        if(!marking){
            if(page==Page.READ&&m!=null)options.add("Use number");
            else if(page==Page.FOLDER||page==Page.THREAD)options.add("Find");
        }
        page=Page.OPTIONS;
    }
    private void option(String action){
        page=returnPage;
        MessageRepository.Message m=message(messageId);
        switch(action){
            case "Find":finder.reset();readingHit=false;page=Page.FIND;break;
            case "Use number":useNumber();break;
            case "Reply":reply(false);break;
            case "Forward":reply(true);break;
            case "Delete":askDelete();break;
            case "View":if(m!=null)read(m);break;
            case "Send message":case "Edit":editDraft(m);break;
            case "Details":detailBack=page;page=Page.DETAILS;scroll=0;break;
            case "Mark several":
                marking=true;marked.clear();rebuild();break;
            case "Mark all":for(MessageRepository.Message row:visible)if(row.id!=-1)marked.add(row.id);break;
            case "Unmark all":marked.clear();break;
            case "Done":finishMarking();break;
            case "Delete saved drafts":askDrafts(true);break;
            case "Delete marked":askDrafts(false);break;
            case "Show size":case "Show recipient":showSize=!showSize;break;
            case "Edit and resend":
                if(m!=null){leaveSearch();repo.archiveJournal();number.set(m.address);body.set(m.body);draftId=-1;page=Page.BODY;saveEditorLocally();}
                break;
            case "Save message":case "Remove from saved":case "Save as template":
                if(m==null)break;
                if(drafts()||"Save as template".equals(action)){
                    panelBack=page;panel.open(m.body==null?"":m.body,null);page=Page.TEMPLATES;break;
                }
                boolean save="Save message".equals(action);
                int started=session;busy=true;
                MessageRepository.async(()->{repo.saveItem(m.id,save);return true;},(ok,error)->{
                    busy=false;if(destroyed||session!=started)return;
                    if(error!=null)showNotice(error,Page.READ);
                    else{m.saved=save;page=Page.READ;refresh();ui.invalidate();}
                });break;
            case "Write new":openTypeChooser(false,returnPage);break;
            case "Refresh":registerObserver();refresh();break;
            case "SMS setup":page=Page.SETUP;optionIndex=0;break;
            case "Discard unfinished message":askDelete();break;
            default:break;
        }
    }
    private void reply(boolean forward){
        MessageRepository.Message m=message(messageId);if(m==null)return;
        leaveSearch();repo.archiveJournal();number.set(forward?"":m.address);body.set(forward?m.body:"");draftId=-1;
        writing.reset();page=Page.BODY;saveEditorLocally();
    }
    private void finishMarking(){marking=false;marked.clear();rebuild();}
    private void askDrafts(boolean allSaved){
        deletion.clear();reviewed=null;
        for(MessageRepository.Message m:visible)if(m.id!=-1&&(allSaved||marked.contains(m.id)))deletion.add(m);
        if(deletion.isEmpty()){showNotice("No saved drafts marked.",Page.FOLDER);return;}
        returnPage=Page.FOLDER;confirm="Delete "+deletion.size()+" saved drafts?";page=Page.CONFIRM;
    }
    private void askDelete(){
        MessageRepository.Message m=message(messageId);if(m==null)return;
        reviewed=m;deletion.clear();returnPage=page;
        if(drafts()&&m.id!=-1)deletion.add(m);
        confirm=m.id==-1?"Discard unfinished message?":
                m.type==Telephony.Sms.MESSAGE_TYPE_OUTBOX||m.type==Telephony.Sms.MESSAGE_TYPE_QUEUED?
                        "Delete message? Sending cannot be canceled.":"Delete message?";
        page=Page.CONFIRM;
    }
    private void confirmYes(){
        leaveSearch();
        if(reviewed!=null&&reviewed.id==-1){
            MessageRepository.Message current=journalRow();
            if(current.date!=reviewed.date||!current.body.equals(reviewed.body)||!current.address.equals(reviewed.address)){
                showNotice("Draft changed. Please select again.",Page.FOLDER);return;
            }
            repo.clearJournal();page=Page.FOLDER;selected=0;refresh();return;
        }
        final List<MessageRepository.Message> targets=new ArrayList<>(deletion);
        final MessageRepository.Message single=reviewed;
        if(targets.isEmpty()&&single==null){goBack();return;}
        int started=session;busy=true;
        MessageRepository.async(()->{
            if(targets.isEmpty())repo.deleteReviewed(single);
            else for(MessageRepository.Message target:targets)repo.deleteDraft(target);
            return true;
        },(ok,error)->{
            busy=false;if(destroyed||session!=started)return;
            deletion.clear();reviewed=null;marked.clear();marking=false;
            page=threadRows?Page.THREAD:Page.FOLDER;messageId=-1;
            refresh();if(error!=null)showNotice(error,page);
            ui.invalidate();
        });
    }
    private void send(){
        reviewPresented=false;
        if(!MessageRules.canSend(number.text,body.text)){showNotice("Enter one phone number and a message.",Page.SEND_REVIEW);return;}
        if(!SmsAccess.canSend(ui.activity)){returnPage=Page.SEND_REVIEW;optionIndex=0;page=Page.SETUP;return;}
        final String address=number.text,content=body.text;final long previousDraft=draftId;final int sendSession=session;sending=true;notice="Sending…";noticeReturn=Page.SEND_REVIEW;page=Page.NOTICE;
        MessageRepository.async(()->repo.send(address,content,previousDraft),(id,error)->{
            sending=false;if(destroyed)return;if(sendSession!=session){refresh();return;}
            if(error!=null){showNotice(error+"\nCheck Outbox before retrying.",Page.SEND_REVIEW);}
            else{number.set("");body.set("");draftId=-1;resetBrowser();folder="Msg_Outbox";page=Page.FOLDER;selected=0;refresh();}
            ui.invalidate();
        });
    }
    private void persistDraft(boolean exit){
        repo.journal(number.text,body.text,draftId);
        if(!SmsAccess.isDefault(ui.activity)){if(exit){repo.archiveJournal();page=Page.FOLDER;ui.exit();}else showNotice("Draft saved on this device. Set as default SMS app to store it in SMS Drafts.",Page.BODY);return;}
        final String address=number.text,content=body.text;final long previous=draftId;final int draftSession=session;busy=true;
        MessageRepository.async(()->repo.saveDraft(address,content,previous),(id,error)->{busy=false;if(destroyed||draftSession!=session)return;if(error!=null){showNotice("Draft kept on this device. "+error,Page.BODY);}
            else{draftId=id;repo.clearJournalIfMatches(address,content,previous);if(exit){page=Page.FOLDER;ui.exit();}else{folder="Msg_Drafts";page=Page.FOLDER;repo.clearJournal();number.set("");body.set("");draftId=-1;selected=0;refresh();}}ui.invalidate();});
    }
    private void showNotice(String text,Page back){notice=text;noticeReturn=back;if(back==Page.SEND_REVIEW)reviewPresented=false;page=Page.NOTICE;scroll=0;ui.invalidate();}
    private void goBack(){
        switch(page){
            case THREAD:
                page=Page.FOLDER;threadRows=false;anchor=threadId;selected=folderSelection;rebuild();break;
            case READ:
                scroll=0;
                if(readingHit){runSearch(messageId);break;}
                page=threadRows?Page.THREAD:Page.FOLDER;rebuild();break;
            case DETAILS:page=detailBack;scroll=0;break;
            case OPTIONS:case SETUP:page=returnPage;break;
            case NOTICE:page=noticeReturn;scroll=0;break;
            case VOICEMAIL:closeVoicemail();break;
            case FOLDER:if(marking){finishMarking();break;}
            default:ui.exit();
        }
    }
    @Override public void activityResult(int request,int result,Intent data){if(request==SmsAccess.ROLE_REQUEST){registerObserver();refresh();ui.invalidate();}}
    @Override public void permissionResult(int request,String[] permissions,int[] grants){if(request==SmsAccess.CONTACTS_REQUEST){if(destroyed||!contactRequested||page!=Page.CONTACT_ACCESS)return;
            contactRequested=false;contactDenied=!SmsAccess.canReadContacts(ui.activity);
            if(active){resumeContacts();ui.invalidate();}}else if(request==SmsAccess.PERMISSION_REQUEST){registerObserver();refresh();ui.invalidate();}}
    @Override public Bundle save(){
        saveEditorLocally();Bundle state=new Bundle();state.putString("folder",folder);state.putString("page",page.name());
        if(page==Page.FIND||page==Page.RESULTS||readingHit)finder.save(state);
        state.putBoolean("reading_hit",readingHit);
        state.putLong("focus",focus());state.putBoolean("threadRows",threadRows);
        state.putInt("folderSelection",folderSelection);state.putBoolean("showSize",showSize);
        state.putBoolean("readerBack",(page==Page.TEMPLATES||page==Page.TEMPLATE_SAVED?panelBack:detailBack)==Page.READ);
        if(page==Page.TEMPLATES)state.putBundle("panel",panel.state());
        if(page==Page.ALERT_SETTINGS)state.putInt("tone_row",tones.row());
        state.putBundle("number",number.save());state.putBundle("body",body.save());state.putLong("draft_id",draftId);state.putLong("message_id",messageId);state.putLong("thread_id",threadId);
        state.putInt("selected",selected);state.putInt("scroll",scroll);state.putInt("option_index",optionIndex);
        state.putString("setting_target",settingTarget);state.putString("setting_parent",settingParent.name());state.putBundle("setting_number",settingNumber.save());
        state.putString("contact_filter",contactFilter);state.putInt("contact_position",contactSelection);
        state.putLong("contact_id",contactId);state.putLong("contact_data",contactDataId);
        state.putBoolean("contact_requested",contactRequested);state.putBoolean("contact_denied",contactDenied);
        state.putString("contact_origin",contactOrigin.name());
        state.putInt("type_selection",typeSelection);state.putInt("recipient_selection",recipientSelection);state.putInt("exit_selection",exitSelection);state.putInt("symbol_selection",symbolSelection);state.putBoolean("chooser_exits",chooserExits);state.putString("chooser_return",chooserReturn.name());state.putString("notice_return",noticeReturn.name());state.putBoolean("send_in_progress",sending);return state;
    }
    @Override public void restore(Bundle state){
        if(state==null)return;session++;resetBrowser();forgetContacts();copied="";
        clearSeparator();
        String origin=state.getString("contact_origin","");
        contactOrigin="NUMBER_MORE".equals(origin)?Page.NUMBER_MORE:"REVIEW_MORE".equals(origin)?Page.REVIEW_MORE:Page.RECIPIENT_CHOOSER;
        contactFilter=state.getString("contact_filter","");contactSelection=state.getInt("contact_position",0);
        contactId=state.getLong("contact_id",-1);contactDataId=state.getLong("contact_data",-1);
        contactRequested=state.getBoolean("contact_requested");contactDenied=state.getBoolean("contact_denied");
        voicemailGeneration++;voicemailLoading=false;reviewPresented=false;folder=state.getString("folder","Msg_Inbox");
        writing.reset();number.restore(state.getBundle("number"));body.restore(state.getBundle("body"));draftId=state.getLong("draft_id",-1);messageId=state.getLong("message_id",-1);threadId=state.getLong("thread_id",-1);
        selected=state.getInt("selected");scroll=state.getInt("scroll");optionIndex=state.getInt("option_index");
        settingTarget=state.getString("setting_target","");settingNumber.restore(state.getBundle("setting_number"));settingParent="voicemail".equals(settingTarget)?Page.VOICE_SETTINGS:Page.SERVICE_SETTINGS;
        typeSelection=Math.min(3,Math.max(0,state.getInt("type_selection")));chooserExits=state.getBoolean("chooser_exits");
        recipientSelection=Math.min(1,Math.max(0,state.getInt("recipient_selection",1)));
        exitSelection=Math.min(2,Math.max(0,state.getInt("exit_selection")));
        symbolSelection=Math.min(OriginalSymbolPalette.SIZE-1,Math.max(0,state.getInt("symbol_selection")));
        try{chooserReturn=Page.valueOf(state.getString("chooser_return","FOLDER"));}catch(IllegalArgumentException e){chooserReturn=Page.FOLDER;}
        String restoredPage=state.getString("page","FOLDER");try{page="ACTIONS".equals(restoredPage)?Page.BODY:Page.valueOf(restoredPage);}catch(IllegalArgumentException e){page=Page.FOLDER;}
        if(page==Page.NUMBERS||page==Page.NUMBER_ACTIONS)page=Page.READ;
        if(page==Page.FIND||page==Page.RESULTS||state.getBoolean("reading_hit")&&page==Page.READ){
            page=Page.FIND;finder.restore(state);
        }
        anchor=state.getLong("focus",Long.MIN_VALUE);folderSelection=state.getInt("folderSelection",0);
        showSize=state.getBoolean("showSize");
        threadRows=inbox()&&state.getBoolean("threadRows",page==Page.THREAD||page==Page.READ);
        panelBack=detailBack=state.getBoolean("readerBack")?Page.READ:threadRows?Page.THREAD:Page.FOLDER;
        // Selections and clipboard contents are transient. Resume the underlying editor.
        if(page==Page.BODY_MARK||page==Page.BODY_COPY)page=Page.BODY;
        if(page==Page.VOICE_COPY||voiceRoute()&&page==Page.NOTICE&&"SETTING_NUMBER".equals(state.getString("notice_return")))page=Page.SETTING_NUMBER;
        if(page==Page.NOTICE&&"TYPE_CHOOSER".equals(state.getString("notice_return")))page=Page.TYPE_CHOOSER;
        if(page==Page.NOTICE&&"RECIPIENT_CHOOSER".equals(state.getString("notice_return")))page=Page.RECIPIENT_CHOOSER;
        if(page==Page.NOTICE){try{Page back=Page.valueOf(state.getString("notice_return","FOLDER"));if(composePage(back))page=back;}catch(IllegalArgumentException ignored){}}
        if(page==Page.BODY_ADD||page==Page.BODY_INSERT)page=Page.BODY;
        if(page==Page.TEMPLATE_SAVED)page=panelBack;
        if(page==Page.OPTIONS||page==Page.NOTICE||page==Page.CONFIRM||page==Page.SETUP)
            page=MessageSettingsPolicy.handles(folder)?settingsPage(folder):threadRows?Page.THREAD:Page.FOLDER;
        if(page==Page.ALERT_SETTINGS)tones.restore(state.getInt("tone_row",-1));
        else if(isSettingsPage(page)){int count=page==Page.SMS_SETTINGS?2:page==Page.REPORT_SETTINGS?3:4;optionIndex=Math.min(count-1,Math.max(0,optionIndex));}
        if(page==Page.BODY_MORE)optionIndex=Math.min(BODY_MORE_ROWS.length-1,Math.max(0,optionIndex));
        if(page==Page.NUMBER_MORE||page==Page.REVIEW_MORE){
            int count=page==Page.NUMBER_MORE?NUMBER_MORE_ROWS.length:REVIEW_MORE_ROWS.length;
            optionIndex=Math.min(count-1,Math.max(0,optionIndex));
        }else if((page==Page.CONTACT_ACCESS||page==Page.CONTACTS||page==Page.CONTACT_NUMBERS)
                &&(contactOrigin==Page.NUMBER_MORE||contactOrigin==Page.REVIEW_MORE))optionIndex=2;
        // A killed process may already have handed this SMS to the modem. Show the
        // Outbox for inspection instead of restoring an apparently unsent review.
        if(state.getBoolean("send_in_progress")){resetBrowser();folder="Msg_Outbox";page=Page.FOLDER;selected=0;}
        if(page==Page.TEMPLATES){
            panel.restore(state.getBundle("panel"));
            if(active)panel.resume();
        }
        refresh();if(active)resumeContacts();
    }
}
