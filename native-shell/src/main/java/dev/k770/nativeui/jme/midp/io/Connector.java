package dev.k770.nativeui.jme.midp.io;
import dev.k770.nativeui.jme.JmeRuntime;
import dev.k770.nativeui.jme.midp.io.file.FileConnection;
import java.io.*;
import java.util.*;
import java.util.regex.Pattern;

public final class Connector {
    public static Connection open(String url)throws IOException{return open(url,3);}
    public static Connection open(String url,int mode)throws IOException{
        if(!url.startsWith("file:///"))throw new ConnectionNotFoundException("External connections disabled");
        return new Local(url,JmeRuntime.current.resolve(url));
    }
    private static final class Local implements FileConnection {
        final String url;
        final File file;
        Local(String url,File file){this.url=url;this.file=file;}
        public void close(){}
        public String getName(){return file.getName()+(isDirectory()?"/":"");}
        public String getPath(){return "/"+url.substring(8,url.length()-getName().length());}
        public String getURL(){return url;}
        public boolean exists(){return file.exists();}
        public boolean isDirectory(){return file.isDirectory();}
        public long fileSize(){return file.length();}
        public long availableSize(){return JmeRuntime.current.directory.getUsableSpace();}
        public void mkdir()throws IOException{if(!file.mkdirs())throw new IOException(url);}
        public void create()throws IOException{
            file.getParentFile().mkdirs();
            if(!file.createNewFile())throw new IOException(url);
        }
        public void delete()throws IOException{if(!file.delete())throw new IOException(url);}
        public InputStream openInputStream()throws IOException{return new FileInputStream(file);}
        public OutputStream openOutputStream()throws IOException{return new FileOutputStream(file);}
        public Enumeration<String> list()throws IOException{return list("*",false);}
        public Enumeration<String> list(String filter,boolean hidden)throws IOException{
            File[] files=file.listFiles();
            if(files==null)throw new IOException(url);
            ArrayList<String> names=new ArrayList<>();
            String regex=Pattern.quote(filter).replace("*","\\E.*\\Q");
            for(File f:files)if((hidden||!f.isHidden())&&f.getName().matches(regex))
                names.add(f.getName()+(f.isDirectory()?"/":""));
            Collections.sort(names);
            return Collections.enumeration(names);
        }
    }
}
