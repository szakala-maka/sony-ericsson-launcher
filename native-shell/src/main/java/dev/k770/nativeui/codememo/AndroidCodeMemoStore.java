package dev.k770.nativeui.codememo;

import android.content.Context;
import android.security.keystore.*;
import java.io.*;
import java.security.*;
import java.util.Arrays;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;

/** App-private, backup-excluded ciphertext with atomic replacement and AndroidKeyStore wrapping. */
final class AndroidCodeMemoStore implements CodeMemoVault.Storage,CodeMemoVault.DeviceWrapper {
    private static final String ALIAS="sony.native.codememo.device.v1";
    private static final byte[] AAD={0x43,0x4d,0x57,0x31};
    private final AtomicCodeMemoFile file;
    AndroidCodeMemoStore(Context context){file=new AtomicCodeMemoFile(new File(context.getNoBackupFilesDir(),"sony-codememo-v1.vault"));}
    @Override public boolean exists(){return file.exists();}
    @Override public byte[] read()throws IOException {return file.read();}
    @Override public void write(byte[] value)throws IOException {file.write(value);}
    private SecretKey key(boolean create)throws GeneralSecurityException,IOException {
        KeyStore keys=KeyStore.getInstance("AndroidKeyStore");keys.load(null);
        if(keys.containsAlias(ALIAS))return (SecretKey)keys.getKey(ALIAS,null);
        if(!create)throw new GeneralSecurityException("Device wrapping key is unavailable");
        KeyGenerator generator=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256).setRandomizedEncryptionRequired(true).build());return generator.generateKey();
    }
    @Override public byte[] wrap(byte[] value)throws GeneralSecurityException,IOException {
        // Never replace a missing key for an existing vault; this is not a reset path.
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.ENCRYPT_MODE,key(!exists()));cipher.updateAAD(AAD);
        byte[] encrypted=cipher.doFinal(value),nonce=cipher.getIV();if(nonce.length!=12)throw new GeneralSecurityException("Unsupported device nonce");
        byte[] result=new byte[4+12+encrypted.length];System.arraycopy(AAD,0,result,0,4);System.arraycopy(nonce,0,result,4,12);System.arraycopy(encrypted,0,result,16,encrypted.length);return result;
    }
    @Override public byte[] unwrap(byte[] value)throws GeneralSecurityException,IOException {
        if(value.length<32||value.length>CodeMemoVault.MAX_BYTES||!Arrays.equals(AAD,Arrays.copyOf(value,4)))throw new GeneralSecurityException("Invalid device envelope");
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.DECRYPT_MODE,key(false),new GCMParameterSpec(128,value,4,12));cipher.updateAAD(AAD);return cipher.doFinal(value,16,value.length-16);
    }
}
