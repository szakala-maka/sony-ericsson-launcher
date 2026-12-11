package dev.k770.nativeui.rss;

import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;

/** All input and redirect locations pass through the same HTTP(S)-only gate. */
public final class RssUrls {
    private RssUrls(){}
    public static String require(String value)throws IOException {
        if(value==null)throw new IOException("Enter an http or https address.");
        value=value.trim();if(value.isEmpty()||value.length()>RssData.MAX_URL)throw new IOException("Address is empty or too long.");
        for(int i=0;i<value.length();i++)if(Character.isISOControl(value.charAt(i))||value.charAt(i)=='\\')throw new IOException("Invalid address.");
        try{
            URI u=new URI(value);String scheme=u.getScheme();
            if(scheme==null||!(scheme.equalsIgnoreCase("http")||scheme.equalsIgnoreCase("https"))||u.getHost()==null||u.getHost().isEmpty()||u.getRawUserInfo()!=null||u.getPort()>65535||u.getPort()==0||u.getPort() < -1)
                throw new IOException("Use an http or https address without a password.");
            String ascii=u.toASCIIString();int hash=ascii.indexOf('#');if(hash>=0)ascii=ascii.substring(0,hash);
            ascii=scheme.toLowerCase(Locale.ROOT)+ascii.substring(scheme.length());
            if(ascii.length()>RssData.MAX_URL)throw new IOException("Address is too long.");return ascii;
        }catch(URISyntaxException bad){throw new IOException("Invalid address.",bad);}
    }
    public static String resolve(String base,String relative)throws IOException {
        try{if(relative==null||relative.trim().isEmpty())throw new IOException("Missing link.");return require(new URI(require(base)).resolve(new URI(relative.trim())).toString());}
        catch(URISyntaxException bad){throw new IOException("Invalid link.",bad);}
    }
    public static String optional(String base,String value){try{return resolve(base,value);}catch(IOException invalid){return "";}}
}
