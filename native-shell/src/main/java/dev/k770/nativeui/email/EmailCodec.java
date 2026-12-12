package dev.k770.nativeui.email;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.*;

/** Length-prefixed strict UTF-8, bounded before allocation. No Java object deserialization. */
public final class EmailCodec {
    public static final int MAX_STORE=24*1024*1024;
    private EmailCodec(){}
    private static void string(DataOutputStream out,String s,int max)throws IOException {if(s==null||s.length()>max)throw new IOException("Mail field is too long.");byte[] bytes=s.getBytes(StandardCharsets.UTF_8);out.writeInt(bytes.length);out.write(bytes);}
    private static String string(DataInputStream in,int max)throws IOException {int n=in.readInt();if(n<0||n>max*4||n>in.available())throw new IOException("Invalid stored mail length.");byte[] bytes=new byte[n];in.readFully(bytes);String s=StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString();if(s.length()>max)throw new IOException("Stored mail field is too long.");return s;}
    private static int count(DataInputStream in,int max)throws IOException {int n=in.readInt();if(n<0||n>max)throw new IOException("Invalid stored mail count.");return n;}
    public static byte[] encode(EmailData data)throws IOException {
        if(data.accounts.size()>EmailData.MAX_ACCOUNTS||data.messages.size()>EmailData.MAX_MESSAGES)throw new IOException("Mail store limit exceeded.");
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();DataOutputStream out=new DataOutputStream(bytes);out.writeInt(0x53454d31);string(out,data.selected,64);out.writeInt(data.accounts.size());
        for(EmailData.Account a:data.accounts){for(String s:new String[]{a.id,a.name,a.address,a.displayName,a.incoming,a.username,a.password,a.outgoing,a.smtpUsername,a.smtpPassword})string(out,s,1024);out.writeInt(a.incomingPort);out.writeInt(a.smtpPort);out.writeBoolean(a.smtpStartTls);out.writeBoolean(a.pop3);}
        out.writeInt(data.messages.size());for(EmailData.Message m:data.messages){for(String s:new String[]{m.id,m.account,m.from,m.to,m.cc,m.subject,m.remote,m.messageId})string(out,s,2048);string(out,m.body,EmailData.MAX_BODY);out.writeLong(m.date);out.writeInt(m.folder.ordinal());out.writeInt(m.delivery.ordinal());out.writeBoolean(m.read);out.writeInt(m.attachments);}
        out.flush();if(bytes.size()>MAX_STORE)throw new IOException("Mail store is too large.");return bytes.toByteArray();
    }
    public static EmailData decode(byte[] bytes)throws IOException {
        if(bytes.length>MAX_STORE)throw new IOException("Mail store is too large.");DataInputStream in=new DataInputStream(new ByteArrayInputStream(bytes));if(in.readInt()!=0x53454d31)throw new IOException("Unknown mail store version.");EmailData d=new EmailData();d.selected=string(in,64);int n=count(in,EmailData.MAX_ACCOUNTS);
        for(int i=0;i<n;i++){EmailData.Account a=new EmailData.Account();a.id=string(in,1024);a.name=string(in,1024);a.address=string(in,1024);a.displayName=string(in,1024);a.incoming=string(in,1024);a.username=string(in,1024);a.password=string(in,1024);a.outgoing=string(in,1024);a.smtpUsername=string(in,1024);a.smtpPassword=string(in,1024);a.incomingPort=in.readInt();a.smtpPort=in.readInt();a.smtpStartTls=in.readBoolean();a.pop3=in.readBoolean();if(a.id.isEmpty()||d.account(a.id)!=null)throw new IOException("Duplicate account.");d.accounts.add(a);}
        n=count(in,EmailData.MAX_MESSAGES);for(int i=0;i<n;i++){EmailData.Message m=new EmailData.Message();m.id=string(in,2048);m.account=string(in,2048);m.from=string(in,2048);m.to=string(in,2048);m.cc=string(in,2048);m.subject=string(in,2048);m.remote=string(in,2048);m.messageId=string(in,2048);m.body=string(in,EmailData.MAX_BODY);m.date=in.readLong();int f=count(in,EmailData.Folder.values().length-1),s=count(in,EmailData.Delivery.values().length-1);m.folder=EmailData.Folder.values()[f];m.delivery=EmailData.Delivery.values()[s];m.read=in.readBoolean();m.attachments=count(in,10000);if(m.id.isEmpty()||d.message(m.id)!=null)throw new IOException("Duplicate message.");d.messages.add(m);}
        if(in.available()!=0)throw new IOException("Trailing mail store data.");return d;
    }
}
