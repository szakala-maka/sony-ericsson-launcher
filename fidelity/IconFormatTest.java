package dev.k770.nativeui;

import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

public final class IconFormatTest {
    private static int checks;
    private static void check(boolean yes,String message){checks++;if(!yes)throw new AssertionError(message);}
    private static String hash(int[] pixels)throws Exception{MessageDigest d=MessageDigest.getInstance("SHA-256");for(int p:pixels){d.update((byte)(p>>>16));d.update((byte)(p>>>8));d.update((byte)p);d.update((byte)(p>>>24));}StringBuilder h=new StringBuilder();for(byte b:d.digest())h.append(String.format("%02x",b&255));return h.toString();}
    public static void main(String[] args)throws Exception{
        int decoded=0,unsupported=0;
        for(String row:Files.readAllLines(Paths.get(args[0]),StandardCharsets.UTF_8)){
            String[] f=row.split("\t");byte[] data=Files.readAllBytes(Paths.get(f[0])),before=data.clone();
            if(f[1].equals("unsupported")){
                boolean rejected=false;try{OriginalIcon.decode(data);}catch(IOException ex){rejected=true;}check(rejected,"undecoded original record refused: "+f[0]);unsupported++;continue;
            }
            OriginalIcon icon=OriginalIcon.decode(data);
            check(icon.width==Integer.parseInt(f[1])&&icon.height==Integer.parseInt(f[2]),"original icon dimensions: "+f[0]);
            check(icon.xOffset==Integer.parseInt(f[3])&&icon.yOffset==Integer.parseInt(f[4]),"original signed icon offsets: "+f[0]);
            check(hash(icon.copyArgb()).equals(f[5]),"complete original icon pixel bytes: "+f[0]);
            check(Arrays.equals(data,before),"original compressed icon unchanged");decoded++;
        }
        System.out.println("PASS "+checks+" original icon checks, "+decoded+" full decoded records, "+unsupported+" explicit unsupported originals");
    }
}
