package dev.k770.nativeui.media;

import android.net.Uri;

/** A provider row, never a filesystem path guessed from MediaStore's _data. */
public final class MediaItem {
    public final Uri uri;
    public final String title, artist, album;
    public final long duration;
    public final int orientation;
    public MediaItem(Uri uri,String title,String artist,String album,long duration,int orientation){
        this.uri=uri;this.title=clean(title,"Untitled");this.artist=clean(artist,"Unknown artist");
        this.album=clean(album,"Unknown album");this.duration=Math.max(0,duration);this.orientation=orientation;
    }
    private static String clean(String value,String absent){return value==null||value.isEmpty()||"<unknown>".equals(value)?absent:value;}
}
