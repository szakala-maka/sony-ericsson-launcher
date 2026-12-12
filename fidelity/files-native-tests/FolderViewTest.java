package dev.k770.nativeui.files;

import dev.k770.nativeui.files.FilesTransfer.Info;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.nio.file.Files;
import java.nio.file.Path;

public final class FolderViewTest {
    private static Info row(String id,String name,long size,long date){
        boolean folder=name.equals("Zoom");
        return new Info("content://fixture/"+id,id,name,folder?"inode/directory":"image/test",size,date,
                folder,!folder,false,false,false);
    }
    private static void expect(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    private static void mounted()throws Exception{
        Path root=Files.createTempDirectory("sony-sort-").toRealPath();
        Path big=root.resolve("Zoom.JPG"),small=root.resolve("A.jpg");
        try{
            Files.write(big,new byte[99]);Files.write(small,new byte[1]);
            LocalFiles.Root phone=new LocalFiles.Root(root.toFile(),"Phone",false);
            try(LocalFiles store=new LocalFiles(Arrays.asList(phone),write->{if(write)throw new AssertionError("write check");})){
                List<Info> rows=store.children(root.toString());
                rows.sort(FolderView.order(0));
                FolderView view=new FolderView();view.loaded(rows,false);
                Info selected=view.entries.get(1);
                expect(view.apply(3,"jpg",selected)==0&&view.entries.get(0)==selected,"mounted size and identity");
                view.apply(3,"oom",selected);
                expect(view.entries.size()==1&&store.children(root.toString()).size()==2,"complete backing listing");
            }
        }finally{Files.deleteIfExists(big);Files.deleteIfExists(small);Files.delete(root);}
    }
    public static void main(String[] args)throws Exception{
        mounted();
        Info folder=row("folder","Zoom",0,0),one=row("a","Sun.JPG",10,90),
                two=row("b","Sun.JPG",20,20),gif=row("c","Rain.gif",Long.MAX_VALUE,30),
                unknown=row("d","Air.png",-1,-1);
        List<Info> rows=Arrays.asList(folder,two,unknown,one,gif);
        rows.sort(FolderView.order(0));
        FolderView view=new FolderView();
        view.loaded(rows,false);
        expect(view.entries.equals(Arrays.asList(folder,unknown,gif,one,two)),"name and duplicate identity");
        expect(view.apply(1,"",two)==3&&view.entries.equals(Arrays.asList(folder,one,gif,two,unknown)),"date");
        expect(view.apply(2,"",two)==3&&view.entries.equals(Arrays.asList(folder,gif,one,two,unknown)),"extension");
        expect(view.apply(3,"",two)==2&&view.entries.equals(Arrays.asList(folder,gif,two,one,unknown)),"size");
        expect(view.apply(3,"UN.j",two)==0&&view.entries.equals(Arrays.asList(two,one)),"substring");
        expect(view.apply(0,"UN.j",two)==1&&view.entries.get(1)==two,"sort filtered duplicates");
        PictureBrowser pictures=new PictureBrowser(view.entries,"Pictures");
        expect(pictures.count()==2&&pictures.adjacent(1,1)==0&&pictures.number(1)==2,"filtered viewer");
        view.apply(0,"missing",two);
        expect(view.entries.isEmpty()&&view.apply(0,"",null)==4,"recover from no matches");
        Locale original=Locale.getDefault();
        try{
            Locale.setDefault(new Locale("tr"));
            view.apply(0,"AI",two);
            expect(view.entries.equals(Arrays.asList(unknown,gif)),"locale independent");
        }finally{Locale.setDefault(original);}
        view.apply(0,"zoom",gif);
        expect(view.entries.equals(Arrays.asList(folder)),"replacement can find previously hidden folders");
        view.reset(true);view.loaded(Arrays.asList(one),false);
        expect(view.entries.isEmpty(),"refresh removes stale matches");
        view.apply(0,"",null);
        expect(view.entries.equals(Arrays.asList(one)),"clearing search uses fresh snapshot");
        view.apply(0,"zzz",one);view.reset(false);view.loaded(rows,true);
        expect(view.query.isEmpty()&&view.entries.equals(Arrays.asList(folder)),"destination folders only");
        System.out.println("PASS folder sort, filter, selection, picture indices and destination isolation");
    }
}
