package dev.k770.nativeui.email;
import java.io.*;
/** In-memory fixture replaces ONLY Android Keystore/AtomicFile for controller tests. */
final class EmailStore implements EmailEngine.Persistence {
    private byte[] bytes;
    boolean failLoad,failSave;
    int writes;
    EmailStore(Object context){try{bytes=EmailCodec.encode(new EmailData());}catch(IOException e){throw new AssertionError(e);}}
    public synchronized EmailData load()throws IOException {if(failLoad)throw new IOException("Fixture protected store unavailable.");return EmailCodec.decode(bytes);}
    public synchronized void save(EmailData d)throws IOException {if(failSave)throw new IOException("Fixture write failed.");bytes=EmailCodec.encode(d);writes++;}
}
