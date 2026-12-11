package dev.k770.nativeui.codememo;

import android.graphics.Canvas;
import android.os.*;
import dev.k770.nativeui.*;
import java.io.IOException;
import java.security.GeneralSecurityException;
import java.util.*;
import java.util.concurrent.*;

/** Original Code memo workflow on SonyUi; native authenticated vault, never firmware security. */
public final class SonyCodeMemoApp implements SonyApp {
    private final SonyUi ui;
    private final SonyEditor editor=new SonyEditor();
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"sony-codememo-vault");t.setDaemon(true);return t;});
    private CodeMemoVault vault; // Accessed only by the worker.
    private CodeMemoVault.Session session;
    private CodeMemoData data;
    private Pending pending;
    private boolean active,destroyed,changing;
    private int generation,selected,option,scroll;
    private String screen="locked",notice="",noticeReturn="unlock";
    private char[] firstPass,draftName;
    private int editing=-1;

    public SonyCodeMemoApp(SonyUi ui){this.ui=ui;}
    @Override public String appId(){return "codememo";}
    @Override public boolean open(String originalEntryId,Bundle arguments){
        if(!"Menu_CodeWallet".equals(originalEntryId))return false;
        clearSensitive();active=true;probe();return true;
    }
    @Override public void resume(){if(!active&&!destroyed){active=true;probe();}}
    @Override public void pause(){active=false;clearSensitive();}
    @Override public void destroy(){destroyed=true;pause();worker.shutdownNow();}
    /** Empty by design: no passcodes, checkwords, names, codes, editor text or drafts in Bundles. */
    @Override public Bundle save(){return new Bundle();}
    @Override public void restore(Bundle ignored){active=false;clearSensitive();}

    private CodeMemoVault vault(){
        if(vault==null){AndroidCodeMemoStore store=new AndroidCodeMemoStore(ui.activity.getApplicationContext());vault=new CodeMemoVault(store,store);}return vault;
    }
    private void probe(){
        submit(()->{Outcome out=new Outcome();out.exists=vault().exists();return out;},out->{if(out.exists)edit("unlock","",4,true);else screen="intro";},null,"locked");
    }
    private void clearSensitive(){
        generation++;if(pending!=null){pending.cancel();pending=null;}
        if(session!=null){session.close();session=null;}if(data!=null){data.close();data=null;}
        editor.set("");CodeMemoData.wipe(firstPass);firstPass=null;CodeMemoData.wipe(draftName);draftName=null;
        changing=false;editing=-1;selected=option=scroll=0;notice="";screen="locked";
    }
    private String t(String text){try{return ui.text(text);}catch(IOException missing){return text;}}
    private String title(){try{return ui.label("MENU_CODEWALLET_TXT");}catch(IOException missing){return t("Code memo");}}
    private void edit(String next,String value,int max,boolean numeric){editor.set(value);editor.maximum=max;editor.numeric=numeric;screen=next;scroll=0;}
    private boolean passScreen(){return screen.equals("unlock")||screen.equals("newpass")||screen.equals("repeat")||screen.equals("changeold");}
    private String editTitle(){switch(screen){case "newpass":return t("New passcode:");case "repeat":return t("Repeat code:");case "checkword":return t("New checkword:");case "name":return t("Name:");case "code":return t("Code:");default:return t("Passcode:");}}
    private void message(String body,String back){notice=body;noticeReturn=back;scroll=0;screen="notice";}
    private List<String> rows(){List<String> rows=new ArrayList<>();rows.add(t("New code"));if(data!=null)for(CodeMemoData.Record r:data.records)rows.add(new String(r.name));return rows;}
    private List<String> options(){
        List<String> rows=new ArrayList<>();rows.add(t("New code"));if(selected>0&&data!=null&&selected<=data.records.size()){rows.add(t("View"));rows.add(t("Edit code"));rows.add(t("Delete code"));}rows.add(t("Change passcode"));rows.add("Lock");return rows;
    }
    @Override public void draw(Canvas c)throws IOException {
        if(screen.equals("busy")){ui.message(c,title(),t("Please wait"),0,"",t("Cancel"));return;}
        if(!active||screen.equals("locked")){ui.message(c,title(),"Code memo is locked.",0,t("Open"),t("Back"));return;}
        if(screen.equals("intro")){ui.message(c,title(),t("Enter a 4-digit passcode and then a checkword, for confirming a correctly entered passcode."),scroll,t("Continue"),t("Back"));return;}
        if(passScreen()||screen.equals("checkword")||screen.equals("name")||screen.equals("code")){
            if(passScreen()){
                // A separate display editor ensures the shared renderer never receives passcode digits.
                char[] mask=new char[editor.text.length()];Arrays.fill(mask,'*');SonyEditor masked=new SonyEditor(new String(mask),true);masked.cursor=editor.cursor;
                ui.editor(c,editTitle(),masked,t("Continue"),t("Cancel"));masked.set("");
            }else ui.editor(c,editTitle(),editor,t(screen.equals("code")?"Save":"Continue"),t("Cancel"));return;
        }
        if(screen.equals("check")){ui.message(c,title(),t("Checkword:")+"\n"+new String(data.checkword),scroll,t("OK"),t("Back"));return;}
        if(screen.equals("list")){List<String> rows=rows();selected=Math.min(selected,rows.size()-1);ui.list(c,title(),rows,selected,t(selected==0?"Add":"View"),t("More"));return;}
        if(screen.equals("options")){ui.list(c,t("More"),options(),option,t("Select"),t("Back"));return;}
        if(screen.equals("view")){CodeMemoData.Record record=data.records.get(selected-1);ui.message(c,new String(record.name),t("Code:")+"\n"+new String(record.code),scroll,t("More"),t("Back"));return;}
        if(screen.equals("confirmdelete")){ui.message(c,title(),t("Delete code?"),0,t("Yes"),t("No"));return;}
        if(screen.equals("notice"))ui.message(c,title(),notice,scroll,t("OK"),t("Back"));
    }
    @Override public boolean key(int key,int unicode,int repeat){
        if(destroyed)return true;
        if(key==END){leave();return true;}
        if(!active)return true;
        if(screen.equals("busy")){if(key==BACK||key==RSK)leave();return true;}
        if(screen.equals("locked")){if(key==LSK||key==SELECT)probe();else if(key==BACK||key==RSK)leave();ui.invalidate();return true;}
        if(screen.equals("intro")){if(key==LSK||key==SELECT){changing=false;edit("newpass","",4,true);}else if(key==BACK||key==RSK)leave();else scroll(key);}
        else if(screen.equals("notice")){if(key==LSK||key==SELECT||key==RSK||key==BACK){screen=noticeReturn;notice="";}else scroll(key);}
        else if(passScreen()||screen.equals("checkword")||screen.equals("name")||screen.equals("code")){
            if(key==LSK||key==SELECT)acceptEditor();else if(key==RSK||key==BACK)cancelEditor();
            else if(!passScreen()||unicode>='0'&&unicode<='9'||key==CLEAR||key==LEFT||key==RIGHT)editor.key(key,unicode,repeat);
        }
        else if(screen.equals("check")){if(key==LSK||key==SELECT){screen="list";scroll=0;}else if(key==BACK||key==RSK)leave();else scroll(key);}
        else if(screen.equals("list")){
            if(key==UP)selected=Math.max(0,selected-1);else if(key==DOWN)selected=Math.min(data.records.size(),selected+1);
            else if(key==LSK||key==SELECT){if(selected==0)beginRecord(-1);else {screen="view";scroll=0;}}
            else if(key==RSK||key==MENU){option=0;screen="options";}else if(key==CLEAR&&selected>0)screen="confirmdelete";else if(key==BACK)leave();
        }
        else if(screen.equals("view")){if(key==LSK||key==SELECT||key==MENU){option=1;screen="options";}else if(key==BACK||key==RSK){screen="list";scroll=0;}else if(key==CLEAR)screen="confirmdelete";else scroll(key);}
        else if(screen.equals("options")){
            if(key==UP)option=Math.max(0,option-1);else if(key==DOWN)option=Math.min(options().size()-1,option+1);
            else if(key==RSK||key==BACK)screen="list";else if(key==LSK||key==SELECT)selectOption();
        }
        else if(screen.equals("confirmdelete")){if(key==LSK||key==SELECT){CodeMemoData next=data.copy();next.records.remove(selected-1).close();saveRecords(next);}else if(key==BACK||key==RSK)screen="list";}
        ui.invalidate();return true;
    }
    private void scroll(int key){if(key==UP)scroll=Math.max(0,scroll-1);else if(key==DOWN)scroll++;}
    private void leave(){pause();ui.exit();}
    private void selectOption(){
        if(option==0){beginRecord(-1);return;}
        boolean hasRecord=selected>0&&selected<=data.records.size();
        if(hasRecord&&option<=3){if(option==1){screen="view";scroll=0;}else if(option==2)beginRecord(selected-1);else screen="confirmdelete";return;}
        int action=option-(hasRecord?4:1);if(action==0)edit("changeold","",4,true);else leave();
    }
    private void beginRecord(int index){
        if(index<0&&data.records.size()>=CodeMemoData.MAX_RECORDS){message(t("Code memo is full.\nDelete unused\ncodes and try\nagain."),"list");return;}
        editing=index;CodeMemoData.wipe(draftName);draftName=null;edit("name",index<0?"":new String(data.records.get(index).name),CodeMemoData.MAX_NAME,false);
    }
    private void cancelEditor(){
        editor.set("");CodeMemoData.wipe(firstPass);firstPass=null;CodeMemoData.wipe(draftName);draftName=null;
        if(session!=null){changing=false;screen="list";}else leave();
    }
    private void acceptEditor(){
        editor.commit();String field=screen;
        if(passScreen()){
            char[] pass=editor.text.toCharArray();editor.set("");
            try{CodeMemoVault.validatePassword(pass);}catch(GeneralSecurityException invalid){CodeMemoData.wipe(pass);message("Enter a 4-digit passcode.",field);return;}
            if(field.equals("newpass")){CodeMemoData.wipe(firstPass);firstPass=pass;edit("repeat","",4,true);return;}
            if(field.equals("repeat")){
                boolean same=firstPass!=null&&Arrays.equals(firstPass,pass);CodeMemoData.wipe(pass);
                if(!same){CodeMemoData.wipe(firstPass);firstPass=null;message(t("Codes do not\nmatch"),"newpass");return;}
                if(changing)changePasscode();else edit("checkword","",CodeMemoData.MAX_CHECKWORD,false);return;
            }
            boolean verify=field.equals("changeold");
            submit(()->Outcome.opened(vault().unlock(pass)),out->{install(out);if(verify){changing=true;edit("newpass","",4,true);}else {screen="check";scroll=0;}},()->CodeMemoData.wipe(pass),verify?"list":"unlock");return;
        }
        if(editor.text.isEmpty()){message("Enter text.",field);return;}
        if(field.equals("checkword")){
            CodeMemoData initial=new CodeMemoData();initial.checkword=editor.text.toCharArray();editor.set("");char[] pass=firstPass;firstPass=null;
            submit(()->Outcome.opened(vault().create(pass,initial)),out->{install(out);screen="check";scroll=0;},()->{CodeMemoData.wipe(pass);initial.close();},"locked");return;
        }
        if(field.equals("name")){CodeMemoData.wipe(draftName);draftName=editor.text.toCharArray();edit("code",editing<0?"":new String(data.records.get(editing).code),CodeMemoData.MAX_CODE,false);return;}
        if(field.equals("code")){
            CodeMemoData next=data.copy();char[] code=editor.text.toCharArray();CodeMemoData.Record record=new CodeMemoData.Record(draftName,code);CodeMemoData.wipe(code);CodeMemoData.wipe(draftName);draftName=null;editor.set("");
            if(editing<0)next.records.add(record);else next.records.set(editing,record).close();saveRecords(next);
        }
    }
    private void install(Outcome out){if(session!=null)session.close();if(data!=null)data.close();session=out.session;data=out.data;out.session=null;out.data=null;}
    private void saveRecords(CodeMemoData next){
        CodeMemoVault.Session authenticated=session;
        submit(()->{vault().save(authenticated,next);Outcome out=new Outcome();out.data=next.copy();return out;},out->{data.close();data=out.data;out.data=null;selected=Math.min(selected,data.records.size());editing=-1;screen="list";},next::close,"list");
    }
    private void changePasscode(){
        char[] pass=firstPass;firstPass=null;CodeMemoData snapshot=data.copy();CodeMemoVault.Session authenticated=session;
        submit(()->{Outcome out=new Outcome();out.session=vault().changePasscode(authenticated,snapshot,pass);return out;},out->{session.close();session=out.session;out.session=null;changing=false;message(t("Passcode\nchanged"),"list");},()->{CodeMemoData.wipe(pass);snapshot.close();},"list");
    }
    private interface Job{Outcome run()throws Exception;}
    private interface Success{void accept(Outcome out);}
    private static final class Outcome implements AutoCloseable {
        CodeMemoVault.Session session;CodeMemoData data;boolean exists;
        static Outcome opened(CodeMemoVault.Opened opened){Outcome out=new Outcome();out.session=opened.session;out.data=opened.data;return out;}
        @Override public void close(){if(session!=null)session.close();if(data!=null)data.close();session=null;data=null;}
    }
    private void submit(Job job,Success success,Runnable cleanup,String back){
        if(destroyed){if(cleanup!=null)cleanup.run();return;}
        screen="busy";Pending task=new Pending(generation,job,success,cleanup,back);pending=task;worker.execute(task);ui.invalidate();
    }
    /** Cancellation also clears queued plaintext results before a stale main-thread callback can run. */
    private final class Pending implements Runnable {
        final int epoch;final Job job;final Success success;final Runnable cleanup;final String back;
        boolean started,cancelled,cleaned;Outcome result;String failure;
        Pending(int epoch,Job job,Success success,Runnable cleanup,String back){this.epoch=epoch;this.job=job;this.success=success;this.cleanup=cleanup;this.back=back;}
        synchronized void cancel(){cancelled=true;if(result!=null){result.close();result=null;}if(!started)clean();}
        private void clean(){if(!cleaned){cleaned=true;if(cleanup!=null)cleanup.run();}}
        @Override public void run(){
            synchronized(this){if(cancelled)return;started=true;}
            Outcome out=null;String error=null;
            try{out=job.run();}catch(CodeMemoVault.LockedException ex){error="Wrong passcode or damaged vault. Stored data has been preserved.";}
            catch(GeneralSecurityException ex){error="Could not open or protect the vault. Stored data has been preserved.";}
            catch(Exception ex){error="Could not read or save Code memo. Stored data has been preserved.";}
            synchronized(this){clean();if(cancelled){if(out!=null)out.close();return;}result=out;failure=error;main.post(this::deliver);}
        }
        private synchronized void deliver(){
            if(cancelled||!active||generation!=epoch){if(result!=null)result.close();result=null;return;}
            pending=null;if(failure!=null)message(failure,back);else {success.accept(result);result.close();result=null;}ui.invalidate();
        }
    }
}
