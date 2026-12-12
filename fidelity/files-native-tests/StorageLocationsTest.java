package dev.k770.nativeui.files;
import java.nio.file.*;
import java.util.*;

public final class StorageLocationsTest {
    private static void check(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args)throws Exception{
        Path base=Files.createTempDirectory("sony-places");
        Path phone=Files.createDirectory(base.resolve("phone")),card=Files.createDirectory(base.resolve("card"));
        Path a=Files.createDirectory(phone.resolve("Pictures")),b=Files.createDirectory(card.resolve("Pictures"));
        Path music=Files.createDirectory(card.resolve("Music"));
        try{
            LocalFiles.Root p=new LocalFiles.Root(phone.toFile(),"Phone",true,true);
            LocalFiles.Root c=new LocalFiles.Root(card.toFile(),"Card",false,false);
            List<StorageLocations.Place> all=StorageLocations.scan(Arrays.asList(c,p));
            check(all.size()==5);
            check(StorageLocations.filter(all,1).size()==3);
            check(StorageLocations.filter(all,2).size()==2);
            check(StorageLocations.filter(all,1).get(0).path.equals(b.toRealPath().toString()));
            check(StorageLocations.filter(all,2).get(0).path.equals(a.toRealPath().toString()));
            check(!StorageLocations.filter(all,1).get(1).root.writable);
            check(StorageLocations.filter(StorageLocations.scan(Arrays.asList(p)),1).isEmpty());
            check(StorageLocations.scan(Collections.emptyList()).isEmpty());
            check(StorageLocations.filter(all,0).get(2).icon==59954);
            System.out.println("PASS 9 storage checks");
        }finally{for(Path path:Arrays.asList(music,a,b,phone,card,base))Files.deleteIfExists(path);}
    }
}
