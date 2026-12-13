package dev.k770.nativeui.mms;

import java.io.IOException;
import java.util.Arrays;

/** Literal WSP headers independent of the production encoder. No transport. */
public final class MmsHeaderTest {
    private static int checks;
    private static final String NOTIFY="8c 82 98 54 00 8d 92 8e 02 04 00 83 68 74 74 70 3a 2f 2f 6d 2f 31 00 ";
    private static final String SEND="8c 80 98 54 00 8d 92 89 01 81 97 0e ea 31 32 2f 54 59 50 45 3d 50 4c 4d 4e 00 ";
    private interface Checked {void run()throws IOException;}
    private static void check(boolean ok,String name){
        if(!ok)throw new AssertionError(name);
        checks++;
    }
    private static void rejects(Checked op,String name){
        try{op.run();throw new AssertionError("accepted "+name);}
        catch(IOException expected){checks++;}
    }
    private static byte[] hex(String s){
        String[] parts=s.trim().split(" +");
        byte[] b=new byte[parts.length];
        for(int i=0;i<b.length;i++)b[i]=(byte)Integer.parseInt(parts[i],16);
        return b;
    }
    private static MmsPdu.Decoded notification(String extra)throws IOException{
        return MmsPdu.decode(hex(NOTIFY+extra));
    }
    private static void sent(byte[] request,String headers,long seconds,boolean relative,String messageClass)throws IOException{
        byte[] expected=hex(SEND+headers+" 86 81 90 81 84");
        check(Arrays.equals(expected,Arrays.copyOf(request,expected.length)),"wire "+headers);
        MmsPdu.Decoded d=MmsPdu.decode(request);
        check(d.expirySeconds==seconds&&d.relativeExpiry==relative&&messageClass.equals(d.messageClass)
                &&d.parts.size()==2,"round trip "+headers);
    }
    private static void outgoing()throws IOException{
        MmsMessage m=new MmsMessage();
        m.recipient="12";
        MmsMessage.Slide slide=new MmsMessage.Slide();
        slide.text="hello";
        m.slides.add(slide);
        byte[] legacy=MmsPdu.send(m,"T");
        check(Arrays.equals(legacy,MmsPdu.send(m,"T",0)),"zero leaves request unchanged");
        sent(legacy,"8a 80",-1,false,"personal");
        sent(MmsPdu.send(m,"T",1),"8a 80 88 02 81 81",1,true,"personal");
        sent(MmsPdu.send(m,"T",127),"8a 80 88 02 81 ff",127,true,"personal");
        sent(MmsPdu.send(m,"T",128),"8a 80 88 03 81 01 80",128,true,"personal");
        sent(MmsPdu.send(m,"T",86400),"8a 80 88 05 81 03 01 51 80",86400,true,"personal");
        sent(MmsPdu.send(m,"T",Long.MAX_VALUE),"8a 80 88 0a 81 08 7f ff ff ff ff ff ff ff",Long.MAX_VALUE,true,"personal");
        sent(MmsPdu.send(m,"T",0,false,"Auto"),"8a 83 88 03 80 01 00",0,false,"auto");
        sent(MmsPdu.send(m,"T",1700000000L,false,"X-FOO"),"8a 78 2d 66 6f 6f 00 88 06 80 04 65 53 f1 00",1700000000L,false,"x-foo");
        sent(MmsPdu.send(m,"T",1,false,"ADVERTISEMENT"),"8a 81 88 03 80 01 01",1,false,"advertisement");
        sent(MmsPdu.send(m,"T",0,true,"Informational"),"8a 82",-1,false,"informational");
        rejects(()->MmsPdu.send(m,"T",-1),"negative delta");
        rejects(()->MmsPdu.send(m,"T",-1,false,"personal"),"negative date");
        for(String invalid:new String[]{"","bad token","bad/token","bad\nname","a\0b","a\\b","a\"b",null})
            rejects(()->MmsPdu.send(m,"T",0,true,invalid),"invalid class "+invalid);
    }
    private static void incoming()throws IOException{
        MmsPdu.Decoded d=notification("");
        check(d.expirySeconds==-1&&!d.relativeExpiry&&d.messageClass.isEmpty(),"missing optional headers");
        d=notification("88 02 81 80");
        check(d.relativeExpiry&&d.expirySeconds==0,"explicit zero relative expiry");
        d=notification("88 03 81 01 01");
        check(d.relativeExpiry&&d.expirySeconds==1,"long integer delta");
        d=notification("88 06 80 04 ff ff ff ff");
        check(!d.relativeExpiry&&d.expirySeconds==4294967295L,"unsigned absolute seconds");
        String[] classes={"personal","advertisement","informational","auto"};
        for(int i=0;i<classes.length;i++)
            check(notification("8a 8"+i).messageClass.equals(classes[i]),classes[i]);
        check(notification("8a 58 2d 46 6f 4f 00").messageClass.equals("x-foo"),"extension");
        d=notification("8a 83 8a 41 55 54 4f 00 88 02 81 81 88 03 81 01 01 98 54 00 8e 02 04 00");
        check(d.messageClass.equals("auto")&&d.relativeExpiry&&d.expirySeconds==1,"equivalent repeated values");
        for(String extra:new String[]{
                "88","88 00","88 01 81","88 02 82 81","88 02 80 81","88 02 81 01","88 02 81 00",
                "88 03 81 81 00","88 04 81 02 00 01","88 05 80 03 01 02","88 0a 81 08 80 00 00 00 00 00 00 00",
                "88 0b 80 09 01 00 00 00 00 00 00 00 00","88 1f 02 81 81","88 02 81 01 83 61 00",
                "8a","8a 00","8a 84","8a ff","8a 7f 61 00","8a 61","8a 61 20 62 00","8a 61 2f 62 00",
                "8a 61 0d 62 00","8a 61 80 00","8a 81 8a 80","88 02 81 81 88 02 81 82",
                "88 02 81 81 88 03 80 01 01","98 55 00","83 62 00","8e 01 01","8d 91","8c 84",
                "89 03 80 61 00 89 03 80 62 00","89 01 81 89 03 80 61 00","96 61 00 96 62 00","84 83 8a 80"})
            rejects(()->notification(extra),extra);
    }
    public static void main(String[] args)throws IOException{
        incoming();
        outgoing();
        System.out.println("PASS "+checks+" MMS header checks");
    }
}
