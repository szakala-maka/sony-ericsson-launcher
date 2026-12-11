package dev.k770.nativeui;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** Compares native Java decoding to source-backed original bitstream/ID recovery. */
public final class LanguageFormatTest {
    private static int checks;
    private static void check(boolean yes,String message){checks++;if(!yes)throw new AssertionError(message);}
    public static void main(String[] args)throws Exception{
        Path root=Paths.get(args[0]);
        OriginalLanguage language=OriginalLanguage.parse(Files.readAllBytes(root.resolve("en.lng")));
        check(language.languageName.equals("English"),"original language name");
        check(language.slotCount()==8919&&language.resourceCount()==8898,"actual resources distinguished from21 long-string tail slots");
        for(String line:Files.readAllLines(root.resolve("strings.tsv"),StandardCharsets.UTF_8)){
            String[] f=line.split("\t",-1);int id=Integer.parseInt(f[0]);OriginalLanguage.Slot slot=language.slot(id);
            check(slot.text.equals(new String(Base64.getDecoder().decode(f[4]),StandardCharsets.UTF_16LE)),"original resource text bytes "+id);
            check(slot.bitStart==Integer.parseInt(f[1])&&slot.bitEnd==Integer.parseInt(f[2])&&slot.unitCount==Integer.parseInt(f[3]),"original compressed extent "+id);
        }
        check(language.slot(6653).text.equals("Fit into one msg"),"independent original MAIN numeric anchor6653");
        check(language.slot(6654).text.equals("Max. available"),"independent original MAIN numeric anchor6654");
        check(language.slot(6655).text.equals("Max. msg length"),"independent original MAIN numeric anchor6655");
        for(String type:new String[]{"icons","text"}){
            OriginalSymbolTable table=new OriginalSymbolTable(Files.readAllBytes(root.resolve(type+".bin")),"original MAIN "+type+" table");
            for(String line:Files.readAllLines(root.resolve(type+".tsv"),StandardCharsets.UTF_8)){
                String[] f=line.split("\t");check(OriginalSymbolTable.nameHash(f[0])==Integer.parseInt(f[1]),"original name hash: "+f[0]);
                if(f[3].equals("primary"))check(table.primaryId(f[0])==Long.parseLong(f[2]),"original numeric lookup: "+f[0]);
            }
            boolean missing=false;try{table.primaryId("THIS_IS_NOT_AN_ORIGINAL_SONY_RESOURCE_ABC123");}catch(IOException ex){missing=true;}
            check(missing,"missing original resource lookup fails explicitly");
        }
        boolean rejected=false;try{language.slot(8898);}catch(IOException ex){rejected=true;}check(rejected,"tail slots are not displayable resource IDs");
        byte[] source=language.originalBytes();source[9]=(byte)0xff;source[10]=(byte)0xff;source[11]=(byte)0xff;source[12]=(byte)0x7f;
        rejected=false;try{OriginalLanguage.parse(source);}catch(IOException ex){rejected=true;}check(rejected,"corrupted section pointer rejected");
        System.out.println("PASS "+checks+" original language and resource-ID checks");
    }
}
