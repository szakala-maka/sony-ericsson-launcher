package dev.k770.nativeui.media;

import java.net.URI;

/** Durable provider identity plus display hints; hints never authorize a source. */
public final class TrackRef {
    private static final java.util.regex.Pattern AUDIO_PATH =
            java.util.regex.Pattern.compile("/[A-Za-z0-9_-]+/audio/media/[0-9]+");
    public final String uri,title,artist,album;
    public final long duration;
    public TrackRef(String uri,String title,String artist,String album,long duration){
        if(!supported(uri))throw new IllegalArgumentException("Unsupported audio identity");
        this.uri=uri;this.title=hint(title,"Untitled");this.artist=hint(artist,"Unknown artist");
        this.album=hint(album,"Unknown album");this.duration=Math.max(0,duration);
    }
    private static String hint(String value,String fallback){return value==null||value.isEmpty()?fallback:value.substring(0,Math.min(512,value.length()));}
    static final String STOCK="android.resource://dev.k770.launcher/raw/alarm_";
    static boolean stock(String value){
        return (STOCK+"wonderful").equals(value)||(STOCK+"climb_message").equals(value)
                ||(STOCK+"drops_message").equals(value);
    }
    public static boolean supported(String value){
        if(stock(value))return true;
        if(value==null||value.length()>4096)return false;
        try{
            URI u=new URI(value);
            if(u.getRawQuery()!=null||u.getRawFragment()!=null||u.getUserInfo()!=null)return false;
            if("content".equals(u.getScheme())&&"media".equals(u.getRawAuthority()))
                return u.getRawPath()!=null&&AUDIO_PATH.matcher(u.getRawPath()).matches();
            // Actual file authorization requires a canonical direct child of files/recordings.
            return "file".equals(u.getScheme())&&u.getRawAuthority()==null&&u.getPath()!=null&&u.getPath().startsWith("/")&&u.getPath().endsWith(".m4a");
        }catch(Exception invalid){return false;}
    }
}
