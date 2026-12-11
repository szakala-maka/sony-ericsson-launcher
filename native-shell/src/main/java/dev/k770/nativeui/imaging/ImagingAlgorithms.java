package dev.k770.nativeui.imaging;

import java.net.URI;
import java.net.URISyntaxException;

/** Pure bounds-checked pixel and network policy shared by the native shells. */
public final class ImagingAlgorithms {
    private ImagingAlgorithms(){}
    public static String webUrl(String input){
        if(input==null)return null;String value=input.trim();if(value.isEmpty()||value.length()>4096)return null;
        if(!value.matches("^[a-zA-Z][a-zA-Z0-9+.-]*:.*"))value="https://"+value;
        try{URI uri=new URI(value);String scheme=uri.getScheme();if(!("https".equalsIgnoreCase(scheme)||"http".equalsIgnoreCase(scheme))||uri.getHost()==null||uri.getRawUserInfo()!=null)return null;return uri.toASCIIString();}
        catch(URISyntaxException bad){return null;}
    }
    private static int clamp(int value){return Math.max(0,Math.min(255,value));}
    public static int adjust(int argb,int brightness,float contrast){
        int r=clamp(Math.round((((argb>>>16)&255)-128)*contrast+128+brightness));
        int g=clamp(Math.round((((argb>>>8)&255)-128)*contrast+128+brightness));
        int b=clamp(Math.round(((argb&255)-128)*contrast+128+brightness));
        return (argb&0xff000000)|(r<<16)|(g<<8)|b;
    }
    public static void redEye(int[] pixels,int width,int height,int cx,int cy,int radius){
        if(pixels==null||width<1||height<1||(long)width*height!=pixels.length||radius<1||radius>256||cx<0||cy<0||cx>=width||cy>=height)throw new IllegalArgumentException("Invalid red-eye bounds");
        int x0=Math.max(0,cx-radius),x1=Math.min(width-1,cx+radius),y0=Math.max(0,cy-radius),y1=Math.min(height-1,cy+radius);
        for(int y=y0;y<=y1;y++)for(int x=x0;x<=x1;x++){
            long dx=(long)x-cx,dy=(long)y-cy;if(dx*dx+dy*dy>(long)radius*radius)continue;
            int index=y*width+x,c=pixels[index],r=(c>>>16)&255,g=(c>>>8)&255,b=c&255;
            if(r>60&&r>g*1.5f&&r>b*1.5f)pixels[index]=(c&0xff00ffff)|(((g+b)/2)<<16);
        }
    }
}
