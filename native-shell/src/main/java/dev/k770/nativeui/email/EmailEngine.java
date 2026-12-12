package dev.k770.nativeui.email;

import java.io.IOException;

/** Serialized worker operations; the durable boundary precedes SMTP submission. */
public final class EmailEngine {
    public interface Persistence {EmailData load()throws IOException;void save(EmailData data)throws IOException;}
    private final Persistence store;private final EmailTransport transport;
    public EmailEngine(Persistence store,EmailTransport transport){this.store=store;this.transport=transport;}
    public EmailData load()throws IOException {EmailData d=store.load();boolean recovery=false;for(EmailData.Message m:d.messages)if(m.delivery==EmailData.Delivery.SENDING)recovery=true;if(recovery){d.recover();store.save(d);}return d;}
    public EmailData sync(String account,EmailTransport.Cancellation cancellation)throws IOException {EmailData d=load();EmailData.Account a=d.account(account);if(a==null)throw new IOException("Select an account first.");d.merge(a,transport.sync(a,cancellation));cancellation.check();store.save(d);return d;}
    public EmailData send(String id,EmailTransport.Cancellation cancellation)throws IOException {
        EmailData d=load();EmailData.Message m=d.message(id);if(m==null||m.folder!=EmailData.Folder.OUTBOX||m.delivery!=EmailData.Delivery.READY)throw new IOException("This message cannot be retried. Create a new message explicitly to send another copy.");EmailData.Account a=d.account(m.account);if(a==null)throw new IOException("Select an account first.");a.validate(true);EmailMime.compose(a,m);cancellation.check();m.delivery=EmailData.Delivery.SENDING;store.save(d);
        try{transport.send(a,m,cancellation);}catch(IOException|RuntimeException failure){m.delivery=EmailData.Delivery.UNKNOWN;try{store.save(d);}catch(IOException saveFailure){throw new IOException("Send result is unknown; local state could not be updated. Do not retry automatically.");}throw new IOException("Send result is unknown. Check the recipient or server before creating another copy.");}
        m.delivery=EmailData.Delivery.ACCEPTED;m.folder=EmailData.Folder.SENT;store.save(d);return d;
    }
}
