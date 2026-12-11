package dev.k770.nativeui.rss;

import android.content.Context;
import android.util.AtomicFile;
import java.io.*;

/** App-private, atomic cache; exclusively accessed on SonyRssApp's single worker. */
final class RssStore {
    private final AtomicFile file;
    RssStore(Context context){file=new AtomicFile(new File(context.getFilesDir(),"sony-rss-v1.bin"));}
    RssData load()throws IOException {
        if(!file.getBaseFile().exists()&&!new File(file.getBaseFile().getPath()+".bak").exists())return new RssData();
        try(InputStream input=file.openRead();ByteArrayOutputStream bytes=new ByteArrayOutputStream()){
            byte[] buffer=new byte[8192];int n;while((n=input.read(buffer))!=-1){if(bytes.size()+n>RssData.MAX_CACHE_BYTES)throw new IOException("RSS cache is too large.");bytes.write(buffer,0,n);}return RssCodec.decode(bytes.toByteArray());
        }
    }
    void save(RssData data)throws IOException {
        byte[] bytes=RssCodec.encode(data);FileOutputStream stream=null;
        try{stream=file.startWrite();stream.write(bytes);file.finishWrite(stream);}
        catch(IOException|RuntimeException failure){if(stream!=null)file.failWrite(stream);throw failure;}
    }
}
