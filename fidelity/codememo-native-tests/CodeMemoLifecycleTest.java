package dev.k770.nativeui.codememo;

import android.graphics.Canvas;
import android.os.*;
import dev.k770.nativeui.*;
import java.lang.reflect.*;
import java.security.*;
import java.util.*;
import java.util.concurrent.*;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;

/** Real SonyApp/controller/editor on host Android stubs; no Android runtime or real vault accessed. */
public final class CodeMemoLifecycleTest {
    private static int checks;
    private static void check(boolean value,String label){checks++;if(!value)throw new AssertionError(label);}
    private static Object field(Object owner,String name)throws Exception {Field f=owner.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(owner);}
    private static String screen(SonyCodeMemoApp app)throws Exception{return (String)field(app,"screen");}
    private static CodeMemoData data(SonyCodeMemoApp app)throws Exception{return (CodeMemoData)field(app,"data");}
    private static void key(SonyCodeMemoApp app,int key){app.key(key,0,0);}
    private static void type(SonyCodeMemoApp app,char[] text){for(char c:text)app.key(0,c,0);}
    private static void type(SonyCodeMemoApp app,String text){char[] chars=text.toCharArray();type(app,chars);Arrays.fill(chars,'\0');}
    private static void settle(SonyCodeMemoApp app)throws Exception {
        long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(20);
        while(screen(app).equals("busy")&&System.nanoTime()<deadline){Handler.drain();Thread.sleep(2);}Handler.drain();check(!screen(app).equals("busy"),"Bounded worker completed");
    }
    private static void expect(SonyCodeMemoApp app,String expected)throws Exception{check(screen(app).equals(expected),"Expected workflow phase "+expected);}
    private static final class Store implements CodeMemoVault.Storage,CodeMemoVault.DeviceWrapper {
        byte[] ciphertext;final SecretKey key;
        volatile CountDownLatch inUnwrap,releaseUnwrap;
        Store()throws Exception {KeyGenerator gen=KeyGenerator.getInstance("AES");gen.init(256);key=gen.generateKey();}
        public boolean exists(){return ciphertext!=null;}
        public byte[] read(){return ciphertext.clone();}
        public void write(byte[] value){ciphertext=value.clone();}
        public byte[] wrap(byte[] plain)throws GeneralSecurityException {
            Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.ENCRYPT_MODE,key);byte[] encrypted=cipher.doFinal(plain),out=new byte[12+encrypted.length];System.arraycopy(cipher.getIV(),0,out,0,12);System.arraycopy(encrypted,0,out,12,encrypted.length);return out;
        }
        public byte[] unwrap(byte[] value)throws GeneralSecurityException {
            CountDownLatch signal=inUnwrap,release=releaseUnwrap;if(signal!=null){signal.countDown();try{if(!release.await(10,TimeUnit.SECONDS))throw new GeneralSecurityException("Synthetic bounded latch expired");}catch(InterruptedException ex){Thread.currentThread().interrupt();throw new GeneralSecurityException(ex);}}
            Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.DECRYPT_MODE,key,new GCMParameterSpec(128,value,0,12));return cipher.doFinal(value,12,value.length-12);
        }
    }
    public static void main(String[] args)throws Exception {
        SonyUi ui=new SonyUi();SonyCodeMemoApp app=new SonyCodeMemoApp(ui);Store store=new Store();CodeMemoVault vault=new CodeMemoVault(store,store);
        Field vaultField=SonyCodeMemoApp.class.getDeclaredField("vault");vaultField.setAccessible(true);vaultField.set(app,vault);
        char[] original=new char[4];SecureRandom random=new SecureRandom();for(int i=0;i<4;i++)original[i]=(char)('0'+random.nextInt(10));char[] changed=original.clone();changed[0]=(char)('0'+(changed[0]-'0'+1)%10);
        check(app.appId().equals("codememo"),"Stable root app registration id");check(!app.open("Menu_ViewNotes",new Bundle()),"Only exact CodeWallet entry handled");
        check(app.open("Menu_CodeWallet",new Bundle()),"Exact entry accepted");app.resume();settle(app);expect(app,"intro");key(app,SonyApp.LSK);expect(app,"newpass");
        type(app,original);app.draw(new Canvas());check(ui.displayedEditor.equals("****"),"Passcode renderer receives only mask");check(app.save().size()==0,"No editor passcode in saved-state Bundle");
        key(app,SonyApp.LSK);expect(app,"repeat");type(app,changed);key(app,SonyApp.LSK);expect(app,"notice");check(field(app,"firstPass")==null,"Mismatch erases first passcode");key(app,SonyApp.LSK);expect(app,"newpass");
        type(app,original);key(app,SonyApp.LSK);type(app,original);key(app,SonyApp.LSK);expect(app,"checkword");type(app,"Synthetic checkword");key(app,SonyApp.LSK);settle(app);expect(app,"check");
        check(data(app)!=null&&data(app).records.isEmpty(),"Setup creates an actual empty encrypted vault");key(app,SonyApp.LSK);expect(app,"list");
        key(app,SonyApp.LSK);type(app,"Synthetic name");key(app,SonyApp.LSK);type(app,"Synthetic value");key(app,SonyApp.LSK);settle(app);expect(app,"list");check(data(app).records.size()==1,"Native creation stores one record");
        key(app,SonyApp.DOWN);key(app,SonyApp.LSK);expect(app,"view");key(app,SonyApp.LSK);expect(app,"options");key(app,SonyApp.DOWN);key(app,SonyApp.LSK);expect(app,"name");
        key(app,SonyApp.LSK);expect(app,"code");key(app,SonyApp.CLEAR);type(app,"x");key(app,SonyApp.LSK);settle(app);check(data(app).records.get(0).code[data(app).records.get(0).code.length-1]=='x',"Edit changes actual stored code");
        key(app,SonyApp.CLEAR);expect(app,"confirmdelete");key(app,SonyApp.RSK);check(data(app).records.size()==1,"Delete No preserves record");key(app,SonyApp.CLEAR);key(app,SonyApp.LSK);settle(app);check(data(app).records.isEmpty(),"Delete Yes commits empty list");
        key(app,SonyApp.RSK);key(app,SonyApp.DOWN);key(app,SonyApp.LSK);expect(app,"changeold");type(app,original);key(app,SonyApp.LSK);settle(app);expect(app,"newpass");
        type(app,changed);key(app,SonyApp.LSK);type(app,changed);key(app,SonyApp.LSK);settle(app);expect(app,"notice");key(app,SonyApp.LSK);expect(app,"list");
        CodeMemoData prior=data(app);char[] priorWord=prior.checkword;CodeMemoVault.Session priorSession=(CodeMemoVault.Session)field(app,"session");
        app.pause();expect(app,"locked");check(data(app)==null&&field(app,"session")==null&&prior.records.isEmpty()&&allZero(priorWord),"Pause clears sensitive references and wipes plaintext arrays");
        check(((SonyEditor)field(app,"editor")).text.isEmpty()&&app.save().size()==0,"Pause clears editor and saves an empty Bundle");
        boolean locked=false;try{priorSession.copy();}catch(GeneralSecurityException expected){locked=true;}check(locked,"Pause erases authenticated session key");
        app.resume();settle(app);expect(app,"unlock");byte[] committed=store.ciphertext.clone();type(app,original);key(app,SonyApp.LSK);settle(app);expect(app,"notice");check(Arrays.equals(committed,store.ciphertext)&&data(app)==null,"Known old passcode fails without rewriting data or authenticating");
        key(app,SonyApp.LSK);type(app,changed);key(app,SonyApp.LSK);settle(app);expect(app,"check");key(app,SonyApp.LSK);expect(app,"list");
        // Pause while actual decryption is in flight. Its completion must not expose plaintext or restore a key.
        app.pause();app.resume();settle(app);store.inUnwrap=new CountDownLatch(1);store.releaseUnwrap=new CountDownLatch(1);
        type(app,changed);key(app,SonyApp.LSK);check(store.inUnwrap.await(5,TimeUnit.SECONDS),"Synthetic unlock worker reached bounded synchronization point");
        Object pending=field(app,"pending");app.pause();store.releaseUnwrap.countDown();
        ExecutorService worker=(ExecutorService)field(app,"worker");worker.submit(()->{}).get(20,TimeUnit.SECONDS);Handler.drain();expect(app,"locked");
        check(data(app)==null&&field(app,"session")==null&&field(pending,"result")==null,"Cancelled worker erases its result and cannot resurrect sensitive UI");
        // Also cancel a completed plaintext result that is queued for the main thread but not yet displayed.
        store.inUnwrap=null;store.releaseUnwrap=null;app.resume();settle(app);type(app,changed);key(app,SonyApp.LSK);
        Object queued=field(app,"pending");worker.submit(()->{}).get(20,TimeUnit.SECONDS);
        Object result=field(queued,"result");check(result!=null,"Completed unlock result waits for explicit main delivery");CodeMemoData queuedData=(CodeMemoData)field(result,"data");char[] queuedWord=queuedData.checkword;
        app.pause();Handler.drain();check(field(queued,"result")==null&&allZero(queuedWord)&&data(app)==null&&field(app,"session")==null,"Pause erases already queued plaintext result and prevents key restoration");
        app.restore(new Bundle());expect(app,"locked");app.destroy();check(worker.isShutdown()&&app.save().size()==0,"Destroy shuts worker down with empty saved state");
        Arrays.fill(original,'\0');Arrays.fill(changed,'\0');System.out.println("PASS "+checks+" Code memo host controller/editor lifecycle checks; Android stubs and synthetic ephemeral vault only");
    }
    private static boolean allZero(char[] chars){for(char c:chars)if(c!=0)return false;return true;}
}
