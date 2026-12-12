import dev.k770.nativeui.OriginalTheme;
import java.nio.file.*;
import java.io.*;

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
        for(String file:new String[]{"custom/Theme_Sony Ericsson_6024.1.thm","fs/tpa/user/theme/Aperture.thm",
                "fs/tpa/user/theme/Grid line.thm","fs/tpa/user/theme/Clarity.thm"}){
            Path path=assets.resolve(file);
            OriginalTheme parsed=load(path,true);
            if(!"4.5".equals(parsed.version)||parsed.image("Standby_image").length==0)throw new AssertionError(file);
            if(file.endsWith("Aperture.thm")){
                reject(path,false);
                if((parsed.member("Theme.xml")[160]&255)!=202)throw new AssertionError("modified member");
            }
        }
        if(load(dir.resolve("0.thm"),true).rgb("Text")!=0xff123456)throw new AssertionError("custom color");
        for(int i=1;i<=Integer.parseInt(args[2]);i++)reject(dir.resolve(i+".thm"),true);
        System.out.println("PASS four factory themes, custom color and "+args[2]+" invalid imports");
    }
}
