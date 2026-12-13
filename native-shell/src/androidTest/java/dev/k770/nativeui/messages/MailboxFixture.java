package dev.k770.nativeui.messages;

import android.content.Context;
import android.content.SharedPreferences;
import android.provider.Telephony.Sms;
import dev.k770.nativeui.SonyUi;
import java.util.ArrayList;

/** Only app-private test drafts. No telephony provider or role on the isolated emulator. */
public final class MailboxFixture {
    public final SonyMessagesApp app;
    private final MessageRepository repo;
    private final SharedPreferences file;
    public MailboxFixture(SonyUi ui){
        if(SmsAccess.canRead(ui.activity)||SmsAccess.isDefault(ui.activity))throw new AssertionError("Need isolated unprivileged AVD");
        file=ui.activity.getSharedPreferences("sms-test-"+java.util.UUID.randomUUID(),Context.MODE_PRIVATE);
        repo=new MessageRepository(ui.activity,file);
        app=new SonyMessagesApp(ui,repo);
        for(int i=1;i<=5;i++){
            repo.journal("555010"+i,"Local draft "+i,-1);repo.archiveJournal();
        }
        StringBuilder text=new StringBuilder();
        for(int i=0;i<64;i++)text.append('2');
        String group=text.toString();
        repo.journal("",group+"3"+group+"4"+group+"k",-1);repo.archiveJournal();
        SharedPreferences.Editor edit=file.edit();
        for(int i=2;i<=7;i++)edit.putLong("local.-"+i+".date",1796348300000L+i);
        edit.commit();
    }
    public void history(boolean changed){
        ArrayList<MessageRepository.Message> records=new ArrayList<>();
        if(changed)records.add(row(40,40,Sms.MESSAGE_TYPE_INBOX));
        records.add(row(30,30,Sms.MESSAGE_TYPE_INBOX));
        if(changed)records.add(row(25,20,Sms.MESSAGE_TYPE_INBOX));
        records.add(row(23,20,Sms.MESSAGE_TYPE_SENT));
        records.add(row(22,20,Sms.MESSAGE_TYPE_INBOX));
        records.add(row(21,20,Sms.MESSAGE_TYPE_INBOX));
        records.add(row(10,10,Sms.MESSAGE_TYPE_INBOX));
        app.acceptRows(records);
    }
    private MessageRepository.Message row(int id,int thread,int type){
        MessageRepository.Message m=new MessageRepository.Message();
        m.id=id;m.thread=thread;m.type=type;m.date=1796348300000L+id*60000L;
        m.address="55501"+thread;m.read=id!=22;m.status=Sms.STATUS_NONE;
        m.body=id==22?"Meet me after work?":id==23?"See you then!":"Test message "+id;
        return m;
    }
    public String ids(){
        StringBuilder ids=new StringBuilder();
        for(MessageRepository.Message m:repo.localDrafts())ids.append(m.id).append(" ");
        return ids.toString().trim();
    }
    public boolean journalPreserved(){return "5550120".equals(file.getString("draft.address",""));}
    public int templates(){return repo.templates().size();}
    public int drafts(){return repo.localDrafts().size();}
    public String text(){return repo.templates().get(0);}
    public String title(){return repo.templateTitles().get(0);}
    public void clear(){app.destroy();file.edit().clear().commit();}
}
