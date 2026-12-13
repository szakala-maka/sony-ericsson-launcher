package dev.k770.nativeui.files;

import java.io.*;
import java.net.URLConnection;
import java.nio.channels.Channels;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.*;
import dev.k770.nativeui.files.FilesTransfer.Info;

/** Direct shared storage only. Handles are absolute paths, never outgoing intent URIs.
 * One instance per worker operation, including the entire lifetime of a transfer. */
final class LocalFiles implements FilesTransfer.Store, Closeable {
    static final String DIRECTORY="vnd.android.document/directory";
    static final class Root {
        final Path path;
        final String label;
        final boolean writable,primary;
        Root(File directory,String label,boolean writable) throws IOException {
            this(directory,label,writable,true);
        }
        Root(File directory,String label,boolean writable,boolean primary) throws IOException {
            this.primary=primary;
            path=directory.toPath().toRealPath();
            if(path.getParent()==null||!Files.isDirectory(path))throw new IOException("Storage unavailable.");
            this.label=label;this.writable=writable;
        }
    }
    interface Access {void check(boolean write) throws IOException;}
    private final List<Root> roots;
    private final Access access;
    private OutputStream pending;
    private Info created;
    LocalFiles(List<Root> roots,Access access){this.roots=roots;this.access=access;}

    private Root require(Path path,boolean write) throws IOException {
        access.check(write);
        if(!path.isAbsolute()||!path.normalize().equals(path))throw new IOException("Invalid storage path.");
        for(Root root:roots)if(path.startsWith(root.path)){
            if(write&&!root.writable)throw new IOException("Storage is read-only.");
            // Reject links even if they happen to point back into the same mounted root.
            if(!path.equals(path.toRealPath())||Files.isSymbolicLink(path))
                throw new IOException("Linked paths cannot be used.");
            return root;
        }
        throw new IOException("Storage is no longer mounted. Go back to File manager.");
    }
    static String mime(String name) {
        String lower=name.toLowerCase(Locale.ROOT);
        if(lower.endsWith(".thm"))return "application/vnd.sonyericsson.theme";
        if(lower.endsWith(".mp4")||lower.endsWith(".m4v"))return "video/mp4";
        if(lower.endsWith(".3gp")||lower.endsWith(".3gpp"))return "video/3gpp";
        if(lower.endsWith(".mkv"))return "video/x-matroska";
        if(lower.endsWith(".webm"))return "video/webm";
        if(lower.endsWith(".webp"))return "image/webp";
        if(lower.endsWith(".heic"))return "image/heic";
        if(lower.endsWith(".heif"))return "image/heif";
        if(lower.endsWith(".avif"))return "image/avif";
        if(lower.endsWith(".bmp"))return "image/bmp";
        String mime=URLConnection.guessContentTypeFromName(lower);
        return mime==null?"application/octet-stream":mime;
    }
    private Info describe(Path path,Root root) throws IOException {
        BasicFileAttributes attr=Files.readAttributes(path,BasicFileAttributes.class,LinkOption.NOFOLLOW_LINKS);
        boolean directory=attr.isDirectory()&&!attr.isOther(),regular=attr.isRegularFile(),mount=path.equals(root.path);
        String name=mount?root.label:path.getFileName().toString();
        boolean writable=root.writable&&(directory||regular)&&Files.isWritable(path);
        String identity="local:"+ (attr.fileKey()==null?path:attr.fileKey());
        return new Info(path.toString(),identity,name,directory?DIRECTORY:mime(name),
                regular?attr.size():-1,attr.lastModifiedTime().toMillis(),directory,regular,writable,
                !mount&&(directory||regular)&&root.writable&&Files.isWritable(path.getParent()),directory&&writable);
    }
    @Override public Info info(String value) throws IOException {
        Path path=Paths.get(value);return describe(path,require(path,false));
    }
    @Override public List<Info> children(String value) throws IOException {return children(value,null);}
    List<Info> children(String value,FilesTransfer.RowCheck check) throws IOException {
        Path path=Paths.get(value);Root root=require(path,false);
        List<Info> rows=new ArrayList<>();
        try(DirectoryStream<Path> stream=Files.newDirectoryStream(path)){
            for(Path child:stream){
                // Even a blocked Android/data child or a link must count towards non-emptiness.
                try{rows.add(describe(child,root));}
                catch(IOException|SecurityException blocked){
                    rows.add(new Info(child.toString(),"blocked:"+child,child.getFileName().toString(),
                            "Unavailable",-1,-1,false,false,false,false,false));
                }
                if(check!=null)check.check(rows);
            }
        }
        access.check(false);
        return rows;
    }
    @Override public String create(String folder,String mime,String name) throws IOException {
        Path parent=Paths.get(folder);require(parent,true);
        Path path=parent.resolve(FilesTransfer.validName(name));
        if(!parent.equals(path.getParent()))throw new IOException("Invalid file name.");
        if(DIRECTORY.equals(mime))Files.createDirectory(path);
        else {
            if(pending!=null)throw new IOException("Another destination is open.");
            // Hold the exclusively created file open across conflict checks. Never reopen by name for writing.
            pending=Channels.newOutputStream(Files.newByteChannel(path,StandardOpenOption.CREATE_NEW,
                    StandardOpenOption.WRITE,LinkOption.NOFOLLOW_LINKS));
            created=info(path.toString());
        }
        return path.toString();
    }
    @Override public OutputStream write(String value) throws IOException {
        require(Paths.get(value),true);
        if(pending==null||!created.uri.equals(value)||!created.sameVersion(info(value)))
            throw new IOException("New destination changed. No write started.");
        OutputStream result=pending;pending=null;return result;
    }
    @Override public void close() throws IOException {if(pending!=null)pending.close();}
    @Override public InputStream read(String value) throws IOException {
        if(!info(value).regular)throw new IOException("Only regular files can be read.");
        return Channels.newInputStream(Files.newByteChannel(Paths.get(value),StandardOpenOption.READ,LinkOption.NOFOLLOW_LINKS));
    }
    private Path mutable(String value) throws IOException {
        Path path=Paths.get(value);Root root=require(path,true);
        if(path.equals(root.path)||!describe(path,root).deletable)throw new IOException("Cannot change this item.");
        return path;
    }
    @Override public boolean delete(String value) throws IOException {
        Files.delete(mutable(value));return true; // Never recursive.
    }
    String rename(String value,String name) throws IOException {
        Path from=mutable(value),to=from.resolveSibling(FilesTransfer.validName(name));
        if(!from.getParent().equals(to.getParent()))throw new IOException("Invalid file name.");
        return Files.move(from,to).toString(); // No REPLACE_EXISTING.
    }
}
