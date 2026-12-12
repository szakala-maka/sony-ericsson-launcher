package dev.k770.nativeui.files;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;

/** One row identifies exactly one real directory, including on the combined tab. */
final class StorageLocations {
    static final String[] TITLES={"All files","Memory Stick","Phone memory"};
    private static final String[] DIRS={"DCIM","Pictures","Music","Games","Movies","Videos","Applications","Download","Documents"};
    private static final String[] LABELS={"Camera album","Pictures","Music","Games","Videos","Videos","Applications","Downloads","Documents"};
    private static final int[] ICONS={58928,58940,59954,58935,60018,60018,59906,0,0};
    static final class Place {
        final LocalFiles.Root root;
        final String path,title;
        final int icon;
        Place(LocalFiles.Root root,Path path,String title,int icon){
            this.root=root;this.path=path.toString();this.title=title;this.icon=icon;
        }
    }
    // Called on the storage worker. No directory creation and no links or aliases.
    static List<Place> scan(List<LocalFiles.Root> roots){
        List<Place> result=new ArrayList<>();
        for(int i=0;i<DIRS.length;i++)for(LocalFiles.Root root:roots){
            Path path=root.path.resolve(DIRS[i]);
            try{
                if(!Files.isDirectory(path,LinkOption.NOFOLLOW_LINKS)||!path.equals(path.toRealPath())||!Files.isReadable(path))continue;
                String name=LABELS[i];
                if(i==5&&Files.isDirectory(root.path.resolve("Movies"),LinkOption.NOFOLLOW_LINKS))name="Videos folder";
                result.add(new Place(root,path,name,ICONS[i]));
            }catch(IOException|SecurityException gone){/* Removed during enumeration. */}
        }
        for(LocalFiles.Root root:roots)result.add(new Place(root,root.path,root.label,0));
        return result;
    }
    static List<Place> filter(List<Place> source,int tab){
        List<Place> result=new ArrayList<>();
        for(Place place:source)if(tab==0||place.root.primary==(tab==2))result.add(place);
        return result;
    }
}
