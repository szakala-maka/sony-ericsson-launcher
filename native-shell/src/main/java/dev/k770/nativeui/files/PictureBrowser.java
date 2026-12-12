package dev.k770.nativeui.files;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import dev.k770.nativeui.files.FilesTransfer.Info;

/** Indices always refer to the actual sorted directory, including folders and non-images. */
final class PictureBrowser {
    static final int COLUMNS=3, PAGE=9;
    private final List<Integer> pictures=new ArrayList<>();
    private final int size;
    final boolean defaultGrid;

    PictureBrowser(List<Info> entries,String folder) {
        size=entries.size();
        boolean mixed=false;
        for(int i=0;i<size;i++){
            Info item=entries.get(i);
            if(isPicture(item))pictures.add(i);
            else if(!item.directory)mixed=true;
        }
        defaultGrid=!pictures.isEmpty()&&(!mixed||"Pictures".equalsIgnoreCase(folder)
                ||"Camera".equalsIgnoreCase(folder)||"DCIM".equalsIgnoreCase(folder));
    }

    static boolean isPicture(Info item){
        return item.regular&&(item.mime.startsWith("image/")||LocalFiles.mime(item.name).startsWith("image/"));
    }
    int count(){return pictures.size();}
    int number(int selected){return Math.max(0,Collections.binarySearch(pictures,selected)+1);}
    int adjacent(int selected,int direction){
        int number=number(selected);
        return number==0?selected:pictures.get(Math.floorMod(number-1+direction,count()));
    }
    int move(int selected,int dx,int dy){
        if(size==0)return 0;
        if(dx!=0)return Math.floorMod(selected+dx,size);
        int row=Math.floorMod(selected/COLUMNS+dy,(size+COLUMNS-1)/COLUMNS);
        return Math.min(size-1,row*COLUMNS+selected%COLUMNS);
    }
    static int page(int selected){return selected/PAGE*PAGE;}
    static int sample(int width,int height,int limit){
        if(width<=0||height<=0||limit<=0||(long)width*height>100_000_000L)return 0;
        int sample=1;
        while((long)limit*sample<Math.max(width,height))sample*=2;
        return sample;
    }
    static String caption(String name){
        int dot=name.lastIndexOf('.');
        return dot>0?name.substring(0,dot):name;
    }
}
