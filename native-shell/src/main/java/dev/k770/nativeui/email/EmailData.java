package dev.k770.nativeui.email;

import java.io.IOException;
import java.net.IDN;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Android-free local mail model. Server UIDs are scoped by account and UIDVALIDITY. */
public final class EmailData {
    public static final int MAX_ACCOUNTS=8, MAX_MESSAGES=240, MAX_BODY=65536, MAX_WIRE=262144;
    public final List<Account> accounts=new ArrayList<>();
    public final List<Message> messages=new ArrayList<>();
    public String selected="";
    public enum Folder { INBOX, DRAFTS, OUTBOX, SENT, SAVED }
    public enum Delivery { LOCAL, READY, SENDING, UNKNOWN, ACCEPTED }
    public static String id(){return UUID.randomUUID().toString();}
    public static final class Account {
        public String id=EmailData.id(),name="",address="",displayName="",incoming="",username="",password="",outgoing="",smtpUsername="",smtpPassword="";
        public int incomingPort=993,smtpPort=465;
        public boolean smtpStartTls, pop3;
        public Account copy(){Account a=new Account();a.id=id;a.name=name;a.address=address;a.displayName=displayName;a.incoming=incoming;a.username=username;a.password=password;a.outgoing=outgoing;a.smtpUsername=smtpUsername;a.smtpPassword=smtpPassword;a.incomingPort=incomingPort;a.smtpPort=smtpPort;a.smtpStartTls=smtpStartTls;a.pop3=pop3;return a;}
        public void validate(boolean send)throws IOException {
            mailbox(address);host(send?outgoing:incoming);port(send?smtpPort:incomingPort);
            credential(send?smtpUsername:username);credential(send?smtpPassword:password);
        }
    }
    public static final class Message {
        public String id=EmailData.id(),account="",from="",to="",cc="",subject="",body="",remote="",messageId="";
        public long date=System.currentTimeMillis();
        public Folder folder=Folder.DRAFTS;
        public Delivery delivery=Delivery.LOCAL;
        public boolean read;
        public int attachments;
        public Message copy(){Message m=new Message();m.id=id;m.account=account;m.from=from;m.to=to;m.cc=cc;m.subject=subject;m.body=body;m.remote=remote;m.messageId=messageId;m.date=date;m.folder=folder;m.delivery=delivery;m.read=read;m.attachments=attachments;return m;}
    }
    public Account account(String id){for(Account a:accounts)if(a.id.equals(id))return a;return null;}
    public Message message(String id){for(Message m:messages)if(m.id.equals(id))return m;return null;}
    public Account active(){return account(selected);}
    public void add(Message message)throws IOException {if(messages.size()>=MAX_MESSAGES)throw new IOException("Local mail storage is full. Delete local messages first.");messages.add(message);}
    public void recover(){for(Message m:messages)if(m.delivery==Delivery.SENDING)m.delivery=Delivery.UNKNOWN;}
    public void merge(Account a,List<Message> incoming)throws IOException {
        for(Message m:incoming){boolean found=false;for(Message old:messages)if(old.account.equals(a.id)&&old.remote.equals(m.remote)){found=true;break;}if(!found){m.account=a.id;add(m);}}
    }
    public static void credential(String value)throws IOException {if(value==null||value.length()>1024||value.indexOf('\r')>=0||value.indexOf('\n')>=0||value.indexOf(0)>=0)throw new IOException("Invalid account field.");}
    public static void port(int port)throws IOException {if(port<1||port>65535)throw new IOException("Port must be 1 to 65535.");}
    public static String host(String host)throws IOException {
        try{if(host==null||host.length()>253||!host.equals(host.trim())||!host.matches("[A-Za-z0-9.\\-]+")||host.startsWith(".")||host.endsWith(".")||host.contains(".."))throw new IllegalArgumentException();return IDN.toASCII(host,IDN.USE_STD3_ASCII_RULES);}
        catch(IllegalArgumentException invalid){throw new IOException("Enter a server host name without a URL or path.");}
    }
    /** Deliberately accepts simple ASCII addr-spec only; no ambiguous header/address syntax. */
    public static String mailbox(String value)throws IOException {
        if(value==null||value.length()>254||!value.matches("[A-Za-z0-9.!#$%&'*+/=?^_`{|}~-]+@[A-Za-z0-9](?:[A-Za-z0-9.\\-]*[A-Za-z0-9])?")||value.startsWith(".")||value.contains("..")||value.contains(".@"))throw new IOException("Enter an email address such as name@example.org.");
        return value;
    }
    public static List<String> recipients(String value)throws IOException {List<String> out=new ArrayList<>();if(value==null||value.length()>2048)throw new IOException("Too many recipients.");for(String s:value.split("[,;]",-1)){if(!s.trim().isEmpty())out.add(mailbox(s.trim()));}if(out.size()>20)throw new IOException("At most 20 recipients are supported.");return out;}
}
