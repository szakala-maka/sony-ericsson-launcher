package dev.k770.nativeui.email;

import android.content.Context;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.AtomicFile;
import java.io.*;
import java.security.*;
import java.util.Arrays;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;

/** Private no-backup, atomic AES-GCM store; key material stays in Android Keystore. */
final class EmailStore implements EmailEngine.Persistence {
    private static final String ALIAS="sony-email-v1";
    private final AtomicFile file;
    EmailStore(Context context){file=new AtomicFile(new File(context.getNoBackupFilesDir(),"sony-email-v1.gcm"));}
    private SecretKey key(boolean create)throws GeneralSecurityException,IOException {
        KeyStore keys=KeyStore.getInstance("AndroidKeyStore");keys.load(null);java.security.Key key=keys.getKey(ALIAS,null);if(key instanceof SecretKey)return (SecretKey)key;if(!create)throw new KeyStoreException("Mail key unavailable.");
        KeyGenerator generator=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");generator.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setRandomizedEncryptionRequired(true).build());return generator.generateKey();
    }
    @Override public EmailData load()throws IOException {
        if(!file.getBaseFile().exists()&&!new File(file.getBaseFile().getPath()+".bak").exists())return new EmailData();
        try(InputStream in=file.openRead();ByteArrayOutputStream bytes=new ByteArrayOutputStream()){
            byte[] buffer=new byte[8192];int n;while((n=in.read(buffer))!=-1){if(bytes.size()+n>EmailCodec.MAX_STORE+64)throw new IOException("Stored mail exceeds its limit.");bytes.write(buffer,0,n);}byte[] encrypted=bytes.toByteArray();if(encrypted.length<29||encrypted[0]!=1)throw new IOException("Unknown encrypted mail format.");Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.DECRYPT_MODE,key(false),new GCMParameterSpec(128,Arrays.copyOfRange(encrypted,1,13)));cipher.updateAAD(new byte[]{83,69,77,49});byte[] plain=cipher.doFinal(encrypted,13,encrypted.length-13);try{return EmailCodec.decode(plain);}finally{Arrays.fill(plain,(byte)0);}
        }catch(GeneralSecurityException invalid){throw new IOException("Protected mail could not be opened. Existing data was preserved.");}
    }
    @Override public void save(EmailData data)throws IOException {
        byte[] plain=EmailCodec.encode(data);FileOutputStream stream=null;try{Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.ENCRYPT_MODE,key(true));cipher.updateAAD(new byte[]{83,69,77,49});byte[] encrypted=cipher.doFinal(plain);byte[] iv=cipher.getIV();if(iv.length!=12)throw new GeneralSecurityException("Unexpected nonce length.");stream=file.startWrite();stream.write(1);stream.write(iv);stream.write(encrypted);stream.getFD().sync();file.finishWrite(stream);stream=null;
            // AtomicFile can log a failed rename without throwing. Require the new nonce
            // and length to be visible before allowing the worker to proceed to SMTP.
            try(DataInputStream check=new DataInputStream(file.openRead())){
                int version=check.readUnsignedByte();byte[] persisted=new byte[12];check.readFully(persisted);
                if(version!=1||!Arrays.equals(iv,persisted)||file.getBaseFile().length()!=13L+encrypted.length)
                    throw new IOException("Protected mail write could not be verified.");
            }}
        catch(GeneralSecurityException failure){if(stream!=null)file.failWrite(stream);throw new IOException("Protected mail could not be saved.");}catch(IOException|RuntimeException failure){if(stream!=null)file.failWrite(stream);throw failure;}finally{Arrays.fill(plain,(byte)0);}
    }
}
