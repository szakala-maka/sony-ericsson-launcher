package dev.k770.nativeui.codememo;

import dev.k770.nativeui.OriginalLanguage;
import java.io.*;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;

/** Host-only bounded synthetic fixtures. Never prints passcodes, checkwords or record contents. */
public final class CodeMemoVaultTest {
    private static int checks;
    private interface Checked {void run()throws Exception;}
    private static void check(boolean value,String label){checks++;if(!value)throw new AssertionError(label);}
    private static void rejects(Checked task,String label)throws Exception {boolean rejected=false;try{task.run();}catch(IOException|GeneralSecurityException expected){rejected=true;}check(rejected,label);}
    private static final class Memory implements CodeMemoVault.Storage {
        byte[] value;boolean fail;
        public boolean exists(){return value!=null;}
        public byte[] read()throws IOException {if(value==null)throw new FileNotFoundException();return value.clone();}
        public void write(byte[] ciphertext)throws IOException {if(fail)throw new IOException("Synthetic commit failure");value=ciphertext.clone();}
    }
    private static final class EphemeralDevice implements CodeMemoVault.DeviceWrapper {
        final SecretKey key;boolean fail;
        final byte[] aad=new byte[]{0x43,0x4d,0x54,0x31};
        EphemeralDevice()throws GeneralSecurityException {KeyGenerator generator=KeyGenerator.getInstance("AES");generator.init(256);key=generator.generateKey();}
        public byte[] wrap(byte[] plain)throws GeneralSecurityException {
            if(fail)throw new GeneralSecurityException("Synthetic device failure");
            Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.ENCRYPT_MODE,key);cipher.updateAAD(aad);byte[] encrypted=cipher.doFinal(plain);
            byte[] result=new byte[12+encrypted.length];System.arraycopy(cipher.getIV(),0,result,0,12);System.arraycopy(encrypted,0,result,12,encrypted.length);return result;
        }
        public byte[] unwrap(byte[] encrypted)throws GeneralSecurityException {
            if(encrypted.length<28)throw new GeneralSecurityException("Truncated fixture envelope");Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE,key,new GCMParameterSpec(128,encrypted,0,12));cipher.updateAAD(aad);return cipher.doFinal(encrypted,12,encrypted.length-12);
        }
    }
    private static char[] pass(){char[] out=new char[4];SecureRandom r=new SecureRandom();for(int i=0;i<out.length;i++)out[i]=(char)('0'+r.nextInt(10));return out;}
    private static char[] different(char[] original){char[] out=original.clone();out[0]=(char)('0'+(out[0]-'0'+1)%10);return out;}
    private static CodeMemoData fixture(){CodeMemoData data=new CodeMemoData();data.checkword="Synthetic checkword".toCharArray();data.records.add(new CodeMemoData.Record("Synthetic \u03a9 name".toCharArray(),"Synthetic\nmultiline \ud83d\udd10 value".toCharArray()));return data;}
    private static boolean same(CodeMemoData a,CodeMemoData b){
        if(!Arrays.equals(a.checkword,b.checkword)||a.records.size()!=b.records.size())return false;
        for(int i=0;i<a.records.size();i++)if(!Arrays.equals(a.records.get(i).name,b.records.get(i).name)||!Arrays.equals(a.records.get(i).code,b.records.get(i).code))return false;return true;
    }
    private static void roundTrip(CodeMemoVault vault,char[] password,CodeMemoData expected,String label)throws Exception {try(CodeMemoVault.Opened opened=vault.unlock(password)){check(same(opened.data,expected),label);}}
    private static byte[] intAt(byte[] data,int at,int value){byte[] out=data.clone();out[at]=(byte)(value>>>24);out[at+1]=(byte)(value>>>16);out[at+2]=(byte)(value>>>8);out[at+3]=(byte)value;return out;}
    private static void containsNoPlaintext(byte[] file,CodeMemoData data){
        byte[] ascii=new String(data.checkword).getBytes(java.nio.charset.StandardCharsets.UTF_8);
        boolean found=false;for(int i=0;i+ascii.length<=file.length;i++){boolean same=true;for(int j=0;j<ascii.length;j++)same&=file[i+j]==ascii[j];found|=same;}check(!found,"No UTF-8 checkword in stored ciphertext");
    }
    public static void main(String[] args)throws Exception {
        char[] original=pass(),wrong=different(original),changed=different(wrong);Memory memory=new Memory();EphemeralDevice wrapper=new EphemeralDevice();
        CodeMemoVault vault=new CodeMemoVault(memory,wrapper);CodeMemoData initial=fixture();
        check(!vault.exists(),"First-use is absent");
        for(char[] invalid:new char[][]{new char[0],new char[3],new char[5],new char[]{'a','b','c','d'}})rejects(()->CodeMemoVault.validatePassword(invalid),"Invalid passcode shape rejected");
        CodeMemoVault.Opened opened=vault.create(original,initial);check(vault.exists(),"Create commits vault");containsNoPlaintext(memory.value,initial);
        roundTrip(new CodeMemoVault(memory,wrapper),original,initial,"Cold object authenticated Unicode roundtrip");
        byte[] committed=memory.value.clone();rejects(()->vault.create(original,initial),"Cannot overwrite existing vault through first-use");check(Arrays.equals(memory.value,committed),"Duplicate create preserves bytes");
        rejects(()->vault.unlock(wrong),"One known synthetic wrong passcode rejected");check(Arrays.equals(committed,memory.value),"Wrong pass preserves exact ciphertext");
        EphemeralDevice otherDevice=new EphemeralDevice();rejects(()->new CodeMemoVault(memory,otherDevice).unlock(original),"A different device key cannot unwrap vault");
        for(int n=0;n<committed.length;n++){memory.value=Arrays.copyOf(committed,n);byte[] before=memory.value.clone();rejects(()->vault.unlock(original),"Every truncated ciphertext prefix rejected");check(Arrays.equals(before,memory.value),"Truncation rejection does not reset or rewrite");}
        for(int n=0;n<committed.length;n++){memory.value=committed.clone();memory.value[n]^=1;rejects(()->vault.unlock(original),"Every outer ciphertext or nonce byte tamper rejected");}
        memory.value=committed.clone();byte[] envelope=wrapper.unwrap(committed);
        for(int at:new int[]{0,4,8,23,24,35,36,39,40,envelope.length-1}){
            byte[] corrupt=envelope.clone();corrupt[at]^=1;memory.value=wrapper.wrap(corrupt);rejects(()->vault.unlock(original),"Inner header, salt, nonce, size and GCM tag tamper rejected");
        }
        memory.value=committed.clone();CodeMemoData edited=initial.copy();edited.records.get(0).close();edited.records.set(0,new CodeMemoData.Record("Edited synthetic name".toCharArray(),"Edited synthetic value".toCharArray()));
        vault.save(opened.session,edited);byte[] second=memory.value.clone(),secondEnvelope=wrapper.unwrap(second);
        check(!Arrays.equals(committed,second),"Save gets fresh outer encryption");check(!Arrays.equals(Arrays.copyOfRange(envelope,24,36),Arrays.copyOfRange(secondEnvelope,24,36)),"Save gets a fresh password-layer nonce");
        roundTrip(vault,original,edited,"Edited record survives cold read");
        Memory separate=new Memory();CodeMemoVault otherVault=new CodeMemoVault(separate,wrapper);
        try(CodeMemoVault.Opened other=otherVault.create(original,initial)){check(same(other.data,initial),"Independent vault authenticated data retained");byte[] differentEnvelope=wrapper.unwrap(separate.value);check(!Arrays.equals(Arrays.copyOfRange(envelope,8,24),Arrays.copyOfRange(differentEnvelope,8,24)),"New vault gets an independent random salt");}
        memory.fail=true;rejects(()->vault.save(opened.session,initial),"Failed write is reported");check(Arrays.equals(second,memory.value),"Failed write preserves committed bytes");
        rejects(()->vault.changePasscode(opened.session,edited,changed),"Failed passcode replacement is reported");check(Arrays.equals(second,memory.value),"Failed passcode replacement preserves vault");memory.fail=false;
        roundTrip(vault,original,edited,"Original passcode still works after failed change");
        wrapper.fail=true;rejects(()->vault.save(opened.session,initial),"Device wrapping failure is reported");wrapper.fail=false;check(Arrays.equals(second,memory.value),"Device failure preserves committed bytes");
        CodeMemoVault.Session newSession=vault.changePasscode(opened.session,edited,changed);opened.session.close();
        byte[] newEnvelope=wrapper.unwrap(memory.value);check(!Arrays.equals(Arrays.copyOfRange(secondEnvelope,8,24),Arrays.copyOfRange(newEnvelope,8,24)),"Passcode change refreshes salt");
        rejects(()->vault.unlock(original),"Known old passcode fails after committed replacement");roundTrip(vault,changed,edited,"Changed passcode retains records and checkword");
        CodeMemoData deleted=edited.copy();deleted.records.remove(0).close();vault.save(newSession,deleted);roundTrip(vault,changed,deleted,"Confirmed record deletion persists empty list and checkword");
        byte[] beforeClose=memory.value.clone();newSession.close();rejects(()->vault.save(newSession,initial),"Closed session cannot save");rejects(()->vault.changePasscode(newSession,initial,original),"Closed session cannot change passcode");check(Arrays.equals(beforeClose,memory.value),"Closed session operations preserve bytes");
        CodeMemoData erase=fixture();char[] eraseWord=erase.checkword,eraseName=erase.records.get(0).name,eraseCode=erase.records.get(0).code;erase.close();check(allZero(eraseWord)&&allZero(eraseName)&&allZero(eraseCode)&&erase.records.isEmpty(),"Plaintext arrays erased on close");
        byte[] encoded=initial.encode();for(int n=0;n<encoded.length;n++){final byte[] cut=Arrays.copyOf(encoded,n);rejects(()->CodeMemoData.decode(cut),"Every truncated plaintext record prefix rejected");}
        rejects(()->CodeMemoData.decode(intAt(encoded,0,2)),"Unknown content version rejected");rejects(()->CodeMemoData.decode(intAt(encoded,4,Integer.MAX_VALUE)),"Oversized text length rejected before allocation");
        rejects(()->CodeMemoData.decode(Arrays.copyOf(encoded,encoded.length+1)),"Trailing bytes rejected");
        CodeMemoData bounds=fixture();bounds.checkword=new char[CodeMemoData.MAX_CHECKWORD+1];rejects(bounds::encode,"Oversized checkword rejected");bounds.close();bounds=fixture();for(int i=1;i<=CodeMemoData.MAX_RECORDS;i++)bounds.records.add(initial.records.get(0).copy());final CodeMemoData tooMany=bounds;rejects(tooMany::encode,"Capacity bound enforced");bounds.close();
        testAtomicFiles(original,changed,initial,edited,wrapper);
        if(args.length>0)testLanguage(args[0]);
        opened.close();initial.close();edited.close();deleted.close();CodeMemoData.wipe(original);CodeMemoData.wipe(wrong);CodeMemoData.wipe(changed);Arrays.fill(encoded,(byte)0);
        System.out.println("PASS "+checks+" Code memo host checks; synthetic ephemeral fixtures only; no Android device or existing vault accessed");
    }
    private static boolean allZero(char[] value){for(char c:value)if(c!=0)return false;return true;}
    private static void testAtomicFiles(char[] original,char[] changed,CodeMemoData initial,CodeMemoData edited,EphemeralDevice wrapper)throws Exception {
        Path root=Files.createTempDirectory("sony-codememo-synthetic-");File file=root.resolve("fixture.vault").toFile();Path pending=root.resolve("fixture.vault.pending");
        try{
            AtomicCodeMemoFile storage=new AtomicCodeMemoFile(file);CodeMemoVault vault=new CodeMemoVault(storage,wrapper);
            try(CodeMemoVault.Opened open=vault.create(original,initial)){
                byte[] committed=storage.read();roundTrip(new CodeMemoVault(new AtomicCodeMemoFile(file),wrapper),original,initial,"Actual file cold read");
                AtomicCodeMemoFile failed=new AtomicCodeMemoFile(file,p->{check(!Arrays.equals(Files.readAllBytes(p),committed),"Replacement contains fresh ciphertext before commit");Files.write(p,new byte[]{1,2,3},StandardOpenOption.TRUNCATE_EXISTING);throw new IOException("Synthetic partial-write and pre-rename failure");});
                CodeMemoVault failing=new CodeMemoVault(failed,wrapper);rejects(()->failing.save(open.session,edited),"Actual partial pending write and failed replace reported");
                check(Arrays.equals(committed,storage.read())&&!Files.exists(pending),"Atomic failed write preserves exact committed file and cleans pending ciphertext");
                rejects(()->failing.changePasscode(open.session,edited,changed),"Atomic failed passcode replacement reported");roundTrip(vault,original,initial,"Failed file passcode replacement retains old authenticated content");
                vault.save(open.session,edited);roundTrip(new CodeMemoVault(new AtomicCodeMemoFile(file),wrapper),original,edited,"Actual file atomic replacement survives reopen");
                Files.write(pending,new byte[]{4,5,6});roundTrip(vault,original,edited,"Orphan ciphertext pending file never replaces committed vault on read");
            }
        }finally{Files.deleteIfExists(pending);Files.deleteIfExists(file.toPath());Files.deleteIfExists(root);}
    }
    private static void testLanguage(String path)throws Exception {
        OriginalLanguage language=OriginalLanguage.read(Files.newInputStream(Paths.get(path)));
        String[] original={"New code","Change passcode","Checkword:","Code:","Repeat code:","Delete code","Delete code?","Edit code","New passcode:","New checkword:","Please wait","Passcode\nchanged","Passcode:","Name:","Code memo is full.\nDelete unused\ncodes and try\nagain.","Enter a 4-digit passcode and then a checkword, for confirming a correctly entered passcode.","Codes do not\nmatch"};
        for(int i=0;i<original.length;i++){int slot=i<2?1013+i*2:i<=4?1014+i:i<=9?1016+i:i==10?1026:i==11?1027:i==12?1028:i==13?1029:i==14?1030:i==15?1031:1032;check(original[i].equals(language.slot(slot).text),"Code memo English label source verified at slot "+slot);}
        check("Code memo".equals(language.slot(3556).text),"Original Code memo title source verified");
    }
}
