package dev.k770.nativeui.files;

import android.graphics.Bitmap;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

final class FilesSession {
    final List<StorageLocations.Place> places=new ArrayList<>();
    final List<FilesTransfer.Info> entries;
    final PictureBrowser pictures;
    final Bitmap[] images;
    String tree;
    int first,count,focus=-1,imageWidth,imageHeight;
    Bitmap frame,previewBitmap;
    FilesSession(FilesTransfer.Info... rows){
        entries=Arrays.asList(rows);
        pictures=new PictureBrowser(entries,"Pictures");
        images=new Bitmap[rows.length];
    }
    Bitmap[] thumbnails(int start,int size){
        first=start;count=size;
        return Arrays.copyOfRange(images,start,start+size);
    }
    Bitmap animatedThumbnail(int selected,long now){focus=selected;return frame;}
    void advanceAnimation(long now){}
}
