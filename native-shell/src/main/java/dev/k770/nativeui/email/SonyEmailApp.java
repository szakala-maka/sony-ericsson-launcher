package dev.k770.nativeui.email;

import android.graphics.Canvas;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import dev.k770.nativeui.OriginalSymbolPalette;
import dev.k770.nativeui.SonyApp;
import dev.k770.nativeui.SonyEditor;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.*;

/** Native Email, private local folders and explicitly confirmed mail transport. */
public final class SonyEmailApp implements SonyApp {
    private enum Page {HOME,SETUP,ACCOUNTS,ACCOUNT,ACCOUNT_OPTIONS,ADVANCED,TYPE,TLS,EDIT,COMPOSE,BODY,MORE,SYMBOLS,FOLDER,READ,MESSAGE_OPTIONS,EXIT,DELETE_ACCOUNT,DELETE_MESSAGE,SEND_CONFIRM,SYNC_CONFIRM,NOTICE,BUSY}
    public static final String[] ENTRIES={"Msg_Email_WriteNew","Msg_Email_Inbox","Msg_Email_Drafts","Msg_Email_Outbox","Msg_Email_SentItems","Msg_Email_SavedItems","Msg_Email_AutoConfig","Msg_Email_Settings","Msg_Email_Debug"};
    private static final String[] HOME={"Write new","Inbox","Drafts","Outbox","Sent email","Saved email","Settings"};
    private static final String[] FIELDS={"Setup instructions","Account name","Email alert","Connect using","Email address","Connection type","Incoming server","Username","Password","Outgoing server","Advanced settings"};
    private static final String[] ADVANCED={"Your name","Incoming port","Outgoing port","Outgoing username","Outgoing password","Outgoing TLS"};
    private final SonyUi ui;
    private final SonyEditor editor=new SonyEditor();
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ThreadPoolExecutor worker=new ThreadPoolExecutor(1,1,0,TimeUnit.MILLISECONDS,new ArrayBlockingQueue<Runnable>(2),r->{Thread t=new Thread(r,"sony-email");t.setDaemon(true);return t;});
    private EmailStore store;private EmailEngine engine;
    private EmailData data=new EmailData();
    private EmailData.Account accountEdit;
    private EmailData.Message compose;
    private EmailData.Folder folder=EmailData.Folder.INBOX;
    private Page page=Page.HOME,noticeReturn=Page.HOME,busyReturn=Page.HOME,editReturn=Page.ACCOUNT,moreReturn=Page.BODY;
    private String incomingBody="",incomingAddress="";
    private String notice="",messageId="",accountId="",editField="",pendingEntry="";
    private int row,accountRow,fieldRow,advancedRow,messageRow,composeRow,option,symbol,scroll,epoch;
    private boolean active,destroyed,readOnly,passwordChanged,smtpPasswordChanged;
    private Future<?> pending;private EmailTransport.Cancellation cancellation;
    public SonyEmailApp(SonyUi ui){this.ui=ui;}
    @Override public String appId(){return "email";}
    @Override public boolean open(String id,Bundle arguments){
        if(!"Messaging_Email".equals(id)&&!Arrays.asList(ENTRIES).contains(id))return false;
        if(destroyed)return false;
        pause();compose=null;editor.set("");editField="";messageId=accountId="";accountRow=0;
        incomingBody="Msg_Email_WriteNew".equals(id)&&arguments!=null?bounded(arguments.getString("body",""),EmailData.MAX_BODY):"";
        incomingAddress="";
        if("Msg_Email_WriteNew".equals(id)&&arguments!=null&&arguments.containsKey("to"))
            try{incomingAddress=EmailData.mailbox(arguments.getString("to",""));}catch(IOException ignored){}
        active=true;pendingEntry=id;page=Page.HOME;load();return true;
    }
    @Override public void resume(){if(!active&&!destroyed){active=true;load();}}
    @Override public void pause(){
        active=false;cancel();
        if(page==Page.BUSY)page=busyReturn;
        if(page==Page.NOTICE&&noticeReturn==Page.SYMBOLS&&accountEdit==null)page=Page.SYMBOLS;
        if(page==Page.SEND_CONFIRM||page==Page.SYNC_CONFIRM||page==Page.DELETE_MESSAGE)page=Page.FOLDER;
        if(page==Page.DELETE_ACCOUNT)page=Page.ACCOUNTS;
        if(accountEdit!=null){
            accountEdit=null;editor.set("");editField="";page=Page.ACCOUNTS;
        }
        data=new EmailData();
    }
    @Override public void destroy(){destroyed=true;pause();worker.shutdownNow();main.removeCallbacksAndMessages(null);data=new EmailData();compose=null;}
    private void leave(){pause();ui.exit();}
    private void cancel(){epoch++;if(cancellation!=null)cancellation.cancel();cancellation=null;if(pending!=null)pending.cancel(true);pending=null;worker.purge();}
    private String t(String text){try{return ui.text(text);}catch(IOException missing){return text;}}
    private List<String> translated(String[] labels){return translated(Arrays.asList(labels));}
    private List<String> translated(List<String> labels){List<String> out=new ArrayList<>();for(String s:labels)out.add(t(s));return out;}
    private String folderName(){return HOME[folder.ordinal()+1];}
    private EmailData.Account account(){return data.account(accountId);}
    private EmailData.Message message(){return data.message(messageId);}
    private List<EmailData.Message> messages(){List<EmailData.Message> out=new ArrayList<>();for(EmailData.Message m:data.messages)if(m.folder==folder&&m.account.equals(data.selected))out.add(m);out.sort((a,b)->Long.compare(b.date,a.date));return out;}
    private void show(String text,Page back){notice=text;noticeReturn=back;page=Page.NOTICE;scroll=0;}
    private boolean isSecret(){return editField.equals("Password")||editField.equals("Outgoing password");}
    private interface Work {EmailData apply(EmailData d,EmailTransport.Cancellation cancel)throws IOException;}
    private void job(Work operation,Page destination){
        if(destroyed)return;cancel();final int generation=epoch;final Page failureReturn=page==Page.BUSY?busyReturn:page;busyReturn=destination;page=Page.BUSY;final EmailTransport.Cancellation stop=new EmailTransport.Cancellation();cancellation=stop;
        try{pending=worker.submit(()->{
            EmailData result=null;String error=null;
            try{if(store==null){store=new EmailStore(ui.activity);engine=new EmailEngine(store,new EmailTransport());}EmailData d=engine.load();stop.check();result=operation.apply(d,stop);}
            catch(IOException failure){error=failure.getMessage()==null?"Mail operation failed.":failure.getMessage();}
            catch(RuntimeException failure){error="Mail operation failed. Existing data was preserved.";}
            if(error!=null&&engine!=null)try{result=engine.load();}catch(IOException|RuntimeException unavailable){result=null;}
            // Only presence markers cross back to the UI. Merge unchanged secrets on the worker.
            if(result!=null)for(EmailData.Account a:result.accounts){
                if(!a.password.isEmpty())a.password="********";
                if(!a.smtpPassword.isEmpty())a.smtpPassword="********";
            }
            final EmailData ready=result;final String failed=error;
            main.post(()->{if(destroyed||!active||generation!=epoch)return;pending=null;cancellation=null;
                if(ready!=null){data=ready;readOnly=false;}else{data=new EmailData();readOnly=true;}
                if(failed==null&&destination==Page.ACCOUNTS&&accountEdit!=null){
                    accountRow=data.accounts.indexOf(data.account(accountEdit.id))+1;accountEdit=null;
                }
                if(failed==null&&(destination==Page.FOLDER||destination==Page.SEND_CONFIRM))compose=null;
                if(failed!=null){pendingEntry="";Page back=failureReturn==Page.SEND_CONFIRM||failureReturn==Page.SYNC_CONFIRM?Page.FOLDER:failureReturn;show(failed,back==Page.BUSY?Page.HOME:back);}
                else{page=destination;clamp();if(!pendingEntry.isEmpty()){String entry=pendingEntry;pendingEntry="";entry(entry);}}ui.invalidate();
            });
        });}
        catch(RejectedExecutionException full){show("Mail worker is busy. Try again.",destination);}ui.invalidate();
    }
    private void load(){Page destination=page==Page.BUSY?busyReturn:page;job((d,c)->d,destination);}
    private void change(Work operation,Page destination){if(readOnly){show("Protected mail could not be loaded. Existing data was preserved.",Page.HOME);return;}job((d,c)->{EmailData result=operation.apply(d,c);c.check();store.save(result);return result;},destination);}
    private void entry(String id){
        row=messageRow=option=scroll=0;
        switch(id){
            case "Msg_Email_WriteNew":
                newMessage();
                if(compose!=null){compose.body=incomingBody;compose.to=incomingAddress;}
                incomingAddress=incomingBody="";break;
            case "Msg_Email_Inbox":openFolder(EmailData.Folder.INBOX);break;
            case "Msg_Email_Drafts":openFolder(EmailData.Folder.DRAFTS);break;
            case "Msg_Email_Outbox":openFolder(EmailData.Folder.OUTBOX);break;
            case "Msg_Email_SentItems":openFolder(EmailData.Folder.SENT);break;
            case "Msg_Email_SavedItems":openFolder(EmailData.Folder.SAVED);break;
            case "Msg_Email_Settings":page=Page.ACCOUNTS;break;
            case "Msg_Email_AutoConfig":page=Page.ACCOUNTS;show("Enter your provider's server settings in New account. Saving an account does not connect to a server.",Page.ACCOUNTS);break;
            case "Msg_Email_Debug":show("Local accounts: "+data.accounts.size()+"\nLocal messages: "+data.messages.size()+"\nNo diagnostic connection is performed.",Page.HOME);break;
            default:page=Page.HOME;
        }
    }
    private void openFolder(EmailData.Folder next){folder=next;messageRow=0;page=Page.FOLDER;}
    private void newMessage(){if(data.active()==null){page=Page.SETUP;return;}compose=new EmailData.Message();compose.account=data.selected;compose.from=data.active().address;composeRow=0;page=Page.COMPOSE;}
    private void clamp(){if(page==Page.BUSY)return;row=Math.max(0,Math.min(row,HOME.length-1));accountRow=Math.max(0,Math.min(accountRow,data.accounts.size()));messageRow=Math.max(0,Math.min(messageRow,Math.max(0,messages().size()-1)));if((page==Page.READ||page==Page.MESSAGE_OPTIONS||page==Page.DELETE_MESSAGE||page==Page.SEND_CONFIRM)&&message()==null)page=Page.FOLDER;if(page==Page.MESSAGE_OPTIONS)option=bound(option,messageOptions().size());if((page==Page.COMPOSE||page==Page.BODY||page==Page.EXIT)&&compose==null)page=Page.HOME;if((page==Page.ACCOUNT||page==Page.ADVANCED||page==Page.TYPE||page==Page.TLS)&&accountEdit==null)page=Page.ACCOUNTS;}
    private List<String> accountValues(){return Arrays.asList("Read this first. You can",accountEdit.name,"Message alert 1","Android connection",accountEdit.address,accountEdit.pop3?"POP3":"IMAP4",accountEdit.incoming,accountEdit.username,accountEdit.password.isEmpty()?"":"********",accountEdit.outgoing,"");}
    private List<String> advancedValues(){return Arrays.asList(accountEdit.displayName,""+accountEdit.incomingPort,""+accountEdit.smtpPort,accountEdit.smtpUsername,accountEdit.smtpPassword.isEmpty()?"":"********",accountEdit.smtpStartTls?"STARTTLS":"TLS");}
    private List<String> composeValues(){return Arrays.asList(compose.to,compose.cc,compose.subject,compose.body);}
    private List<String> moreOptions(){if(moreReturn==Page.EDIT&&editReturn!=Page.COMPOSE)return Arrays.asList("Add symbol","Continue writing");return moreReturn==Page.BODY||moreReturn==Page.EDIT?Arrays.asList("Add symbol","Save message","Continue writing"):Arrays.asList("Send","Save message","Add symbol");}
    private List<String> messageOptions(){EmailData.Message m=message();List<String> choices=new ArrayList<>();choices.add("Reply");choices.add("Forward");if(m!=null&&(m.folder==EmailData.Folder.DRAFTS||m.folder==EmailData.Folder.OUTBOX&&m.delivery==EmailData.Delivery.READY))choices.add("Edit");if(m!=null&&m.folder==EmailData.Folder.OUTBOX&&m.delivery==EmailData.Delivery.READY)choices.add("Send");choices.add("Save message");choices.add("Information");choices.add("Delete");if(folder==EmailData.Folder.INBOX)choices.add("Send&rec");return choices;}
    private void drawFolder(Canvas c)throws IOException {
        List<EmailData.Message> list=messages();
        List<String> people=new ArrayList<>(),subjects=new ArrayList<>();
        List<Boolean> unread=new ArrayList<>();
        for(EmailData.Message m:list){
            boolean inbox=folder==EmailData.Folder.INBOX;
            String person=inbox?m.from:m.to;
            people.add(inbox&&person.trim().isEmpty()?t("Unknown sender"):person);
            subjects.add(m.subject.isEmpty()?t("No subject"):m.subject);
            unread.add(inbox&&!m.read);
        }
        String title=t(folderName())+" ("+list.size()+") "+(list.isEmpty()?0:messageRow+1);
        ui.emailFolder(c,title,subjects,people,unread,messageRow,
            t(list.isEmpty()?"Send&rec":folder==EmailData.Folder.DRAFTS?"Edit":"View"),t(list.isEmpty()?"Accounts":"More"));
    }
    @Override public void draw(Canvas c)throws IOException {
        clamp();switch(page){
            case SETUP:ui.message(c,t("Email"),"Setup required.\nSet up now?",0,t("Yes"),t("No"));break;
            case HOME:ui.list(c,t("Email"),translated(HOME),row,t("Select"),t("Info"));break;
            case ACCOUNTS:{List<String> rows=new ArrayList<>();rows.add(t("New account"));for(EmailData.Account a:data.accounts)rows.add((a.id.equals(data.selected)?"• ":"")+a.name);ui.list(c,t("Account settings"),rows,accountRow,t(accountRow==0?"Add":"Select"),t(accountRow==0?"Info":"More"));break;}
            case ACCOUNT:ui.settingsPairs(c,t("Settings")+" - "+accountEdit.name,translated(FIELDS),accountValues(),fieldRow,t(fieldRow==0?"View":"Edit"),t("Info"));break;
            case ADVANCED:ui.settingsPairs(c,t("Advanced settings"),translated(ADVANCED),advancedValues(),advancedRow,t("Edit"),t("Back"));break;
            case TYPE:ui.list(c,t("Connection type"),Arrays.asList("POP3","IMAP4"),option,t("Select"),t("Back"));break;
            case TLS:ui.list(c,t("Outgoing TLS"),Arrays.asList("TLS","STARTTLS"),option,t("Select"),t("Back"));break;
            case ACCOUNT_OPTIONS:ui.popup(c,t("Accounts"),translated(new String[]{"Edit account","Delete account","New account"}),option,null,t("Select"),t("Back"));break;
            case COMPOSE:ui.settingsPairs(c,t("Write new"),translated(new String[]{"To:","Cc:","Subject:","Text:"}),composeValues(),composeRow,t("Edit"),t("More"));break;
            case EDIT:ui.emailFieldEditor(c,t(editField)+":",editor,t("OK"),t("More"),isSecret());break;
            case BODY:ui.messageEditor(c,editor,t("Continue"),t("More"));break;
            case MORE:if(moreReturn==Page.BODY)ui.messageEditor(c,editor,t("Continue"),t("More"));else if(moreReturn==Page.EDIT)ui.emailFieldEditor(c,t(editField)+":",editor,t("OK"),t("More"),isSecret());ui.messageMore(c,translated(moreOptions()),option,t("Select"),t("Back"));break;
            case SYMBOLS:ui.symbolPalette(c,symbol,t("Insert"),t("Back"));break;
            case FOLDER:drawFolder(c);break;
            case READ:ui.message(c,message().subject.isEmpty()?t("No subject"):message().subject,reader(),scroll,t("More"),t("Back"));break;
            case MESSAGE_OPTIONS:ui.popup(c,t("More"),translated(messageOptions()),option,null,t("Select"),t("Back"));break;
            case EXIT:ui.messageExit(c,option,t("Select"),t("Back"));break;
            case DELETE_ACCOUNT:ui.message(c,t("Email"),t("Delete account?")+"\n"+(account()==null?"":account().name)+"\nLocal messages for this account will also be deleted.",0,t("Yes"),t("No"));break;
            case DELETE_MESSAGE:ui.message(c,t("Email"),t("Delete message?")+"\n"+message().subject+"\nThis removes the local copy.",0,t("Yes"),t("No"));break;
            case SEND_CONFIRM:ui.message(c,t("Send"),sendPrompt(),scroll,t("Send"),t("Cancel"));break;
            case SYNC_CONFIRM:ui.message(c,t("Send&rec"),syncPrompt(),scroll,t("Receive"),t("Cancel"));break;
            case NOTICE:ui.message(c,t("Email"),notice,scroll,t("OK"),t("Back"));break;
            case BUSY:ui.message(c,t("Email"),t("Please wait"),0,"",t("Cancel"));break;
        }
    }
    private String reader(){EmailData.Message m=message();return t("From:")+" "+m.from+"\n"+t("To:")+" "+m.to+(m.cc.isEmpty()?"":"\nCc: "+m.cc)+"\n\n"+m.body+(m.attachments==0?"":"\n\nAttachments: "+m.attachments+" (not downloaded separately)")+(m.delivery==EmailData.Delivery.UNKNOWN?"\n\nSend result unknown. Check before sending another copy.":"");}
    private String sendPrompt(){EmailData.Message m=message();EmailData.Account a=m==null?null:data.account(m.account);return a==null?"Select an account first.":"Send this email?\nFrom: "+a.address+"\nTo: "+m.to+(m.cc.isEmpty()?"":"\nCc: "+m.cc)+"\nSubject: "+m.subject+"\nServer: "+a.outgoing+":"+a.smtpPort+"\nVerified "+(a.smtpStartTls?"STARTTLS":"TLS")+". Android's Internet access is used.";}
    private String syncPrompt(){EmailData.Account a=data.active();return a==null?"Select an account first.":"Receive the latest 30 messages?\n"+a.address+"\n"+a.incoming+":"+a.incomingPort+"\nVerified TLS. Android's Internet access is used. Outgoing mail requires its own Send confirmation.";}
    @Override public boolean key(int key,int unicode,int repeat){
        if(destroyed||!active)return false;clamp();boolean accept=key==SELECT||key==LSK,back=key==BACK||key==END;
        if(accept&&repeat>0)return true;
        if(page==Page.BUSY){if(back||key==RSK){cancel();pendingEntry="";page=busyReturn==Page.SEND_CONFIRM?Page.FOLDER:busyReturn;load();}return true;}
        if(page==Page.EDIT||page==Page.BODY){if(back){if(page==Page.BODY){commitEditor();page=Page.EXIT;option=0;}else{
            editor.set("");editField="";
            if(editReturn==Page.ACCOUNT&&fieldRow==0&&accountEdit!=null&&accountEdit.name.isEmpty()){accountEdit=null;page=Page.ACCOUNTS;}
            else page=editReturn;
        }}else if(key==RSK||key==MENU){moreReturn=page;page=Page.MORE;option=0;}else if(accept){try{commitEditor();page=page==Page.BODY?Page.COMPOSE:editReturn;}catch(IllegalArgumentException invalid){show("Enter a port from 1 to 65535.",Page.EDIT);}}else editor.key(key,unicode,repeat);ui.invalidate();return true;}
        if(page==Page.SYMBOLS){if(back||key==RSK)page=moreReturn;else if(key==LEFT)symbol=Math.max(0,symbol-1);else if(key==RIGHT)symbol=Math.min(48,symbol+1);else if(key==UP)symbol=Math.max(0,symbol-7);else if(key==DOWN)symbol=Math.min(48,symbol+7);else if(accept){String s=OriginalSymbolPalette.plainText(symbol);if(s==null)show("This original pictogram has no verified email text encoding.",Page.SYMBOLS);else{editor.insertText(s);page=moreReturn;}}ui.invalidate();return true;}
        if(page==Page.NOTICE){if(accept||back||key==RSK){page=noticeReturn;if(page==Page.SEND_CONFIRM||page==Page.SYNC_CONFIRM)page=Page.FOLDER;}else if(key==UP)scroll=Math.max(0,scroll-1);else if(key==DOWN)scroll=Math.min(5000,scroll+1);ui.invalidate();return true;}
        if(page==Page.READ){if(back||key==RSK)page=Page.FOLDER;else if(accept||key==MENU){page=Page.MESSAGE_OPTIONS;option=0;}else if(key==UP)scroll=Math.max(0,scroll-1);else if(key==DOWN)scroll=Math.min(5000,scroll+1);ui.invalidate();return true;}
        if(page==Page.SEND_CONFIRM||page==Page.SYNC_CONFIRM){if(back||key==RSK)page=Page.FOLDER;else if(key==UP)scroll=Math.max(0,scroll-1);else if(key==DOWN)scroll=Math.min(5000,scroll+1);else if(accept){if(page==Page.SEND_CONFIRM){String id=messageId;job((d,c)->engine.send(id,c),Page.FOLDER);}else{String id=data.selected;job((d,c)->engine.sync(id,c),Page.FOLDER);}}ui.invalidate();return true;}
        if(page==Page.DELETE_ACCOUNT||page==Page.DELETE_MESSAGE){if(back||key==RSK)page=page==Page.DELETE_ACCOUNT?Page.ACCOUNTS:Page.FOLDER;else if(accept){if(page==Page.DELETE_ACCOUNT){String id=accountId;change((d,c)->{d.accounts.removeIf(a->a.id.equals(id));d.messages.removeIf(m->m.account.equals(id));if(d.selected.equals(id))d.selected=d.accounts.isEmpty()?"":d.accounts.get(0).id;return d;},Page.ACCOUNTS);}else{String id=messageId;change((d,c)->{d.messages.removeIf(m->m.id.equals(id));return d;},Page.FOLDER);}}ui.invalidate();return true;}
        if(key==UP||key==DOWN){int delta=key==UP?-1:1;switch(page){case HOME:row=bound(row+delta,HOME.length);break;case ACCOUNTS:accountRow=bound(accountRow+delta,data.accounts.size()+1);break;case ACCOUNT:fieldRow=bound(fieldRow+delta,FIELDS.length);break;case ADVANCED:advancedRow=bound(advancedRow+delta,ADVANCED.length);break;case COMPOSE:composeRow=bound(composeRow+delta,4);break;case FOLDER:messageRow=bound(messageRow+delta,messages().size());break;case ACCOUNT_OPTIONS:option=bound(option+delta,3);break;case MESSAGE_OPTIONS:option=bound(option+delta,messageOptions().size());break;case MORE:option=bound(option+delta,moreOptions().size());break;case EXIT:option=bound(option+delta,3);break;case TYPE:case TLS:option=bound(option+delta,2);break;default:break;}ui.invalidate();return true;}
        if(back){navigateBack();ui.invalidate();return true;}
        if(key==RSK||key==MENU){switch(page){case SETUP:page=Page.HOME;break;case HOME:show(accountInfo(),Page.HOME);break;case ACCOUNTS:if(accountRow==0)show(accountInfo(),Page.ACCOUNTS);else{accountId=data.accounts.get(accountRow-1).id;page=Page.ACCOUNT_OPTIONS;option=0;}break;case ACCOUNT:show(accountInfo(),Page.ACCOUNT);break;case ADVANCED:page=Page.ACCOUNT;break;case COMPOSE:moreReturn=Page.COMPOSE;page=Page.MORE;option=0;break;case FOLDER:if(messages().isEmpty())page=Page.ACCOUNTS;else{messageId=messages().get(messageRow).id;page=Page.MESSAGE_OPTIONS;option=0;}break;case MORE:page=moreReturn;break;case ACCOUNT_OPTIONS:page=Page.ACCOUNTS;break;case MESSAGE_OPTIONS:page=Page.FOLDER;break;case EXIT:page=Page.COMPOSE;break;case TYPE:page=Page.ACCOUNT;break;case TLS:page=Page.ADVANCED;break;default:break;}ui.invalidate();return true;}
        if(accept){select();ui.invalidate();return true;}return false;
    }
    private static int bound(int n,int size){return Math.max(0,Math.min(n,Math.max(0,size-1)));}
    private void navigateBack(){switch(page){case HOME:leave();break;case ACCOUNTS:page=Page.HOME;break;case ACCOUNT:saveAccount();break;case ADVANCED:case TYPE:page=Page.ACCOUNT;break;case TLS:page=Page.ADVANCED;break;case COMPOSE:page=Page.EXIT;option=0;break;case ACCOUNT_OPTIONS:page=Page.ACCOUNTS;break;case MESSAGE_OPTIONS:page=Page.FOLDER;break;case MORE:page=moreReturn;break;case EXIT:page=Page.COMPOSE;break;default:page=Page.HOME;}}
    private void select(){switch(page){
        case SETUP:createAccount();break;case HOME:if(row==0)newMessage();else if(row==6)page=Page.ACCOUNTS;else openFolder(EmailData.Folder.values()[row-1]);break;
        case ACCOUNTS:if(accountRow==0)createAccount();else{String id=data.accounts.get(accountRow-1).id;change((d,c)->{d.selected=id;return d;},Page.HOME);}break;
        case ACCOUNT_OPTIONS:if(option==2)createAccount();else if(option==1)page=Page.DELETE_ACCOUNT;else{EmailData.Account a=account();if(a!=null){passwordChanged=smtpPasswordChanged=false;accountEdit=a.copy();fieldRow=0;page=Page.ACCOUNT;}}break;
        case ACCOUNT:editAccountField();break;
        case ADVANCED:if(advancedRow==5){option=accountEdit.smtpStartTls?1:0;page=Page.TLS;}else startEdit(ADVANCED[advancedRow],advancedValues().get(advancedRow),Page.ADVANCED);break;
        case TYPE:accountEdit.pop3=option==0;accountEdit.incomingPort=accountEdit.pop3?995:993;page=Page.ACCOUNT;break;
        case TLS:accountEdit.smtpStartTls=option==1;accountEdit.smtpPort=option==1?587:465;page=Page.ADVANCED;break;
        case COMPOSE:if(composeRow==3){editField="";editReturn=Page.COMPOSE;editor.maximum=EmailData.MAX_BODY;editor.numeric=false;editor.sentenceCase=editor.hashSeparators=true;editor.set(compose.body);page=Page.BODY;}else startEdit(new String[]{"To","Cc","Subject"}[composeRow],composeValues().get(composeRow),Page.COMPOSE);break;
        case MORE:moreSelect();break;
        case FOLDER:{List<EmailData.Message> list=messages();if(list.isEmpty()){if(data.active()==null)page=Page.ACCOUNTS;else{page=Page.SYNC_CONFIRM;scroll=0;}}else{EmailData.Message m=list.get(messageRow);messageId=m.id;if(folder==EmailData.Folder.DRAFTS)editMessage(m);else{scroll=0;m.read=true;change((d,c)->{EmailData.Message copy=d.message(m.id);if(copy!=null)copy.read=true;return d;},Page.READ);}}break;}
        case MESSAGE_OPTIONS:messageAction(messageOptions().get(option));break;
        case EXIT:if(option==0)saveDraft(Page.FOLDER);else if(option==1){compose=null;page=Page.HOME;}else page=Page.COMPOSE;break;
        default:break;
    }}
    private void createAccount(){if(data.accounts.size()>=EmailData.MAX_ACCOUNTS){show("At most 8 accounts can be stored.",Page.ACCOUNTS);return;}passwordChanged=smtpPasswordChanged=false;accountEdit=new EmailData.Account();accountEdit.pop3=true;accountEdit.incomingPort=995;fieldRow=0;startEdit("Account name","",Page.ACCOUNT);}
    private void editAccountField(){switch(fieldRow){case 0:show(accountInfo(),Page.ACCOUNT);break;case 2:show("Email alerts follow Android notification settings. Mail is received only after your Receive confirmation.",Page.ACCOUNT);break;case 3:show("Uses Android's active Internet connection after a Receive or Send confirmation. Server identity is verified with the system trust store.",Page.ACCOUNT);break;case 5:option=accountEdit.pop3?0:1;page=Page.TYPE;break;case 10:advancedRow=0;page=Page.ADVANCED;break;default:startEdit(FIELDS[fieldRow],accountValues().get(fieldRow),Page.ACCOUNT);}}
    private String accountInfo(){return "Enter settings supplied by your email provider.\nIncoming: POP3 over TLS (995) or IMAP4 over TLS (993).\nOutgoing: TLS (465) or required STARTTLS (587).\nAdvanced settings contain ports and a separate outgoing login. Changing server or username clears its stored password unless you enter a replacement.\nUse an app password if required. OAuth sign-in is not available.\nBack saves the account locally. Saving does not connect.";}
    private void startEdit(String field,String value,Page back){editField=field;editReturn=back;editor.maximum=field.equals("Subject")?2048:field.equals("To")||field.equals("Cc")?2048:1024;editor.numeric=field.endsWith(" port");editor.sentenceCase=field.equals("Subject")||field.equals("Your name")||field.equals("Account name");editor.hashSeparators=editor.sentenceCase;editor.set((field.equals("Password")||field.equals("Outgoing password"))?"":value);page=Page.EDIT;}
    private void commitEditor(){editor.commit();String value=editor.text;if(page==Page.BODY){compose.body=value;return;}if(editReturn==Page.COMPOSE){if(editField.equals("To"))compose.to=value;else if(editField.equals("Cc"))compose.cc=value;else compose.subject=value;return;}if(accountEdit==null)return;switch(editField){case "Account name":accountEdit.name=value;break;case "Email address":accountEdit.address=value;break;case "Incoming server":accountEdit.incoming=value;break;case "Username":accountEdit.username=value;break;case "Password":passwordChanged=true;accountEdit.password=value;break;case "Outgoing server":accountEdit.outgoing=value;break;case "Your name":accountEdit.displayName=value;break;case "Incoming port":accountEdit.incomingPort=parsePort(value);break;case "Outgoing port":accountEdit.smtpPort=parsePort(value);break;case "Outgoing username":accountEdit.smtpUsername=value;break;case "Outgoing password":smtpPasswordChanged=true;accountEdit.smtpPassword=value;break;default:break;}if(isSecret()){editor.set("");editField="";}}
    private static int parsePort(String text){int port=Integer.parseInt(text);if(port<1||port>65535)throw new IllegalArgumentException();return port;}
    private void saveAccount(){if(accountEdit==null){page=Page.ACCOUNTS;return;}EmailData.Account saved=accountEdit.copy();if(saved.name.trim().isEmpty()){if(data.account(saved.id)==null){accountEdit=null;page=Page.ACCOUNTS;}else show("Enter an account name.",Page.ACCOUNT);return;}final boolean replaceIncoming=passwordChanged,replaceOutgoing=smtpPasswordChanged;
        change((d,c)->{EmailData.Account old=d.account(saved.id);if(old==null){if(!replaceIncoming)saved.password="";if(!replaceOutgoing)saved.smtpPassword="";if(d.accounts.size()>=EmailData.MAX_ACCOUNTS)throw new IOException("At most 8 accounts can be stored.");d.accounts.add(saved);}else {
                if(!replaceIncoming)saved.password=old.incoming.equalsIgnoreCase(saved.incoming)&&old.username.equals(saved.username)?old.password:"";
                if(!replaceOutgoing)saved.smtpPassword=old.outgoing.equalsIgnoreCase(saved.outgoing)&&old.smtpUsername.equals(saved.smtpUsername)?old.smtpPassword:"";
                d.accounts.set(d.accounts.indexOf(old),saved);
            }
            if(d.selected.isEmpty())d.selected=saved.id;return d;},Page.ACCOUNTS);}
    private void moreSelect(){String choice=moreOptions().get(option);if(choice.equals("Add symbol")){page=Page.SYMBOLS;symbol=0;if(moreReturn==Page.COMPOSE){moreReturn=Page.EDIT;editReturn=Page.COMPOSE;editField="Subject";editor.maximum=2048;editor.set(compose.subject);}}else if(choice.equals("Continue writing"))page=moreReturn;else if(choice.equals("Save message")){if(moreReturn==Page.BODY){compose.body=editor.text;}else if(moreReturn==Page.EDIT){page=Page.EDIT;try{commitEditor();}catch(IllegalArgumentException invalid){show("Enter a valid port.",Page.EDIT);return;}if(editReturn!=Page.COMPOSE){saveAccount();return;}}saveDraft(Page.FOLDER);}else if(choice.equals("Send")){queueSend();}}
    private void saveDraft(Page destination){if(compose==null){show("No message to save.",Page.HOME);return;}EmailData.Message saved=compose.copy();saved.folder=EmailData.Folder.DRAFTS;saved.delivery=EmailData.Delivery.LOCAL;folder=EmailData.Folder.DRAFTS;change((d,c)->{EmailData.Message old=d.message(saved.id);if(d.account(saved.account)==null)throw new IOException("Account no longer exists.");
        if(old==null)d.add(saved);else{
            if(!old.account.equals(saved.account)||!(old.folder==EmailData.Folder.DRAFTS||old.folder==EmailData.Folder.OUTBOX&&old.delivery==EmailData.Delivery.READY))throw new IOException("This message can no longer be edited.");
            d.messages.set(d.messages.indexOf(old),saved);
        }return d;},destination);}
    private void queueSend(){if(compose==null)return;try{EmailData.Account a=data.account(compose.account);if(a==null)throw new IOException("Select an account first.");a.validate(true);EmailMime.compose(a,compose);compose.from=a.address;}catch(IOException invalid){show(invalid.getMessage(),Page.COMPOSE);return;}EmailData.Message queued=compose.copy();queued.folder=EmailData.Folder.OUTBOX;queued.delivery=EmailData.Delivery.READY;messageId=queued.id;folder=EmailData.Folder.OUTBOX;scroll=0;change((d,c)->{EmailData.Message old=d.message(queued.id);if(old!=null&&(!old.account.equals(queued.account)||old.folder!=EmailData.Folder.DRAFTS&&old.folder!=EmailData.Folder.OUTBOX||old.delivery==EmailData.Delivery.UNKNOWN||old.delivery==EmailData.Delivery.SENDING||old.delivery==EmailData.Delivery.ACCEPTED))throw new IOException("Create a new message explicitly to send another copy.");if(old==null)d.add(queued);else d.messages.set(d.messages.indexOf(old),queued);return d;},Page.SEND_CONFIRM);}
    private void editMessage(EmailData.Message m){compose=m.copy();composeRow=0;page=Page.COMPOSE;}
    private void messageAction(String action){EmailData.Message m=message();if(m==null){page=Page.FOLDER;return;}switch(action){case "Send&rec":scroll=0;page=Page.SYNC_CONFIRM;break;case "Reply":compose=new EmailData.Message();compose.account=m.account;try{String from=m.from;int left=from.lastIndexOf('<'),right=from.lastIndexOf('>');compose.to=EmailData.mailbox(left>=0&&right>left?from.substring(left+1,right):from.trim());}catch(IOException invalid){compose.to="";}compose.subject=m.subject.regionMatches(true,0,"Re:",0,3)?m.subject:"Re: "+m.subject;composeRow=0;page=Page.COMPOSE;break;case "Forward":compose=new EmailData.Message();compose.account=m.account;compose.subject="Fwd: "+m.subject;compose.body="\n\nFrom: "+m.from+"\nSubject: "+m.subject+"\n\n"+m.body;composeRow=0;page=Page.COMPOSE;break;case "Edit":editMessage(m);break;case "Send":page=Page.SEND_CONFIRM;scroll=0;break;case "Save message":EmailData.Message saved=m.copy();saved.id=EmailData.id();saved.remote="";saved.folder=EmailData.Folder.SAVED;change((d,c)->{d.add(saved);return d;},Page.FOLDER);break;case "Information":show("From: "+m.from+"\nTo: "+m.to+"\nSubject: "+m.subject+"\nDate: "+new Date(m.date)+"\nText: "+m.body.length()+" UTF-16 units\nAttachments: "+m.attachments+"\nStatus: "+m.delivery.name()+"\n"+(m.delivery==EmailData.Delivery.ACCEPTED?"Accepted by outgoing server; recipient delivery is not confirmed.":m.delivery==EmailData.Delivery.UNKNOWN?"Send result unknown. This message cannot be retried automatically.":""),Page.READ);break;case "Delete":page=Page.DELETE_MESSAGE;break;default:break;}}
    private boolean isComposing(){
        if(page==Page.COMPOSE||page==Page.EXIT)return true;
        Page source=page==Page.MORE||page==Page.SYMBOLS?moreReturn:page;
        return source==Page.BODY||source==Page.EDIT&&editReturn==Page.COMPOSE;
    }
    @Override public Bundle save(){Bundle b=new Bundle();b.putString("page",(page==Page.BUSY?busyReturn:page).name());b.putString("folder",folder.name());b.putString("message",messageId);b.putInt("row",row);b.putInt("messageRow",messageRow);b.putInt("accountRow",accountRow);b.putInt("composeRow",composeRow);if(compose!=null&&isComposing()){b.putString("draftId",compose.id);b.putString("draftAccount",compose.account);b.putString("to",compose.to);b.putString("cc",compose.cc);b.putString("subject",compose.subject);b.putString("body",page==Page.BODY||page==Page.MORE&&moreReturn==Page.BODY?editor.text:compose.body);}if((page==Page.BODY||page==Page.EDIT||page==Page.MORE||page==Page.SYMBOLS)&&compose!=null&&isComposing()&&!isSecret()&&!(page==Page.MORE&&moreReturn==Page.COMPOSE)){b.putBundle("editor",editor.save());b.putString("editField",editField);b.putString("editReturn",editReturn.name());b.putString("moreReturn",moreReturn.name());}return b;}
    @Override public void restore(Bundle b){pause();pendingEntry="";compose=null;editor.set("");editField="";page=Page.HOME;if(b==null)return;try{folder=EmailData.Folder.valueOf(b.getString("folder","INBOX"));}catch(IllegalArgumentException invalid){folder=EmailData.Folder.INBOX;}messageId=b.getString("message","");row=bound(b.getInt("row"),7);messageRow=Math.max(0,b.getInt("messageRow"));accountRow=Math.max(0,b.getInt("accountRow"));composeRow=bound(b.getInt("composeRow"),4);if(b.containsKey("draftId")){compose=new EmailData.Message();compose.id=b.getString("draftId",EmailData.id());compose.account=b.getString("draftAccount","");compose.to=bounded(b.getString("to",""),2048);compose.cc=bounded(b.getString("cc",""),2048);compose.subject=bounded(b.getString("subject",""),2048);compose.body=bounded(b.getString("body",""),EmailData.MAX_BODY);}page=parsePage(b.getString("page","HOME"));if(page==Page.SEND_CONFIRM||page==Page.SYNC_CONFIRM||page==Page.DELETE_ACCOUNT||page==Page.DELETE_MESSAGE||page==Page.NOTICE||page==Page.ACCOUNT||page==Page.ADVANCED||page==Page.TYPE||page==Page.TLS||page==Page.ACCOUNT_OPTIONS)page=Page.HOME;if(compose!=null&&b.getBundle("editor")!=null){editor.restore(b.getBundle("editor"));editField=b.getString("editField","");editReturn=parsePage(b.getString("editReturn","COMPOSE"));moreReturn=parsePage(b.getString("moreReturn","BODY"));if(isSecret()||!isComposing()){editor.set("");page=Page.COMPOSE;}
        else{editor.maximum=page==Page.BODY||page!=Page.EDIT&&moreReturn==Page.BODY?EmailData.MAX_BODY:2048;if(editor.text.length()>editor.maximum)editor.set(bounded(editor.text,editor.maximum));}}else if(page==Page.EDIT||page==Page.MORE||page==Page.SYMBOLS||page==Page.BODY)page=compose==null?Page.HOME:Page.COMPOSE;option=symbol=scroll=0;}
    private static String bounded(String s,int max){if(s==null)return "";int end=Math.min(s.length(),max);if(end<s.length()&&end>0&&Character.isHighSurrogate(s.charAt(end-1)))end--;return s.substring(0,end);}
    private static Page parsePage(String name){try{return Page.valueOf(name);}catch(IllegalArgumentException|NullPointerException invalid){return Page.HOME;}}
}
