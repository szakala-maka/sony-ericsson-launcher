import dev.k770.nativeui.OriginalTheme;
import java.nio.file.*;
import java.io.*;
import java.util.Arrays;
import java.util.Map;

public final class ThemeTest {
    private static OriginalTheme load(Path path,boolean display)throws IOException{
        try(InputStream in=Files.newInputStream(path)){
            return display?OriginalTheme.forDisplay(in):OriginalTheme.read(in);
        }
    }
    private static void reject(Path path,boolean display)throws Exception{
        try{load(path,display);throw new AssertionError("Unexpected success "+path);}
        catch(IOException expected){ /* rejected */ }
    }
    public static void main(String[] args)throws Exception{
        Path assets=Paths.get(args[0]),dir=Paths.get(args[1]);
        int images=0,bad=0;
        for(String file:new String[]{"custom/Theme_Sony Ericsson_6024.1.thm","fs/tpa/user/theme/Aperture.thm",
                "fs/tpa/user/theme/Grid line.thm","fs/tpa/user/theme/Clarity.thm"}){
            Path path=assets.resolve(file);
            OriginalTheme parsed=load(path,true);
            if(!"4.5".equals(parsed.version)||parsed.image("Standby_image").length==0)throw new AssertionError(file);
            Path repack=dir.resolve(path.getFileName());
            reject(repack,false);
            OriginalTheme wrapped=load(repack,true);
            if(!wrapped.propertyNames().equals(parsed.propertyNames())||!parsed.version.equals(wrapped.version)
                    ||wrapped.memberNames().size()!=parsed.memberNames().size()
                    ||!Arrays.equals(parsed.member("Theme.xml"),wrapped.member("Café/Pack/THEME.XML")))
                throw new AssertionError("Repacked descriptor "+file);
            for(String tag:parsed.propertyNames()){
                if(!tag.endsWith("_image")){
                    if(!parsed.declarations(tag).equals(wrapped.declarations(tag)))throw new AssertionError(tag);
                    continue;
                }
                for(Map<String,String> attrs:parsed.declarations(tag)){
                    if(!attrs.containsKey("Source"))continue;
                    String source=wrapped.unique(tag).get("Source");
                    if(!wrapped.memberNames().contains(source)||!Arrays.equals(parsed.image(tag),wrapped.image(tag)))
                        throw new AssertionError(file+" "+tag);
                    images++;
                }
            }
            if(file.endsWith("Aperture.thm")){
                reject(path,false);
                if((parsed.member("Theme.xml")[160]&255)!=202)throw new AssertionError("modified member");
                if(!"Aperture_desktop.swf".equals(wrapped.unique("Desktop_style").get("Source")))
                    throw new AssertionError("External desktop binding changed");
            }else load(path,false);
        }
        for(String file:new String[]{"color","utf-16-le","utf-16-be","limit","full"}){
            Path path=dir.resolve(file+".thm");
            reject(path,false);
            if(load(path,true).rgb("Text")!=0xff123456)throw new AssertionError(file);
        }
        OriginalTheme exact=load(dir.resolve("windows.thm"),false);
        if(!".\\art\\one.png".equals(exact.unique("Standby_image").get("Source")))
            throw new AssertionError("Strict reader changed the source");
        for(String file:new String[]{"nested","windows"}){
            OriginalTheme variant=load(dir.resolve(file+".thm"),true);
            if(!Arrays.equals(variant.image("Standby_image"),new byte[]{'r','i','g','h','t'})
                    ||!"./Else/Aperture_desktop.swf".equals(variant.unique("Desktop_style").get("Source")))
                throw new AssertionError(file);
        }
        OriginalTheme missing=load(dir.resolve("missing.thm"),true);
        try{missing.image("Standby_image");throw new AssertionError("Unrelated image fallback");}
        catch(FileNotFoundException expected){ /* correct */ }
        try(DirectoryStream<Path> files=Files.newDirectoryStream(dir,"bad-*.thm")){
            for(Path file:files){reject(file,true);bad++;}
        }
        System.out.println("PASS four originals and nested PAX repacks, "+images+" image bindings, display variants and "+bad+" invalid imports");
    }
}
