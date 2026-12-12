package dev.k770.nativeui.files;

import java.io.IOException;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributeView;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Locale;
import static java.nio.file.LinkOption.NOFOLLOW_LINKS;

/** Metadata only. A single worker owns this object until it publishes the finished totals. */
final class MemoryStatusScan {
    static final String[] NAMES={"Camera album","Pictures","Music","Games","Videos","Applications",
            "Themes","Web pages","Other","Messages","Downloads","My friends"};
    final long[] bytes=new long[NAMES.length];
    final int[] count=new int[NAMES.length];
    boolean partial;
    private int remaining;
    private final long deadline;

    MemoryStatusScan(){this(20000,8000);}
    MemoryStatusScan(int limit,long milliseconds){
        remaining=limit;
        deadline=System.nanoTime()+milliseconds*1000000L;
    }
    private boolean stopped(){
        if(remaining<0||Thread.currentThread().isInterrupted()||System.nanoTime()-deadline>=0){
            partial=true;return true;
        }
        return false;
    }
    static String size(long n){
        if(n<1024)return n+" B";
        long unit=1024;
        String suffix="KB";
        for(String larger:new String[]{"MB","GB","TB","PB","EB"}){
            if(n/unit<1024)break;
            unit*=1024;
            suffix=larger;
        }
        return (unit>1024&&n/unit<10?String.format(Locale.ROOT,"%.1f",(double)n/unit):Long.toString(n/unit))+" "+suffix;
    }
    private static int category(Path path,boolean directory){
        String name=path.getFileName().toString().toLowerCase(Locale.ROOT);
        if(directory){
            switch(name){
                case "dcim":case "camera album":return 0;
                case "pictures":return 1;
                case "music":case "ringtones":case "alarms":case "notifications":case "podcasts":return 2;
                case "games":return 3;
                case "movies":case "videos":return 4;
                case "applications":return 5;
                case "themes":return 6;
                case "web pages":return 7;
                case "messages":return 9;
                case "download":case "downloads":return 10;
                case "my friends":return 11;
                default:return -1;
            }
        }
        int dot=name.lastIndexOf('.');
        if(dot<0)return 8;
        switch(name.substring(dot+1)){
            case "jpg":case "jpeg":case "png":case "gif":case "bmp":case "webp":case "heic":case "avif":return 1;
            case "mp3":case "m4a":case "aac":case "flac":case "ogg":case "wav":case "mid":case "amr":return 2;
            case "mp4":case "3gp":case "mkv":case "avi":case "webm":return 4;
            case "apk":case "jar":case "jad":return 5;
            case "thm":return 6;
            case "html":case "htm":case "url":return 7;
            default:return 8;
        }
    }

    void add(Path root){
        if(stopped())return;
        try{
            if(!root.isAbsolute()||root.getParent()==null||!root.equals(root.normalize())){partial=true;return;}
            BasicFileAttributes before=Files.readAttributes(root,BasicFileAttributes.class,NOFOLLOW_LINKS);
            if(!before.isDirectory()||before.isOther()
                    ||before.isSymbolicLink()||!root.equals(root.toRealPath())){partial=true;return;}
            try(DirectoryStream<Path> stream=Files.newDirectoryStream(root)){
                if(stream instanceof SecureDirectoryStream){
                    BasicFileAttributes opened=((SecureDirectoryStream<Path>)stream)
                            .getFileAttributeView(BasicFileAttributeView.class).readAttributes();
                    if(before.fileKey()!=null&&!before.fileKey().equals(opened.fileKey())){partial=true;return;}
                }
                if(!root.equals(root.toRealPath())){partial=true;return;}
                walk(root,stream,0,-1);
            }
        }catch(IOException|DirectoryIteratorException|SecurityException denied){partial=true;}
    }
    private void walk(Path parent,DirectoryStream<Path> stream,int depth,int group)throws IOException{
        // Prefer descriptor-relative, no-follow operations. Recheck canonical directories
        // before and after opening on providers without secure directory streams.
        SecureDirectoryStream<Path> secure=stream instanceof SecureDirectoryStream
                ?(SecureDirectoryStream<Path>)stream:null;
        if(secure==null&&!parent.equals(parent.toRealPath())){partial=true;return;}
        for(Path entry:stream){
            if(stopped())return;
            if(--remaining<0){partial=true;return;}
            Path name=entry.getFileName(),child=parent.resolve(name);
            if(!parent.equals(child.normalize().getParent())){partial=true;continue;}
            try{
                if(secure==null&&!parent.equals(parent.toRealPath())){partial=true;return;}
                BasicFileAttributes a=secure==null
                        ?Files.readAttributes(child,BasicFileAttributes.class,NOFOLLOW_LINKS)
                        :secure.getFileAttributeView(name,BasicFileAttributeView.class,NOFOLLOW_LINKS).readAttributes();
                if(a.isSymbolicLink()||a.isOther()){partial=true;continue;}
                if(a.isDirectory()){
                    if(depth>=24||secure==null&&!child.equals(child.toRealPath())){partial=true;continue;}
                    try(DirectoryStream<Path> next=secure==null?Files.newDirectoryStream(child)
                            :secure.newDirectoryStream(name,NOFOLLOW_LINKS)){
                        walk(child,next,depth+1,depth==0?category(name,true):group);
                    }
                }else if(a.isRegularFile()){
                    int index=group<0?category(name,false):group;
                    if(a.size()<0||Long.MAX_VALUE-bytes[index]<a.size()){partial=true;continue;}
                    count[index]++;
                    bytes[index]+=a.size();
                }else partial=true;
            }catch(IOException|DirectoryIteratorException|SecurityException denied){partial=true;}
            if(stopped())return;
        }
    }
}
