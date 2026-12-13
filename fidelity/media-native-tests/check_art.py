"""Exercise artwork failures without creating a low-memory condition on a phone."""
import os
from pathlib import Path
import subprocess
import tempfile

here = Path(__file__).resolve().parent
src = here.parents[1] / "native-shell/src/main/java/dev/k770/nativeui/media"
sdk = Path(os.environ.get("ANDROID_HOME") or os.environ["ANDROID_SDK_ROOT"])
jar = sdk / "platforms/android-35/android.jar"

# Compile the production files against Android first. The host then replaces just
# the framework classes exercised by the artwork worker, keeping their descriptors.
stubs = {
    "android.net.Uri": """
public class Uri {
    public static Uri parse(String value){return new Uri();}
    public String getScheme(){return "content";}
}""",
    "android.os.Build": """
public class Build { public static class VERSION { public static int SDK_INT=36; } }""",
    "android.util.Size": """
public class Size {
    public Size(int width,int height){assert width==160 && height==160;}
}""",
    "android.graphics.Bitmap": """
public class Bitmap {
    public int density=-1;
    public void setDensity(int value){density=value;}
}""",
    "android.content.Context": """
public class Context {
    public ContentResolver getContentResolver(){return new ContentResolver();}
}""",
    "android.content.ContentResolver": """
import android.content.res.AssetFileDescriptor;
import android.graphics.Bitmap;
public class ContentResolver {
    public static String mode="";
    public static int loads;
    public Bitmap loadThumbnail(android.net.Uri uri,android.util.Size size,
            android.os.CancellationSignal cancellation)throws java.io.IOException{
        loads++;
        if("ok".equals(mode))return new Bitmap();
        if("oom".equals(mode))throw new OutOfMemoryError("thumbnail");
        if("denied".equals(mode))throw new SecurityException();
        throw new java.io.IOException();
    }
    public AssetFileDescriptor openAssetFileDescriptor(android.net.Uri uri,String mode){
        return new AssetFileDescriptor();
    }
}""",
    "android.content.res.AssetFileDescriptor": """
public class AssetFileDescriptor implements java.io.Closeable {
    public static long length;
    public static int closed;
    public long getLength(){return length;}
    public long getStartOffset(){return 123;}
    public java.io.FileDescriptor getFileDescriptor(){return null;}
    public void close(){closed++;}
}""",
    "android.media.MediaMetadataRetriever": """
public class MediaMetadataRetriever {
    public static String mode="";
    public static int constructed,released;
    public MediaMetadataRetriever(){
        constructed++;
        if("ctor".equals(mode))throw new IllegalStateException();
    }
    public void setDataSource(java.io.FileDescriptor fd,long start,long size){
        assert start==123 && size==1024;
        if("source".equals(mode))throw new IllegalArgumentException();
    }
    public byte[] getEmbeddedPicture(){
        if("oom".equals(mode))throw new OutOfMemoryError("embedded picture");
        if("decode".equals(mode))return new byte[1];
        return null;
    }
    public void release()throws java.io.IOException{
        released++;
        if("release".equals(mode))throw new java.io.IOException();
    }
}""",
    "android.graphics.BitmapFactory": """
public class BitmapFactory {
    public static class Options { public boolean inJustDecodeBounds; }
    public static Bitmap decodeByteArray(byte[] bytes,int start,int length,Options options){
        throw new OutOfMemoryError("decode");
    }
}""",
    "dev.k770.nativeui.media.ArtTest": """
import android.content.ContentResolver;
import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.graphics.Bitmap;
import android.media.MediaMetadataRetriever;
public class ArtTest {
    static Bitmap art(){
        MediaItem row=new MediaItem(android.net.Uri.parse("content://media/external/audio/media/9"),
            "title","artist","album",1000,0);
        return MediaLibrary.art(new Context(),row);
    }
    public static void main(String[] args){
        ContentResolver.mode="ok";
        assert art().density==0;
        ContentResolver.mode="oom";
        assert art()==null;
        ContentResolver.mode="denied";
        for(long length:new long[]{-1,0,8388609L,Long.MAX_VALUE}){
            AssetFileDescriptor.length=length;
            assert art()==null;
        }
        assert AssetFileDescriptor.closed==4 && MediaMetadataRetriever.constructed==0;
        ContentResolver.mode="missing";
        AssetFileDescriptor.length=1024;
        for(String mode:new String[]{"ctor","source","oom","decode","release","empty"}){
            MediaMetadataRetriever.mode=mode;
            assert art()==null;
        }
        assert AssetFileDescriptor.closed==10;
        assert MediaMetadataRetriever.constructed==6 && MediaMetadataRetriever.released==5;
        int loads=ContentResolver.loads;
        android.os.Build.VERSION.SDK_INT=28;
        MediaMetadataRetriever.mode="oom";
        assert art()==null && loads==ContentResolver.loads;
        assert AssetFileDescriptor.closed==11 && MediaMetadataRetriever.released==6;
        android.os.Build.VERSION.SDK_INT=29;
        ContentResolver.mode="ok";
        assert art().density==0;
        System.out.println("PASS thumbnail, descriptor bounds, extraction and decode OOM, cleanup and retry");
    }
}"""
}

with tempfile.TemporaryDirectory() as temp:
    root = Path(temp)
    javac = ["javac", "--release", "8", "-encoding", "UTF-8", "-d", root]
    subprocess.run(javac + ["-cp", jar, src / "MediaLibrary.java",
                            src / "MediaItem.java", src / "TrackRef.java"], check=True)
    sources = []
    for name, body in stubs.items():
        package, _, cls = name.rpartition(".")
        file = root / (cls + ".java")
        file.write_text("package " + package + ";\n" + body, encoding="utf-8")
        sources.append(file)
    cp = os.pathsep.join([temp, str(jar)])
    subprocess.run(javac + ["-cp", cp, *sources], check=True)
    subprocess.run(["java", "-ea", "-Xmx32m", "-cp", cp,
                    "dev.k770.nativeui.media.ArtTest"], check=True)
