package dev.k770.nativeui.email;

import android.graphics.Canvas;
import android.os.Bundle;
import android.os.Handler;
import dev.k770.nativeui.*;
import static dev.k770.nativeui.SonyApp.*;
import java.lang.reflect.Field;
import java.net.Socket;
import java.util.concurrent.*;

/** Drive the real controller through logical keys. No network allowed here. */
public final class EmailKeyTest {
    final SonyUi ui=new SonyUi();
    final SonyEmailApp app=new SonyEmailApp(ui);
    final EmailStore store=new EmailStore(ui.activity);
    int checks,connects;
    Field field(String name)throws Exception {
        Field f=SonyEmailApp.class.getDeclaredField(name);f.setAccessible(true);return f;
    }
    Object get(String name)throws Exception {return field(name).get(app);}
    void check(boolean ok,String label){checks++;if(!ok)throw new AssertionError(label);}
    void settle()throws Exception {
        Handler main=(Handler)get("main");
        for(int i=0;i<5&&get("pending")!=null;i++){
            ((Future<?>)get("pending")).get(10,TimeUnit.SECONDS);
            main.drain();
        }
        if(get("pending")!=null)throw new AssertionError("worker did not settle");
        app.draw(new Canvas());
    }
    void page(String expected)throws Exception {
        check(expected.equals(get("page").toString()),"expected "+expected+", saw "+get("page"));
    }
    void keys(int... keys)throws Exception {for(int k:keys){app.key(k,0,0);settle();}}
    void down(int count)throws Exception {while(count-->0)keys(DOWN);}
    void type(String text)throws Exception {for(char c:text.toCharArray())app.key(0,c,0);settle();}
    void open(String id)throws Exception {check(app.open(id,null),"open "+id);settle();}
    void safe(Bundle b){
        for(String k:b.keySet()){
            Object value=b.get(k);
            if(value instanceof Bundle)safe((Bundle)value);
            else check(!String.valueOf(value).contains("private"),"credential in "+k);
        }
    }
    void run()throws Exception {
        field("store").set(app,store);
        field("engine").set(app,new EmailEngine(store,new EmailTransport(new EmailTransport.Connector(){
            public Socket connect(String h,int p,boolean t,EmailTransport.Cancellation c){connects++;throw new AssertionError("network");}
            public Socket upgrade(Socket s,String h,int p,EmailTransport.Cancellation c){throw new AssertionError("network");}
        })));
        open("Messaging_Email");keys(RSK);page("NOTICE");keys(BACK,SELECT);page("SETUP");
        keys(RSK);page("HOME");keys(SELECT,LSK,BACK);page("ACCOUNTS");
        keys(SELECT);type("Fixture");keys(SELECT);page("ACCOUNT");
        down(5);keys(SELECT,DOWN,SELECT);down(3);keys(SELECT);type("privateIncoming");
        check(ui.body.equals("********"),"masked incoming");safe(app.save());
        keys(RSK,SELECT);page("SYMBOLS");safe(app.save());keys(BACK,SELECT);
        down(2);keys(SELECT,DOWN,SELECT,CLEAR,CLEAR,CLEAR);type("993");keys(SELECT);page("ADVANCED");
        down(3);keys(SELECT);type("privateOutgoing");safe(app.save());keys(SELECT,DOWN,SELECT,DOWN,SELECT,BACK,BACK);
        page("ACCOUNTS");EmailData.Account a=store.load().active();
        check(!a.pop3&&a.incomingPort==993&&a.smtpStartTls&&a.smtpPort==587,"protocol and ports");
        check(a.password.equals("privateIncoming")&&a.smtpPassword.equals("privateOutgoing"),"stored secrets");
        check(((EmailData)get("data")).active().password.equals("********"),"worker redaction");
        keys(RSK,BACK);page("ACCOUNTS");keys(RSK,SELECT,BACK);
        check(store.load().active().password.equals("privateIncoming"),"unchanged password preserved");
        keys(RSK,SELECT);down(6);keys(SELECT);type("localhost");keys(SELECT,BACK);
        check(store.load().active().password.isEmpty()&&store.load().active().smtpPassword.equals("privateOutgoing"),"server change");
        keys(RSK,SELECT);down(8);keys(SELECT);type("privatePending");keys(RSK,SELECT);
        app.pause();check(((SonyEditor)get("editor")).text.isEmpty()&&get("accountEdit")==null,"pause clears password");
        app.resume();settle();page("ACCOUNTS");
        open("Msg_Email_WriteNew");keys(SELECT);type("to@example.invalid");keys(SELECT,DOWN,DOWN,SELECT);
        type("subject");keys(SELECT,DOWN,SELECT);type("body");keys(RSK,SELECT,SELECT);page("BODY");
        keys(LEFT);Bundle b=app.save();app.restore(b);app.resume();settle();page("BODY");type("X");
        check(ui.body.equals("bodyX."),"body cursor restored");
        keys(BACK);page("EXIT");keys(DOWN,DOWN,SELECT,BACK,LSK);page("FOLDER");
        check(store.load().messages.get(0).body.equals("bodyX."),"saved draft");
        keys(SELECT,RSK,SELECT);page("NOTICE");keys(BACK);page("COMPOSE");
        EmailData d=store.load();a=d.active();a.outgoing="localhost";a.address="from@example.invalid";store.save(d);
        open("Msg_Email_Drafts");keys(SELECT,RSK,SELECT);page("SEND_CONFIRM");
        check(store.load().messages.get(0).delivery==EmailData.Delivery.READY,"queued before confirmation");
        app.key(SELECT,0,1);settle();page("SEND_CONFIRM");
        b=app.save();keys(RSK);page("FOLDER");app.restore(b);app.resume();settle();page("HOME");
        open("Msg_Email_Inbox");keys(LSK);page("SYNC_CONFIRM");keys(BACK);page("FOLDER");
        d=store.load();EmailData.Message m=new EmailData.Message();m.account=d.selected;m.folder=EmailData.Folder.INBOX;
        m.from="Sender <from@example.invalid>";m.subject="hello";d.add(m);store.save(d);
        open("Msg_Email_Inbox");app.draw(null);
        check(ui.unread.get(0)&&ui.rows.get(0).equals("hello")&&ui.title.equals("Inbox (1) 1"),"unread icon separate from subject");
        keys(SELECT);page("READ");check(store.load().message(m.id).read,"read persisted");
        keys(RSK,RSK);down(5);keys(SELECT);page("SYNC_CONFIRM");app.pause();app.resume();settle();page("FOLDER");
        keys(RSK,SELECT,SELECT);check(ui.body.equals("from@example.invalid"),"reply address");
        keys(BACK,BACK,DOWN,SELECT);page("HOME");
        open("Msg_Email_Inbox");keys(RSK);down(4);keys(SELECT,RSK);check(store.load().message(m.id)!=null,"cancel delete");
        keys(RSK);down(4);keys(SELECT,SELECT);check(store.load().message(m.id)==null,"local delete");
        open("Msg_Email_Settings");keys(SELECT);type("Second");keys(SELECT);store.failSave=true;
        keys(BACK);page("NOTICE");keys(LSK);page("ACCOUNT");store.failSave=false;keys(BACK);
        check(store.load().accounts.size()==2,"save failure preserves account edit");
        keys(RSK,DOWN,SELECT,RSK);check(store.load().accounts.size()==2,"cancel account deletion");
        keys(RSK,DOWN,SELECT,LSK);check(store.load().accounts.size()==1,"confirm account deletion");
        store.failLoad=true;int writes=store.writes;open("Msg_Email_Settings");page("NOTICE");
        check(store.writes==writes&&((EmailData)get("data")).accounts.isEmpty(),"load failure clears stale state");
        store.failLoad=false;
        app.open("Msg_Email_Settings",null);app.pause();app.resume();settle();page("ACCOUNTS");
        check(connects==0,"no network without confirmation");
        app.destroy();check(!app.open("Messaging_Email",null)&&!app.key(SELECT,0,0),"destroy terminal");
        System.out.println("PASS "+checks+" email controller assertions");
    }
    public static void main(String[] args)throws Exception {new EmailKeyTest().run();}
}
