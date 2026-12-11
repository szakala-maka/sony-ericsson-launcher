package dev.k770.nativeui.codememo;

import java.io.*;
import java.security.*;
import java.util.*;
import javax.crypto.*;
import javax.crypto.spec.*;

/** Native format, deliberately independent of the original firmware cipher. Worker-thread API. */
public final class CodeMemoVault {
    public static final int ITERATIONS=210000, MAX_BYTES=256*1024;
    private static final int MAGIC=0x434d5631, HEADER=4+4+16+12+4;
    private final Storage storage;
    private final DeviceWrapper device;
    private final SecureRandom random=new SecureRandom();
    public interface Storage {boolean exists();byte[] read()throws IOException;void write(byte[] ciphertext)throws IOException;}
    public interface DeviceWrapper {byte[] wrap(byte[] plaintext)throws GeneralSecurityException,IOException;byte[] unwrap(byte[] ciphertext)throws GeneralSecurityException,IOException;}
    public static final class LockedException extends GeneralSecurityException {
        private static final long serialVersionUID=1L;
        LockedException(){super("Wrong passcode or damaged vault. Stored data has been preserved.");}
    }
    public static final class Session implements AutoCloseable {
        private byte[] key,salt;
        Session(byte[] key,byte[] salt){this.key=key.clone();this.salt=salt.clone();}
        synchronized Session copy()throws GeneralSecurityException {if(key==null)throw new GeneralSecurityException("Vault is locked");return new Session(key,salt);}
        @Override public synchronized void close(){if(key!=null){Arrays.fill(key,(byte)0);Arrays.fill(salt,(byte)0);key=null;salt=null;}}
    }
    public static final class Opened implements AutoCloseable {
        public final Session session;
        public final CodeMemoData data;
        Opened(Session session,CodeMemoData data){this.session=session;this.data=data;}
        @Override public void close(){session.close();data.close();}
    }
    public CodeMemoVault(Storage storage,DeviceWrapper device){this.storage=storage;this.device=device;}
    public boolean exists(){return storage.exists();}
    public Opened create(char[] password,CodeMemoData initial)throws GeneralSecurityException,IOException {
        if(storage.exists())throw new IOException("A vault already exists. Stored data has been preserved.");
        Session session=derive(password);boolean success=false;
        try{write(session,initial);Opened result=new Opened(session,initial.copy());success=true;return result;}finally{if(!success)session.close();}
    }
    public Opened unlock(char[] password)throws GeneralSecurityException,IOException {
        validatePassword(password);byte[] outer=storage.read(),envelope=null,key=null,plain=null;
        try{
            envelope=device.unwrap(outer);if(envelope.length<HEADER+16||envelope.length>MAX_BYTES)throw new LockedException();
            DataInputStream in=new DataInputStream(new ByteArrayInputStream(envelope));
            if(in.readInt()!=MAGIC||in.readInt()!=ITERATIONS)throw new LockedException();
            byte[] salt=new byte[16],nonce=new byte[12];in.readFully(salt);in.readFully(nonce);
            int size=in.readInt();if(size!=envelope.length-HEADER)throw new LockedException();
            key=kdf(password,salt);Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE,new SecretKeySpec(key,"AES"),new GCMParameterSpec(128,nonce));cipher.updateAAD(envelope,0,HEADER);
            plain=cipher.doFinal(envelope,HEADER,size);CodeMemoData data=CodeMemoData.decode(plain);
            return new Opened(new Session(key,salt),data);
        }catch(GeneralSecurityException ex){throw new LockedException();}
        finally{wipe(outer);wipe(envelope);wipe(key);wipe(plain);}
    }
    public void save(Session session,CodeMemoData data)throws GeneralSecurityException,IOException {
        try(Session local=session.copy()){write(local,data);}
    }
    public Session changePasscode(Session current,CodeMemoData data,char[] password)throws GeneralSecurityException,IOException {
        // A live authenticated session is required even if a caller holds plaintext data.
        Session verified=current.copy();
        try{
            Session next=derive(password);boolean success=false;
            try{write(next,data);success=true;return next;}finally{if(!success)next.close();}
        }finally{verified.close();}
    }
    private Session derive(char[] password)throws GeneralSecurityException {
        validatePassword(password);byte[] salt=new byte[16];random.nextBytes(salt);byte[] key=kdf(password,salt);
        try{return new Session(key,salt);}finally{wipe(key);}
    }
    public static void validatePassword(char[] password)throws GeneralSecurityException {
        if(password==null||password.length!=4)throw new GeneralSecurityException("Enter a 4-digit passcode.");
        for(char c:password)if(c<'0'||c>'9')throw new GeneralSecurityException("Enter a 4-digit passcode.");
    }
    private static byte[] kdf(char[] password,byte[] salt)throws GeneralSecurityException {
        PBEKeySpec spec=new PBEKeySpec(password,salt,ITERATIONS,256);
        try{return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();}finally{spec.clearPassword();}
    }
    private void write(Session session,CodeMemoData data)throws GeneralSecurityException,IOException {
        byte[] plain=null,envelope=null,outer=null,ciphertext=null;
        try{
            plain=data.encode();byte[] nonce=new byte[12];random.nextBytes(nonce);
            ByteArrayOutputStream headerBytes=new ByteArrayOutputStream(HEADER);DataOutputStream header=new DataOutputStream(headerBytes);
            header.writeInt(MAGIC);header.writeInt(ITERATIONS);header.write(session.salt);header.write(nonce);header.writeInt(plain.length+16);header.flush();
            byte[] aad=headerBytes.toByteArray();Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE,new SecretKeySpec(session.key,"AES"),new GCMParameterSpec(128,nonce));cipher.updateAAD(aad);ciphertext=cipher.doFinal(plain);
            envelope=new byte[aad.length+ciphertext.length];System.arraycopy(aad,0,envelope,0,aad.length);System.arraycopy(ciphertext,0,envelope,aad.length,ciphertext.length);
            outer=device.wrap(envelope);if(outer.length>MAX_BYTES)throw new IOException("Vault exceeds storage bounds");storage.write(outer);
        }finally{wipe(plain);wipe(envelope);wipe(outer);wipe(ciphertext);}
    }
    private static void wipe(byte[] value){if(value!=null)Arrays.fill(value,(byte)0);}
}
