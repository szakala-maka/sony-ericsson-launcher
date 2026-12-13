package dev.k770.nativeui.files;

import android.graphics.Bitmap;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

final class FilesSession {
    final List<FilesTransfer.Info> entries=new ArrayList<>();
    final List<StorageLocations.Place> places=new ArrayList<>();
    String tree;
    int first=-1,count,animated=-1;
    final Bitmap[] frames=new Bitmap[16];
    Bitmap animation;

    Bitmap[] thumbnails(int start,int length){
        assert length>=1&&length<=3&&start>=0&&start+length<=entries.size();
        first=start;count=length;
        return Arrays.copyOfRange(frames,start,start+length);
    }
    Bitmap animatedThumbnail(int index,long now){animated=index;return animation;}
}
