package dev.k770.nativeui.files;

import java.nio.file.*;
import java.util.Arrays;

public final class MemoryStatusScanTest {
    private static void check(boolean ok,String message){
        if(!ok)throw new AssertionError(message);
    }
    public static void main(String[] args)throws Exception{
        Path base=Paths.get(args[0]).toRealPath();
        MemoryStatusScan links=new MemoryStatusScan();
        links.add(base.resolve("Mounted"));
        check(links.partial&&Arrays.stream(links.count).sum()==0,"link traversal or missing partial flag");

        Path root=Files.createDirectory(base.resolve("Phone"));
        String[] folders={"DCIM","Pictures","Music","Games","Movies","Applications","Themes",
                "Web pages","Documents","Messages","Download","My friends"};
        for(int i=0;i<folders.length;i++){
            Path dir=Files.createDirectories(root.resolve(folders[i]).resolve("sub"));
            Files.write(dir.resolve("sample.dat"),new byte[i]);
        }
        Files.write(root.resolve("sample.JPG"),new byte[120]);
        Files.write(root.resolve("Documents/test.M4A"),new byte[45]);
        Files.write(root.resolve("Download/sample.jpg"),new byte[100]);
        MemoryStatusScan all=new MemoryStatusScan();
        all.add(root);
        check(!all.partial,"normal scan partial");
        check(Arrays.equals(all.bytes,new long[]{0,121,47,3,4,5,6,7,8,9,110,11}),"category totals");
        check(Arrays.equals(all.count,new int[]{1,2,2,1,1,1,1,1,1,1,2,1}),"counts, including zero-length");
        MemoryStatusScan limited=new MemoryStatusScan(2,5000);
        limited.add(root);
        check(limited.partial&&Arrays.stream(limited.count).sum()<=2,"entry budget");
        MemoryStatusScan expired=new MemoryStatusScan(5000,0);
        expired.add(root);
        check(expired.partial&&Arrays.stream(expired.count).sum()==0,"deadline");
        MemoryStatusScan cancelled=new MemoryStatusScan();
        Thread.currentThread().interrupt();
        cancelled.add(root);
        check(Thread.interrupted()&&cancelled.partial&&Arrays.stream(cancelled.count).sum()==0,"cancelled");
        Path deep=Files.createDirectory(base.resolve("Deep"));
        Path path=deep;
        for(int i=0;i<26;i++)path=Files.createDirectory(path.resolve("d"));
        Files.write(path.resolve("file"),new byte[17]);
        MemoryStatusScan depth=new MemoryStatusScan();
        depth.add(deep);
        check(depth.partial&&Arrays.stream(depth.count).sum()==0,"depth budget");
        MemoryStatusScan missing=new MemoryStatusScan();
        missing.add(base.resolve("Unmounted"));
        check(missing.partial,"removed volume");
        check("538 B".equals(MemoryStatusScan.size(538))&&"254 KB".equals(MemoryStatusScan.size(254*1024))
                &&"1.0 MB".equals(MemoryStatusScan.size(1048576))&&"15 MB".equals(MemoryStatusScan.size(15*1048576))
                &&"4.0 GB".equals(MemoryStatusScan.size(1L<<32)),"formatting");
        System.out.println("PASS Memory status categories, sizes, junction exclusion, scan limits, removal and cancellation");
    }
}
