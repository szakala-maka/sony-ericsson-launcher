package dev.k770.nativeui.mms;

import java.io.IOException;
import java.net.URI;
import java.util.Locale;

/** Carrier URLs can use RFC1918 addresses; device-local endpoints cannot. No DNS or fetch here. */
public final class MmsLocation {
    private MmsLocation(){}
    public static String check(String value)throws IOException{
        if(value==null||value.length()>2048)throw new IOException("Invalid MMS download location");
        for(int i=0;i<value.length();i++)if(value.charAt(i)<=32||value.charAt(i)==127)throw new IOException("Invalid MMS download location");
        try{
            URI u=new URI(value);String host=u.getHost(),scheme=u.getScheme();
            if(host==null||scheme==null||!(scheme.equalsIgnoreCase("http")||scheme.equalsIgnoreCase("https"))||u.getRawUserInfo()!=null||u.getRawFragment()!=null||u.getPort()==0||u.getPort()>65535)throw new IOException("Unsafe MMS download location");
            host=host.toLowerCase(Locale.ROOT);if(host.endsWith("."))host=host.substring(0,host.length()-1);
            if(host.matches("[0-9.]+")){String[] fields=host.split("\\.",-1);if(fields.length!=4)throw new IOException("Noncanonical numeric MMS host refused");for(String field:fields){if(field.isEmpty()||field.length()>3||field.length()>1&&field.startsWith("0")||Integer.parseInt(field)>255)throw new IOException("Noncanonical numeric MMS host refused");}}
            if(host.indexOf(':')>=0){java.net.InetAddress literal=java.net.InetAddress.getByName(host);if(literal.isLoopbackAddress()||literal.isAnyLocalAddress()||literal.isLinkLocalAddress()||literal.isMulticastAddress()||literal instanceof java.net.Inet4Address)throw new IOException("Device-local MMS download location refused");}
            if(host.equals("localhost")||host.endsWith(".localhost")||host.endsWith(".local")||host.equals("[::1]")||host.equals("[::]")||host.startsWith("[fe80:")||host.startsWith("[ff")||host.contains("::ffff:")||host.matches("(?:0|127|169\\.254|22[4-9]|23[0-9])(?:\\..*)?")||host.matches("[0-9]+")||host.startsWith("0x"))throw new IOException("Device-local MMS download location refused");
            return u.toASCIIString();
        }catch(java.net.URISyntaxException bad){throw new IOException("Invalid MMS download location");}
    }
}
