package dev.k770.nativeui.media;

import android.net.Uri;

/** A provider row, never a filesystem path guessed from MediaStore's _data. */
public final class MediaItem {
    public final Uri uri;
    public final String title, artist, album;
    public final long duration;
    public final int orientation;
    public final long sizeBytes,addedMillis;
    public final String format,location;
    public MediaItem(Uri uri,String title,String artist,String album,long duration,int orientation){
        this(uri,title,artist,album,duration,orientation,-1,-1,"","");
    }
    MediaItem(Uri uri,String title,String artist,String album,long duration,int orientation,
              long sizeBytes,long addedMillis,String format,String location){
        this.sizeBytes=sizeBytes;this.addedMillis=addedMillis;
        this.format=format==null?"":format;this.location=location==null?"":location;
        this.uri=uri;this.title=clean(title,"Untitled");this.artist=clean(artist,"Unknown artist");
        this.album=clean(album,"Unknown album");this.duration=Math.max(0,duration);this.orientation=orientation;
    }
    // Bound provider tags before the list, Now playing, MediaSession or notification sees them.
    private static String clean(String value,String absent){
        if(value==null||value.isEmpty()||"<unknown>".equals(value))return absent;
        if(value.length()<=512)return value;
        return value.substring(0,Character.isHighSurrogate(value.charAt(511))?511:512);
    }
}
