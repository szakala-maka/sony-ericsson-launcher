package dev.k770.nativeui.files;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import dev.k770.nativeui.files.FilesTransfer.Info;
import dev.k770.nativeui.files.FilesTransfer.Job;

/** Real disposable directories, no emulator or Android dependencies. */
public final class LocalFilesTest {
    private static int checks;
    private interface Action {void run() throws Exception;}
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);checks++;}
    private static void denied(Action action,String message) throws Exception {
        try{action.run();throw new AssertionError(message);}catch(IOException expected){checks++;}
    }
    private static final class Permission implements LocalFiles.Access {
        boolean allowed=true;
        @Override public void check(boolean write) throws IOException {
            if(!allowed)throw new IOException("Access revoked.");
        }
    }
    public static void main(String[] args) throws Exception {
        Path test=Files.createTempDirectory("sony-local-files-").toRealPath();
        try{
            Path first=Files.createDirectory(test.resolve("Phone")),second=Files.createDirectory(test.resolve("Phone2"));
            Path restricted=Files.createDirectory(test.resolve("ReadOnly"));
            LocalFiles.Root phone=new LocalFiles.Root(first.toFile(),"Phone",true);
            LocalFiles.Root card=new LocalFiles.Root(second.toFile(),"Card",true);
            LocalFiles.Root readOnly=new LocalFiles.Root(restricted.toFile(),"ReadOnly",false);
            Permission grant=new Permission();
            String root=first.toString(),dest=second.toString();
            try(LocalFiles store=new LocalFiles(Arrays.asList(phone,card,readOnly),grant)){
                check(store.info(root).directory&&!store.info(root).deletable,"protected root");
                denied(()->store.delete(root),"empty mounted root was deleted");
                denied(()->store.rename(root,"changed"),"root was renamed");
                denied(()->store.info(test.toString()),"parent traversal");
                denied(()->store.info(first.resolve("..").resolve("Phone2").toString()),"dot traversal");
                denied(()->store.create(root,"text/plain","../outside"),"unsafe name");
                denied(()->store.create(restricted.toString(),"text/plain","new.txt"),"read-only root");
                check(!store.info(restricted.toString()).creatable,"read-only flags");
                try(LocalFiles one=new LocalFiles(Collections.singletonList(phone),grant)){
                    denied(()->one.children(dest),"prefix sibling must not match Phone");
                }
                String folder=store.create(root,LocalFiles.DIRECTORY,"Pictures");
                String source=store.create(folder,"text/plain","a b#.txt");
                byte[] original="Hello, Sony".getBytes(StandardCharsets.UTF_8);
                try(OutputStream out=store.write(source)){out.write(original);}
                check(store.children(folder).size()==1,"listing");
                check(store.info(source).regular&&store.info(source).size==original.length,"regular metadata");
                denied(()->store.write(source),"destination re-opened");
                denied(()->store.create(folder,"text/plain","a b#.txt"),"existing destination overwritten");
                denied(()->store.delete(folder),"nonempty directory deleted");
                check(Arrays.equals(original,Files.readAllBytes(Paths.get(source))),"source unchanged");
                Info selected=store.info(source);
                String copied=FilesTransfer.run(store,source,dest,"copy.txt",false,new Job(),selected);
                check(copied.startsWith("Copied"),copied);
                Path copy=second.resolve("copy.txt");
                check(Arrays.equals(original,Files.readAllBytes(copy)),"copied bytes");
                String conflict=FilesTransfer.run(store,source,dest,"COPY.txt",true,new Job(),selected);
                check(conflict.contains("already exists")&&Files.exists(Paths.get(source)),"case-only conflict");
                String moved=FilesTransfer.run(store,source,dest,"moved.txt",true,new Job(),selected);
                check(moved.startsWith("Moved")&&!Files.exists(Paths.get(source)),moved);
                check(Arrays.equals(original,Files.readAllBytes(second.resolve("moved.txt"))),"moved bytes");
                check(store.delete(folder),"delete empty folder");
                denied(()->store.rename(copy.toString(),"moved.txt"),"rename overwrote destination");
                String renamed=store.rename(copy.toString(),"renamed.txt");
                check(!Files.exists(copy)&&store.info(renamed).name.equals("renamed.txt"),"rename");
                Info old=store.info(renamed);
                Files.write(Paths.get(renamed),new byte[]{0},StandardOpenOption.APPEND);
                String stale=FilesTransfer.run(store,renamed,root,"stale.txt",true,new Job(),old);
                check(stale.contains("changed")&&!Files.exists(first.resolve("stale.txt")),"stale selection");
                grant.allowed=false;
                denied(()->store.read(renamed),"revoked read");
                denied(()->store.delete(renamed),"revoked delete");
                denied(()->store.create(root,"text/plain","revoked"),"revoked creation");
                denied(()->store.children(root),"revoked listing");
                grant.allowed=true;
                check(store.info(renamed).regular,"restored permission");
                check(LocalFiles.mime("Blue.THM").contains("theme"),"theme MIME");
                check(LocalFiles.mime("wallpaper.PNG").startsWith("image/"),"picture MIME");
                Path mounted=args.length==0?first:Paths.get(args[0]);
                Path link=mounted.resolve("Alias");
                if(args.length==0)Files.createSymbolicLink(link,second);
                LocalFiles.Root linked=new LocalFiles.Root(mounted.toFile(),"Test",true);
                try(LocalFiles confined=new LocalFiles(Collections.singletonList(linked),grant)){
                    Path child=link.resolve(args.length==0?"renamed.txt":"private.txt");
                    check(Files.isRegularFile(child),"linked fixture");
                    denied(()->confined.info(link.toString()),"linked directory");
                    denied(()->confined.info(child.toString()),"linked ancestor");
                    denied(()->confined.delete(child.toString()),"linked deletion");
                    denied(()->confined.create(link.toString(),"text/plain","escape.txt"),"linked creation");
                    check(!confined.children(mounted.toString()).get(0).directory,"link not navigable");
                }
            }
        }finally{
            try(java.util.stream.Stream<Path> paths=Files.walk(test)){
                for(Path item:paths.sorted(Comparator.reverseOrder()).toArray(Path[]::new))Files.deleteIfExists(item);
            }
        }
        System.out.println("PASS "+checks+" direct storage checks");
    }
}
