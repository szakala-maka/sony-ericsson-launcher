package dev.k770.nativeui.media;

import android.content.Context;

/** Separate keys prevent playlist edits racing service-owned queue bookmarks. IO callers only. */
final class MediaPersistence {
    private static final String FILE="sony-native-music-v1",LISTS="playlists",QUEUE="queue";
    static PlaylistModel playlists(Context context){try{return PlaylistModel.decode(context.getSharedPreferences(FILE,Context.MODE_PRIVATE).getString(LISTS,""));}catch(ClassCastException invalid){return PlaylistModel.decode("malformed");}}
    static PlaybackSnapshot queue(Context context){try{return PlaybackSnapshot.decode(context.getSharedPreferences(FILE,Context.MODE_PRIVATE).getString(QUEUE,""));}catch(ClassCastException invalid){return PlaybackSnapshot.decode("malformed");}}
    static boolean playlists(Context context,PlaylistModel model){return context.getSharedPreferences(FILE,Context.MODE_PRIVATE).edit().putString(LISTS,model.encode()).commit();}
    static boolean queue(Context context,PlaybackSnapshot snapshot){return context.getSharedPreferences(FILE,Context.MODE_PRIVATE).edit().putString(QUEUE,snapshot.encode()).commit();}
    static TrackRef ref(MediaItem item){return new TrackRef(item.uri.toString(),item.title,item.artist,item.album,item.duration);}
    static MediaItem item(TrackRef ref){if(TrackRef.stock(ref.uri))return MediaLibrary.original(ref.uri);return new MediaItem(android.net.Uri.parse(ref.uri),ref.title,ref.artist,ref.album,ref.duration,0);}
    private MediaPersistence(){}
}
