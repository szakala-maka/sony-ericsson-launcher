package dev.k770.nativeui;

import java.io.*;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;

/** Tests original THM bytes and bindings. Does not claim rendered-screen fidelity. */
public final class ThemeFormatTest {
    private static int checks;
    private static void check(boolean yes,String message){checks++;if(!yes)throw new AssertionError(message);}
    private static String hash(byte[] bytes)throws Exception {StringBuilder s=new StringBuilder();for(byte b:MessageDigest.getInstance("SHA-256").digest(bytes))s.append(String.format("%02x",b&255));return s.toString();}
    public static void main(String[] args)throws Exception {
        Path pack=Paths.get(args[0]);
        for(String name:new String[]{"Clarity","Grid line"}) {
            byte[] original=Files.readAllBytes(pack.resolve("fs/tpa/user/theme/"+name+".thm"));
            OriginalTheme theme=OriginalTheme.read(new ByteArrayInputStream(original));
            check(theme.version.equals("4.5"),"original theme version "+name);
            check(theme.memberNames().contains("Theme.xml"),"exact original Theme.xml member "+name);
            check(theme.propertyNames().contains("Standby_image"),"original standby binding "+name);
            for(String property:theme.propertyNames())for(Map<String,String> declaration:theme.declarations(property)){
                if(declaration.containsKey("Source"))check(theme.memberNames().contains(declaration.get("Source")),"original referenced member resolves: "+property);
                if(declaration.containsKey("Color"))check((theme.rgb(property)>>>24)==255,"original RGB field "+property);
            }
            byte[] image=theme.image("Standby_image");check(image.length>100,"original standby image bytes "+name);
            check(name.equals("Clarity")?(image[0]==(byte)0x89&&image[1]=='P'&&image[2]=='N'&&image[3]=='G')
                    :(image[0]=='F'&&image[1]=='W'&&image[2]=='S'),"original standby media signature "+name);
            byte first=image[0];image[0]=0;check(theme.image("Standby_image")[0]==first,"original data immutable "+name);
            boolean missing=false;try{theme.image("invented-property");}catch(IOException ex){missing=true;}check(missing,"no invented image fallback");
            byte[] corrupted=original.clone();corrupted[0]^=1;boolean rejected=false;try{OriginalTheme.read(new ByteArrayInputStream(corrupted));}catch(IOException ex){rejected=true;}check(rejected,"bad original TAR checksum rejected");
            rejected=false;try{OriginalTheme.read(new ByteArrayInputStream(Arrays.copyOf(original,700)));}catch(IOException ex){rejected=true;}check(rejected,"truncated original THM rejected");
            System.out.println("Original "+name+": "+theme.memberNames().size()+" members, "+theme.propertyNames().size()+" properties, source SHA256 "+hash(original));
        }
        byte[] aperture=Files.readAllBytes(pack.resolve("fs/tpa/user/theme/Aperture.thm"));
        boolean malformed=false;try{OriginalTheme.read(new ByteArrayInputStream(aperture));}catch(IOException ex){malformed=true;}
        check(malformed,"original malformed Aperture XML is reported, not silently rewritten");
        System.out.println("PASS "+checks+" original THM format checks");
    }
}
