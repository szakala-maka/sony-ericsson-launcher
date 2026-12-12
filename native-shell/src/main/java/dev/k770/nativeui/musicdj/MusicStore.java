package dev.k770.nativeui.musicdj;

import java.io.*;
import java.nio.*;
import java.nio.charset.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.CRC32;

/** Versioned app-private compositions; atomic replacement never truncates the previous melody. */
public final class MusicStore {
    public static final int VERSION=1,MAX_FILES=256,MAX_BYTES=8192;
    private final Path directory;
    public static final class Entry {
        public final String name;
        public final MusicComposition composition;
        public Entry(String name,MusicComposition composition){validateName(name);if(composition==null)throw new IllegalArgumentException("Missing composition");this.name=name;this.composition=composition.copy();}
    }
    public MusicStore(java.io.File directory)throws IOException{this.directory=directory.toPath().toAbsolutePath().normalize();if(Files.isSymbolicLink(this.directory))throw new IOException("Music folder is a symbolic link");Files.createDirectories(this.directory);if(!Files.isDirectory(this.directory,LinkOption.NOFOLLOW_LINKS))throw new IOException("Music folder unavailable");}
    public static void validateName(String name){if(name==null||name.trim().isEmpty()||name.length()>80||!name.equals(name.trim()))throw new IllegalArgumentException("Enter a melody name");for(int i=0;i<name.length();i++){char ch=name.charAt(i);if(ch<32||ch==127||"/\\:*?\"<>|".indexOf(ch)>=0)throw new IllegalArgumentException("Illegal characters in filename");if(Character.isHighSurrogate(ch)){if(++i>=name.length()||!Character.isLowSurrogate(name.charAt(i)))throw new IllegalArgumentException("Invalid name");}else if(Character.isLowSurrogate(ch))throw new IllegalArgumentException("Invalid name");}}
    private Path file(String name)throws IOException{validateName(name);return directory.resolve(OriginalMusicPatterns.sha(name.getBytes(StandardCharsets.UTF_8))+".sdj");}
    public boolean exists(String name)throws IOException{return Files.exists(file(name),LinkOption.NOFOLLOW_LINKS);}
    public List<String> list()throws IOException{List<String> names=new ArrayList<>();try(DirectoryStream<Path> files=Files.newDirectoryStream(directory,"*.sdj")){for(Path p:files){if(names.size()>=MAX_FILES)throw new IOException("Too many saved melodies");Entry e=read(p);if(!p.equals(file(e.name)))throw new IOException("Saved melody filename mismatch");names.add(e.name);}}Collections.sort(names,String.CASE_INSENSITIVE_ORDER);return names;}
    public Entry load(String name)throws IOException{Entry e=read(file(name));if(!e.name.equals(name))throw new IOException("Saved melody name mismatch");return e;}
    private Entry read(Path p)throws IOException{if(Files.isSymbolicLink(p)||!Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS)||Files.size(p)>MAX_BYTES)throw new IOException("Invalid saved melody");try(InputStream in=Files.newInputStream(p)){return decode(MusicMidi.read(in,MAX_BYTES));}}
    public void save(Entry entry,boolean replace)throws IOException{
        Path target=file(entry.name);if(Files.isSymbolicLink(target))throw new IOException("Invalid saved melody");if(!replace&&Files.exists(target,LinkOption.NOFOLLOW_LINKS))throw new java.nio.file.FileAlreadyExistsException(entry.name);if(!Files.exists(target)&&list().size()>=MAX_FILES)throw new IOException("Music folder is full");byte[] bytes=encode(entry);Path temporary=Files.createTempFile(directory,"musicdj-",".pending");
        try{try(FileOutputStream output=new FileOutputStream(temporary.toFile())){output.write(bytes);output.getFD().sync();}
            try{if(replace)Files.move(temporary,target,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);else Files.move(temporary,target,StandardCopyOption.ATOMIC_MOVE);}
            catch(AtomicMoveNotSupportedException unavailable){if(replace)Files.move(temporary,target,StandardCopyOption.REPLACE_EXISTING);else Files.move(temporary,target);}
        }finally{Files.deleteIfExists(temporary);}
    }
    public void delete(String name)throws IOException{Path p=file(name);load(name);Files.delete(p);}
    public static byte[] encode(Entry entry)throws IOException{
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();DataOutputStream out=new DataOutputStream(bytes);out.writeInt(0x53444a31);out.writeShort(VERSION);byte[] name=entry.name.getBytes(StandardCharsets.UTF_8);out.writeShort(name.length);out.write(name);out.writeShort(entry.composition.tempo());
        for(int t=0;t<4;t++){int count=entry.composition.length(t);out.writeShort(count);for(int c=0;c<count;c++)out.writeByte(entry.composition.get(t,c));}out.flush();CRC32 crc=new CRC32();crc.update(bytes.toByteArray());out.writeInt((int)crc.getValue());return bytes.toByteArray();
    }
    public static Entry decode(byte[] bytes)throws IOException{
        if(bytes==null||bytes.length<23||bytes.length>MAX_BYTES)throw new IOException("Invalid saved melody length");CRC32 crc=new CRC32();crc.update(bytes,0,bytes.length-4);DataInputStream in=new DataInputStream(new ByteArrayInputStream(bytes));try{
            if(in.readInt()!=0x53444a31||in.readUnsignedShort()!=VERSION)throw new IOException("Unsupported saved melody version");int n=in.readUnsignedShort();if(n>320||n>in.available()-14)throw new IOException("Invalid saved melody name");byte[] name=new byte[n];in.readFully(name);String text;
            try{text=StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(name)).toString();}catch(CharacterCodingException ex){throw new IOException("Invalid saved melody name encoding",ex);}MusicComposition c=new MusicComposition();c.tempo(in.readUnsignedShort());
            for(int t=0;t<4;t++){int count=in.readUnsignedShort();if(count>MusicComposition.MAX_COLUMNS||count>in.available()-4)throw new IOException("Invalid saved melody lane");for(int col=0;col<count;col++)c.place(t,col,in.readUnsignedByte());}if(in.available()!=4||Integer.toUnsignedLong(in.readInt())!=crc.getValue())throw new IOException("Saved melody checksum mismatch");return new Entry(text,c);
        }catch(EOFException|IllegalArgumentException ex){throw new IOException("Malformed saved melody",ex);}
    }
}
