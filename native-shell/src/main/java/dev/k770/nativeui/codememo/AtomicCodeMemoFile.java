package dev.k770.nativeui.codememo;

import java.io.*;
import java.nio.file.*;

/** Encrypted bytes only. Refuses a non-atomic fallback if the filesystem cannot replace atomically. */
final class AtomicCodeMemoFile implements CodeMemoVault.Storage {
    interface BeforeReplace {void run(Path pending)throws IOException;}
    private final Path base,pending;
    private final BeforeReplace beforeReplace;
    AtomicCodeMemoFile(File file){this(file,null);}
    AtomicCodeMemoFile(File file,BeforeReplace beforeReplace){base=file.toPath();pending=file.toPath().resolveSibling(file.getName()+".pending");this.beforeReplace=beforeReplace;}
    @Override public boolean exists(){return Files.exists(base);}
    @Override public byte[] read()throws IOException {
        try(InputStream in=Files.newInputStream(base);ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] buffer=new byte[4096];int n;while((n=in.read(buffer))!=-1){if(out.size()+n>CodeMemoVault.MAX_BYTES)throw new IOException("Vault file is too large");out.write(buffer,0,n);}return out.toByteArray();
        }
    }
    @Override public void write(byte[] ciphertext)throws IOException {
        if(ciphertext.length>CodeMemoVault.MAX_BYTES)throw new IOException("Vault exceeds storage bounds");
        Files.createDirectories(base.getParent());
        try{
            try(FileOutputStream out=new FileOutputStream(pending.toFile())){out.write(ciphertext);out.flush();out.getFD().sync();}
            if(beforeReplace!=null)beforeReplace.run(pending);
            Files.move(pending,base,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        }catch(IOException|RuntimeException ex){try{Files.deleteIfExists(pending);}catch(IOException ignored){/* Ciphertext only; preserve original failure and committed vault. */}throw ex;}
    }
}
