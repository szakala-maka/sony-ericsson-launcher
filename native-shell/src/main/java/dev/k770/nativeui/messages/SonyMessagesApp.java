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
import java.io.IOException;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Native 240x320 message application. The original Messaging menu remains the host's. */
public final class SonyMessagesApp implements SonyApp {
    private enum Page { FOLDER,THREAD,READ,NUMBER,BODY,ACTIONS,OPTIONS,CONFIRM,NOTICE,SETUP,TEMPLATES,TEMPLATE_EDIT,VOICEMAIL }
    private final SonyUi ui;
    private final MessageRepository repo;
    private final SonyEditor number=new SonyEditor("",true),body=new SonyEditor();
    private final Handler main=new Handler(Looper.getMainLooper());
    private final Map<String,String> labels=new HashMap<>();
    private final List<MessageRepository.Message> all=new ArrayList<>(),visible=new ArrayList<>();
    private List<String> templates=new ArrayList<>();
    private final List<String> options=new ArrayList<>();
    private Page page=Page.FOLDER,returnPage=Page.FOLDER,noticeReturn=Page.FOLDER;
    private String folder="Msg_Inbox",problem="",notice="",confirm="";
    private int selected,scroll,optionIndex,returnSelection;
    private long threadId=-1,messageId=-1,draftId=-1,pendingMessage=-1,pendingThread=-1;
    private boolean active,destroyed,observing,loading,sending,busy,reloadAgain;
    private int generation,session;
    private final Runnable reload=()->refresh();
    private final SharedPreferences.OnSharedPreferenceChangeListener preferenceListener;
    private final ContentObserver observer=new ContentObserver(main){@Override public void onChange(boolean self){main.removeCallbacks(reload);main.postDelayed(reload,150);}};

    public SonyMessagesApp(SonyUi ui){this.ui=ui;repo=new MessageRepository(ui.activity);number.maximum=64;body.maximum=4000;preferenceListener=(preferences,key)->{if("mms.pending".equals(key))main.post(()->{rebuild();ui.invalidate();});};}
    @Override public String appId(){return "messages";}
    @Override public boolean open(String entry,Bundle args){
        if(!handles(entry))return false;
        saveEditorLocally();session++;folder=entry;selected=0;scroll=0;problem="";messageId=-1;threadId=-1;pendingMessage=-1;pendingThread=-1;
        if("Msg_WriteNew".equals(entry)){
            String address=args==null?null:args.getString(MessagesContract.ADDRESS);
            String content=args==null?null:args.getString(MessagesContract.BODY);
            boolean external=address!=null||content!=null;
            if(external){repo.archiveJournal();number.set(address==null?"":clip(address,64));body.set(content==null?"":clip(content,4000));draftId=-1;}
            else restoreJournal();
            page=number.text.isEmpty()?Page.NUMBER:Page.BODY;
        }else if("Msg_Templates".equals(entry)){page=Page.TEMPLATES;templates=repo.templates();}
        else if("Msg_VoiceMail".equals(entry)){page=Page.VOICEMAIL;}
        else {page=Page.FOLDER;if(args!=null){pendingMessage=args.getLong(MessagesContract.MESSAGE_ID,-1);pendingThread=args.getLong(MessagesContract.THREAD_ID,-1);}}
        refresh();ui.invalidate();return true;
    }
    private static boolean handles(String entry){return "Msg_WriteNew".equals(entry)||"Msg_Inbox".equals(entry)||"Msg_Drafts".equals(entry)||"Msg_Outbox".equals(entry)||"Msg_SentItems".equals(entry)||"Msg_SavedItems".equals(entry)||"Msg_Templates".equals(entry)||"Msg_VoiceMail".equals(entry);}
    private static String clip(String value,int maximum){return value.length()>maximum?value.substring(0,maximum):value;}
    private String t(String english){String value=labels.get(english);if(value==null){try{value=ui.text(english);}catch(IOException e){value=english;}labels.put(english,value);}return value;}
    private String title(){String symbol;
        switch(folder){case "Msg_Drafts":symbol="MENU_MSG_DRAFTS_TXT";break;case "Msg_Outbox":symbol="MENU_MSG_OUTBOX_TXT";break;case "Msg_SentItems":symbol="MENU_MSG_SENT_ITEMS_TXT";break;case "Msg_SavedItems":symbol="MENU_MSG_SAVED_ITEMS_TXT";break;case "Msg_Templates":symbol="MENU_MSG_TEMPLATES_TXT";break;case "Msg_WriteNew":symbol="MENU_MSG_WRITE_NEW_MESSAGE_TXT";break;case "Msg_VoiceMail":symbol="MENU_CHECK_VOICE_MAIL_TXT";break;default:symbol="MENU_MSG_INBOX_TXT";}
        try{return ui.label(symbol);}catch(IOException e){return t("Messages");}
    }
    @Override public void resume(){active=true;repo.preferences.registerOnSharedPreferenceChangeListener(preferenceListener);registerObserver();refresh();}
    @Override public void pause(){active=false;repo.preferences.unregisterOnSharedPreferenceChangeListener(preferenceListener);saveEditorLocally();unregisterObserver();main.removeCallbacks(reload);}
    @Override public void destroy(){destroyed=true;generation++;pause();}
    private void registerObserver(){if(observing||!SmsAccess.canRead(ui.activity))return;try{ui.activity.getContentResolver().registerContentObserver(Telephony.Sms.CONTENT_URI,true,observer);observing=true;}catch(SecurityException ignored){}}
    private void unregisterObserver(){if(observing){ui.activity.getContentResolver().unregisterContentObserver(observer);observing=false;}}
    private void refresh(){
        if(destroyed)return;
        if(!SmsAccess.canRead(ui.activity)){loading=false;problem="Allow SMS access to read messages.";all.clear();all.addAll(repo.localDrafts());rebuild();ui.invalidate();return;}
        if(loading){reloadAgain=true;return;}loading=true;final int request=++generation;
        final long requested=pendingMessage;final int loadSession=session;
        MessageRepository.async(()->{
            List<MessageRepository.Message> result=repo.load();
            // Notification deep-links can name rows older than the bounded folder snapshot.
            if(requested>0){boolean found=false;for(MessageRepository.Message m:result)if(m.id==requested)found=true;if(!found){MessageRepository.Message m=repo.find(requested);if(m!=null)result.add(m);}}
            return result;
        },(messages,error)->{
            if(destroyed||request!=generation)return;loading=false;if(loadSession!=session){refresh();return;}problem=error==null?"":error;
            if(messages!=null){all.clear();all.addAll(messages);}rebuild();
            if(page==Page.FOLDER&&(pendingMessage>0||pendingThread>0)){
                if(pendingMessage>0){MessageRepository.Message m=message(pendingMessage);pendingMessage=-1;pendingThread=-1;if(m!=null){threadId=m.thread;messageId=m.id;page=Page.READ;scroll=0;markRead(m);}else problem="Message no longer available.";}
                else {threadId=pendingThread;pendingThread=-1;page=Page.THREAD;selected=0;rebuild();}
            }
            ui.invalidate();if(reloadAgain){reloadAgain=false;refresh();}
        });
    }
    private MessageRepository.Message message(long id){for(MessageRepository.Message m:all)if(m.id==id)return m;return null;}
    private boolean inFolder(MessageRepository.Message m){switch(folder){case "Msg_Drafts":return m.type==Telephony.Sms.MESSAGE_TYPE_DRAFT;case "Msg_Outbox":return m.type==Telephony.Sms.MESSAGE_TYPE_OUTBOX||m.type==Telephony.Sms.MESSAGE_TYPE_QUEUED||m.type==Telephony.Sms.MESSAGE_TYPE_FAILED;case "Msg_SentItems":return m.type==Telephony.Sms.MESSAGE_TYPE_SENT;case "Msg_SavedItems":return m.saved;default:return m.type==Telephony.Sms.MESSAGE_TYPE_INBOX;}}
    private void rebuild(){
        visible.clear();
        if(page==Page.THREAD){for(MessageRepository.Message m:all)if(m.thread==threadId&&m.type!=Telephony.Sms.MESSAGE_TYPE_DRAFT)visible.add(m);}
        else if("Msg_Inbox".equals(folder)){
            LinkedHashMap<Long,MessageRepository.Message> threads=new LinkedHashMap<>();for(MessageRepository.Message m:all)if(inFolder(m)&&!threads.containsKey(m.thread))threads.put(m.thread,m);visible.addAll(threads.values());
        }else for(MessageRepository.Message m:all)if(inFolder(m)&&!("Msg_Drafts".equals(folder)&&hasJournal()&&m.id==repo.preferences.getLong("draft.id",-1)))visible.add(m);
        int extra=extraRows();
        selected=Math.min(Math.max(0,selected),Math.max(0,visible.size()+extra-1));
    }
    private boolean unread(long thread){for(MessageRepository.Message m:all)if(m.thread==thread&&m.type==Telephony.Sms.MESSAGE_TYPE_INBOX&&!m.read)return true;return false;}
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
            case NUMBER:ui.editor(c,t("To:"),number,t("Continue"),t("Back"));break;
            case BODY:ui.editor(c,t("Text message"),body,t("Continue"),t("Back"));break;
            case TEMPLATE_EDIT:ui.editor(c,t("Template"),body,t("Save"),t("Cancel"));break;
            case ACTIONS:ui.list(c,t("Text message"),translated("Send","Edit recipient","Edit message","Save to drafts","Save as template"),optionIndex,t("Select"),t("Back"));break;
            case FOLDER:case THREAD:drawFolder(c);break;
            case READ:drawRead(c);break;
            case OPTIONS:ui.list(c,t("More"),translate(options),optionIndex,t("Select"),t("Back"));break;
            case SETUP:ui.list(c,t("Messages"),translated("Set as default SMS app","Allow SMS access","Refresh"),optionIndex,t("Select"),t("Back"));break;
            case CONFIRM:ui.message(c,t("Messages"),t(confirm),0,t("Yes"),t("No"));break;
            case NOTICE:ui.message(c,t("Messages"),notice,scroll,t("OK"),t("Back"));break;
            case TEMPLATES:{List<String> rows=new ArrayList<>();rows.add(t("New template"));rows.addAll(templates);ui.list(c,title(),rows,Math.min(selected,rows.size()-1),t("Select"),t("Back"));break;}
            case VOICEMAIL:ui.message(c,title(),"Open Phone to check voicemail. If a voicemail number is unavailable, enter it in Phone. No call is placed automatically.",scroll,t("Open"),t("Back"));break;
        }
    }
    private List<String> translated(String...strings){List<String> out=new ArrayList<>();for(String s:strings)out.add(t(s));return out;}
    private List<String> translate(List<String> strings){List<String> out=new ArrayList<>();for(String s:strings)out.add(t(s));return out;}
    private void drawFolder(Canvas c)throws IOException{
        List<String> rows=new ArrayList<>();
        if("Msg_Drafts".equals(folder)&&page==Page.FOLDER&&hasJournal())rows.add(t("Unfinished message"));
        for(MessageRepository.Message m:visible){boolean isThread=page==Page.FOLDER&&"Msg_Inbox".equals(folder);String address=m.address==null||m.address.isEmpty()?t("No recipient"):m.address;
            String label=isThread?address:m.summary();if(label.isEmpty())label=address;
            rows.add((isThread?unread(m.thread):!m.read&&m.type==Telephony.Sms.MESSAGE_TYPE_INBOX)?"* "+label:label);
        }
        if(page==Page.FOLDER&&"Msg_Inbox".equals(folder)&&mmsCount()>0)rows.add(t("Multimedia messages")+" ("+mmsCount()+")");
        if(rows.isEmpty()){
            String text=loading?t("Please wait"):!problem.isEmpty()?problem:t("No messages");
            if("Msg_Inbox".equals(folder)&&repo.preferences.getInt("mms.pending",0)>0)text+="\nMultimedia messages preserved: "+repo.preferences.getInt("mms.pending",0)+". MMS viewing is unavailable.";
            ui.message(c,title(),text,0,t("More"),t("Back"));
        }else{
            ui.list(c,page==Page.THREAD?t("Messages"):title(),rows,selected,t("Open"),t("More"));
            // A selected message preview uses the same original typeface, clipped to one line.
            // The common original list occupies this area; preview is therefore on the reader only.
        }
    }
    private void drawRead(Canvas c)throws IOException{
        MessageRepository.Message m=message(messageId);if(m==null){ui.message(c,t("Messages"),t("Message no longer available"),0,t("OK"),t("Back"));return;}
        String header=(m.address==null?"":m.address)+"\n"+DateFormat.getDateTimeInstance(DateFormat.SHORT,DateFormat.SHORT).format(new Date(m.date))+"\n"+status(m)+"\n\n";
        ui.message(c,t("Text message"),header+(m.body==null?"":m.body),scroll,t("Reply"),t("More"));
    }
    @Override public boolean key(int key,int unicode,int repeat){
        if(destroyed)return false;
        if(sending||busy){if(key==BACK||key==END){ui.exit();return true;}return true;}
        if(page==Page.NUMBER||page==Page.BODY||page==Page.TEMPLATE_EDIT){
            SonyEditor editor=page==Page.NUMBER?number:body;
            if(key==LSK||key==SELECT){editor.commit();if(page==Page.NUMBER){if(MessageRules.recipient(number.text)==null)showNotice("Enter one phone number.",Page.NUMBER);else page=Page.BODY;}
                else if(page==Page.BODY){page=Page.ACTIONS;optionIndex=0;}
                else saveTemplate();ui.invalidate();return true;}
            if(key==RSK||key==BACK||key==END){if(page==Page.BODY){body.commit();page=Page.NUMBER;}else if(page==Page.TEMPLATE_EDIT){templates=repo.templates();page=Page.TEMPLATES;}else{saveEditorLocally();confirm="Save message to drafts?";returnPage=Page.NUMBER;page=Page.CONFIRM;}ui.invalidate();return true;}
            if(editor.key(key,unicode,repeat)){if(page!=Page.TEMPLATE_EDIT)saveEditorLocally();ui.invalidate();return true;}return true;
        }
        if(key==UP||key==DOWN){int delta=key==UP?-1:1;if(page==Page.READ||page==Page.NOTICE||page==Page.VOICEMAIL)scroll=Math.max(0,scroll+delta);
            else if(page==Page.OPTIONS)optionIndex=cycle(optionIndex,delta,options.size());else if(page==Page.SETUP)optionIndex=cycle(optionIndex,delta,3);else if(page==Page.ACTIONS)optionIndex=cycle(optionIndex,delta,5);
            else if(page==Page.TEMPLATES)selected=cycle(selected,delta,templates.size()+1);else selected=cycle(selected,delta,visible.size()+extraRows());ui.invalidate();return true;}
        if(page==Page.CONFIRM){if(key==SELECT||key==LSK)confirmYes();else if(key==RSK||key==BACK){if("Save message to drafts?".equals(confirm)){repo.clearJournal();number.set("");body.set("");draftId=-1;ui.exit();}else page=returnPage;}ui.invalidate();return true;}
        if(key==BACK||key==END){goBack();ui.invalidate();return true;}
        if(page==Page.NOTICE){if(key==LSK||key==RSK||key==SELECT){page=noticeReturn;scroll=0;}ui.invalidate();return true;}
        if(page==Page.SETUP){if(key==RSK){page=returnPage;}else if(key==LSK||key==SELECT){try{if(optionIndex==0)SmsAccess.requestRole(ui.activity);else if(optionIndex==1)SmsAccess.requestPermissions(ui.activity);else{registerObserver();refresh();page=returnPage;}}catch(RuntimeException e){showNotice(MessageRepository.explain(e),Page.SETUP);}}ui.invalidate();return true;}
        if(page==Page.OPTIONS){if(key==RSK)page=returnPage;else if(key==LSK||key==SELECT)option(options.get(optionIndex));ui.invalidate();return true;}
        if(page==Page.ACTIONS){if(key==RSK)page=Page.BODY;else if(key==LSK||key==SELECT)composerAction();ui.invalidate();return true;}
        if(page==Page.VOICEMAIL){if(key==LSK||key==SELECT){MessageRepository.async(()->{
            try{if(ui.activity.checkSelfPermission(android.Manifest.permission.READ_PHONE_STATE)==android.content.pm.PackageManager.PERMISSION_GRANTED){android.telephony.TelephonyManager phone=ui.activity.getSystemService(android.telephony.TelephonyManager.class);if(phone!=null){String value=phone.getVoiceMailNumber();if(value!=null)return value;}}}catch(SecurityException ignored){}return "";
        },(value,error)->{if(destroyed)return;Bundle args=new Bundle();args.putString("number",value==null?"":value);ui.open("Dial",args);});}else if(key==RSK)ui.exit();return true;}
        if(page==Page.TEMPLATES){if(key==RSK)ui.exit();else if(key==LSK||key==SELECT){if(selected==0){body.set("");page=Page.TEMPLATE_EDIT;}else{options.clear();Collections.addAll(options,"Use template","Delete template");returnPage=Page.TEMPLATES;optionIndex=0;page=Page.OPTIONS;}}ui.invalidate();return true;}
        if(page==Page.READ){if(key==LSK||key==SELECT)reply(false);else if(key==RSK||key==MENU)showOptions();else if(key==CLEAR)askDelete();ui.invalidate();return true;}
        if(page==Page.FOLDER||page==Page.THREAD){boolean empty=visible.isEmpty()&&extraRows()==0;if(key==RSK&&empty)goBack();else if(key==RSK||key==MENU)showOptions();else if(key==SELECT||key==LSK){if(empty)showOptions();else openSelected();}else if(key==CLEAR){MessageRepository.Message m=selectedMessage();if(m!=null){messageId=m.id;askDelete();}}ui.invalidate();return true;}
        return true;
    }
    private static int cycle(int value,int delta,int count){return count<=0?0:(value+delta+count)%count;}
    private boolean hasJournal(){return !repo.preferences.getString("draft.address","").isEmpty()||!repo.preferences.getString("draft.body","").isEmpty();}
    private int mmsCount(){return repo.preferences.getInt("mms.pending",0);}
    private int extraRows(){return page!=Page.FOLDER?0:"Msg_Drafts".equals(folder)&&hasJournal()?1:"Msg_Inbox".equals(folder)&&mmsCount()>0?1:0;}
    private void restoreJournal(){number.set(repo.preferences.getString("draft.address",""));body.set(repo.preferences.getString("draft.body",""));draftId=repo.preferences.getLong("draft.id",-1);}
    private boolean isComposing(){return page==Page.NUMBER||page==Page.BODY||page==Page.ACTIONS||page==Page.CONFIRM&&"Save message to drafts?".equals(confirm)||page==Page.NOTICE&&(noticeReturn==Page.NUMBER||noticeReturn==Page.BODY||noticeReturn==Page.ACTIONS);}
    private void saveEditorLocally(){if(isComposing()&&!sending)repo.journal(number.text,body.text,draftId);}
    private MessageRepository.Message selectedMessage(){int index=selected-(page==Page.FOLDER&&"Msg_Drafts".equals(folder)&&hasJournal()?1:0);return index>=0&&index<visible.size()?visible.get(index):null;}
    private void openSelected(){
        if(page==Page.FOLDER&&"Msg_Drafts".equals(folder)&&hasJournal()&&selected==0){restoreJournal();page=Page.NUMBER;return;}
        if(page==Page.FOLDER&&"Msg_Inbox".equals(folder)&&mmsCount()>0&&selected==visible.size()){showNotice("Multimedia messages preserved: "+mmsCount()+".\nMMS downloading and viewing are unavailable.",Page.FOLDER);return;}
        MessageRepository.Message m=selectedMessage();if(m==null)return;
        if(m.type==Telephony.Sms.MESSAGE_TYPE_DRAFT){number.set(m.address);body.set(m.body);draftId=m.id;page=Page.NUMBER;saveEditorLocally();}
        else if(page==Page.FOLDER&&"Msg_Inbox".equals(folder)){threadId=m.thread;page=Page.THREAD;selected=0;rebuild();}
        else {messageId=m.id;page=Page.READ;scroll=0;markRead(m);}
    }
    private void markRead(MessageRepository.Message m){if(m.read||m.type!=Telephony.Sms.MESSAGE_TYPE_INBOX||!SmsAccess.isDefault(ui.activity))return;
        MessageRepository.async(()->{repo.markRead(m.id);return true;},(ok,error)->{if(destroyed)return;if(error==null){m.read=true;ui.invalidate();}else problem=error;});}
    private void showOptions(){
        options.clear();returnPage=page;returnSelection=selected;optionIndex=0;
        if(page==Page.READ){MessageRepository.Message m=message(messageId);if(m!=null){Collections.addAll(options,"Reply","Forward",m.saved?"Remove from saved":"Save message","Delete");if(m.type==Telephony.Sms.MESSAGE_TYPE_FAILED)options.add("Edit and resend");}}
        else {Collections.addAll(options,"Write new","Refresh");if("Msg_Drafts".equals(folder)&&hasJournal())options.add("Discard unfinished message");if(page==Page.THREAD)options.add("Back");}
        Collections.addAll(options,"SMS setup","Back");page=Page.OPTIONS;
    }
    private void option(String action){
        switch(action){
            case "Reply":page=returnPage;reply(false);break;
            case "Forward":page=returnPage;reply(true);break;
            case "Delete":page=returnPage;askDelete();break;
            case "Edit and resend":{MessageRepository.Message m=message(messageId);if(m!=null){number.set(m.address);body.set(m.body);draftId=-1;page=Page.BODY;saveEditorLocally();}break;}
            case "Save message":case "Remove from saved":{MessageRepository.Message m=message(messageId);if(m!=null){boolean save="Save message".equals(action);MessageRepository.async(()->{repo.saveItem(m.id,save);return true;},(ok,error)->{if(destroyed)return;if(error!=null)showNotice(error,Page.READ);else{m.saved=save;page=Page.READ;ui.invalidate();}});}break;}
            case "Write new":repo.archiveJournal();number.set("");body.set("");draftId=-1;page=Page.NUMBER;break;
            case "Refresh":page=returnPage;registerObserver();refresh();break;
            case "SMS setup":page=Page.SETUP;optionIndex=0;break;
            case "Discard unfinished message":confirm="Discard unfinished message?";page=Page.CONFIRM;break;
            case "Use template":repo.archiveJournal();body.set(templates.get(selected-1));number.set("");draftId=-1;page=Page.NUMBER;saveEditorLocally();break;
            case "Delete template":confirm="Delete template?";returnPage=Page.TEMPLATES;page=Page.CONFIRM;break;
            default:page=returnPage;break;
        }
    }
    private void reply(boolean forward){MessageRepository.Message m=message(messageId);if(m==null)return;repo.archiveJournal();number.set(forward?"":m.address);body.set(forward?m.body:"");draftId=-1;page=forward?Page.NUMBER:Page.BODY;saveEditorLocally();}
    private void askDelete(){MessageRepository.Message m=message(messageId);if(m==null)return;returnPage=page;confirm=m.type==Telephony.Sms.MESSAGE_TYPE_OUTBOX||m.type==Telephony.Sms.MESSAGE_TYPE_QUEUED?"Delete message? Sending cannot be canceled.":"Delete message?";page=Page.CONFIRM;}
    private void confirmYes(){
        if("Save message to drafts?".equals(confirm)){persistDraft(true);return;}
        if("Discard unfinished message?".equals(confirm)){long local=repo.preferences.getLong("draft.id",-1);if(local<-1)repo.deleteLocal(local);repo.clearJournal();page=returnPage;selected=0;refresh();return;}
        if("Delete template?".equals(confirm)){repo.deleteTemplate(selected-1);templates=repo.templates();selected=Math.min(selected,templates.size());page=Page.TEMPLATES;return;}
        final long id=messageId;final int deleteSession=session;busy=true;MessageRepository.async(()->{repo.delete(id);return true;},(ok,error)->{busy=false;if(destroyed||session!=deleteSession)return;if(error!=null)showNotice(error,returnPage);else{page=threadId>0&&"Msg_Inbox".equals(folder)?Page.THREAD:Page.FOLDER;messageId=-1;refresh();}ui.invalidate();});
    }
    private void composerAction(){switch(optionIndex){case 0:send();break;case 1:page=Page.NUMBER;break;case 2:page=Page.BODY;break;case 3:persistDraft(false);break;case 4:saveTemplate();break;default:break;}}
    private void send(){
        if(!MessageRules.canSend(number.text,body.text)){showNotice("Enter one phone number and a message.",Page.ACTIONS);return;}
        if(!SmsAccess.canSend(ui.activity)){returnPage=Page.ACTIONS;optionIndex=0;page=Page.SETUP;return;}
        final String address=number.text,content=body.text;final long previousDraft=draftId;final int sendSession=session;sending=true;notice="Sending…";noticeReturn=Page.ACTIONS;page=Page.NOTICE;
        MessageRepository.async(()->repo.send(address,content,previousDraft),(id,error)->{
            sending=false;if(destroyed)return;if(sendSession!=session){refresh();return;}
            if(error!=null){showNotice(error+"\nCheck Outbox before retrying.",Page.ACTIONS);}
            else{number.set("");body.set("");draftId=-1;folder="Msg_Outbox";page=Page.FOLDER;selected=0;refresh();}
            ui.invalidate();
        });
    }
    private void persistDraft(boolean exit){
        repo.journal(number.text,body.text,draftId);
        if(!SmsAccess.isDefault(ui.activity)){if(exit)ui.exit();else showNotice("Draft saved on this device. Set as default SMS app to store it in SMS Drafts.",Page.ACTIONS);return;}
        final String address=number.text,content=body.text;final long previous=draftId;final int draftSession=session;busy=true;
        MessageRepository.async(()->repo.saveDraft(address,content,previous),(id,error)->{busy=false;if(destroyed||draftSession!=session)return;if(error!=null){showNotice("Draft kept on this device. "+error,Page.ACTIONS);}
            else{draftId=id;repo.journal(address,content,id);if(exit){ui.exit();}else{folder="Msg_Drafts";page=Page.FOLDER;repo.clearJournal();number.set("");body.set("");draftId=-1;selected=0;refresh();}}ui.invalidate();});
    }
    private void saveTemplate(){if(body.text.trim().isEmpty()){showNotice("Enter template text.",page);return;}Page previous=page;
        try{repo.saveTemplate(body.text);templates=repo.templates();if(previous==Page.TEMPLATE_EDIT){page=Page.TEMPLATES;selected=templates.size();body.set("");}else showNotice("Template saved.",Page.ACTIONS);}catch(RuntimeException e){showNotice(MessageRepository.explain(e),previous);}}
    private void showNotice(String text,Page back){notice=text;noticeReturn=back;page=Page.NOTICE;scroll=0;ui.invalidate();}
    private void goBack(){switch(page){case THREAD:page=Page.FOLDER;selected=0;rebuild();break;case READ:page=threadId>0&&"Msg_Inbox".equals(folder)?Page.THREAD:Page.FOLDER;scroll=0;rebuild();break;case ACTIONS:page=Page.BODY;break;case OPTIONS:case SETUP:page=returnPage;selected=returnSelection;break;case NOTICE:page=noticeReturn;scroll=0;break;default:ui.exit();}}
    @Override public void activityResult(int request,int result,Intent data){if(request==SmsAccess.ROLE_REQUEST){registerObserver();refresh();ui.invalidate();}}
    @Override public void permissionResult(int request,String[] permissions,int[] grants){if(request==SmsAccess.PERMISSION_REQUEST){registerObserver();refresh();ui.invalidate();}}
    @Override public Bundle save(){saveEditorLocally();Bundle state=new Bundle();state.putString("folder",folder);state.putString("page",page.name());state.putBundle("number",number.save());state.putBundle("body",body.save());state.putLong("draft_id",draftId);state.putLong("message_id",messageId);state.putLong("thread_id",threadId);state.putInt("selected",selected);state.putInt("scroll",scroll);return state;}
    @Override public void restore(Bundle state){if(state==null)return;folder=state.getString("folder","Msg_Inbox");number.restore(state.getBundle("number"));body.restore(state.getBundle("body"));draftId=state.getLong("draft_id",-1);messageId=state.getLong("message_id",-1);threadId=state.getLong("thread_id",-1);selected=state.getInt("selected");scroll=state.getInt("scroll");try{page=Page.valueOf(state.getString("page","FOLDER"));}catch(IllegalArgumentException e){page=Page.FOLDER;}if(page==Page.OPTIONS||page==Page.NOTICE||page==Page.CONFIRM||page==Page.SETUP)page=Page.FOLDER;templates=repo.templates();refresh();}
}
