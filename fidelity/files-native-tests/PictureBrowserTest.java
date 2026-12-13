package dev.k770.nativeui.files;

import java.util.ArrayList;
import java.util.List;
import dev.k770.nativeui.files.FilesTransfer.Info;

public final class PictureBrowserTest {
    private static Info item(String name,String mime,boolean folder,boolean regular){
        return new Info("content://tree/"+name,name,name,mime,20,5,folder,regular,false,false,false);
    }
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    public static void main(String[] args){
        List<Info> rows=new ArrayList<>();
        rows.add(item("child","folder",true,false));
        rows.add(item("Call.jpg","application/octet-stream",false,true));
        rows.add(item("without extension","image/jpeg",false,true));
        PictureBrowser camera=new PictureBrowser(rows,"Holiday");
        check(camera.defaultGrid&&camera.count()==2,"picture directory with a folder");
        check(camera.number(0)==0&&camera.number(1)==1&&camera.number(2)==2,"image ordinals");
        check(camera.adjacent(2,1)==1&&camera.adjacent(1,-1)==2,"skip folders and wrap");
        rows.add(item("note.txt","text/plain",false,true));
        rows.add(item("virtual.jpg","image/jpeg",false,false));
        for(int i=0;i<6;i++)rows.add(item(i+".png","image/png",false,true));
        PictureBrowser mixed=new PictureBrowser(rows,"Documents");
        check(!mixed.defaultGrid&&new PictureBrowser(rows,"Pictures").defaultGrid,"mixed defaults");
        check(mixed.count()==8&&mixed.adjacent(2,1)==5&&mixed.adjacent(5,-1)==2,"skip text and virtual");
        check(mixed.move(0,-1,0)==10&&mixed.move(10,1,0)==0,"horizontal wrap");
        check(mixed.move(8,0,1)==10&&mixed.move(10,0,-1)==7,"short last row");
        check(mixed.move(1,0,-1)==10&&mixed.move(9,0,1)==0,"vertical wrap");
        check(PictureBrowser.page(8)==0&&PictureBrowser.page(9)==9,"page boundary");
        for(int size=1;size<=rows.size();size++){
            PictureBrowser page=new PictureBrowser(rows.subList(0,size),"Pictures");
            for(int i=0;i<size;i++){
                for(int direction:new int[]{-1,1}){
                    int across=page.move(i,direction,0),down=page.move(i,0,direction);
                    check(across>=0&&across<size&&down>=0&&down<size,"selection stays in directory");
                    if(page.number(i)>0)check(page.adjacent(page.adjacent(i,direction),-direction)==i,"viewer round trip");
                }
            }
        }
        rows.clear();
        for(String extension:new String[]{"MP4","m4v","3gp","3gpp","webm","mkv"}){
            Info clip=item("demo."+extension,"application/octet-stream",false,true);
            check(PictureBrowser.isVideo(clip)&&!PictureBrowser.isPicture(clip),"video extension "+extension);
            rows.add(clip);
        }
        check(!PictureBrowser.isVideo(item("temp.mp4","video/mp4",false,false)),"virtual video");
        for(int size=rows.size();size<=60;size++){
            PictureBrowser videos=new PictureBrowser(rows,"Movies");
            check(videos.videoFolder&&videos.defaultGrid&&videos.count()==0,"no video in image slideshow");
            for(int selected=0;selected<size;selected++){
                for(int columns:new int[]{3,5}){
                    int next=videos.move(selected,0,1,columns);
                    check(next<size&&next>=0,"bounded rows");
                    check(videos.move(selected,1,0,columns)==(selected+1)%size,"right wraps");
                    if(selected+columns<size)check(next==selected+columns,"move within column");
                }
            }
            rows.add(item("track"+size,"video/mp4",false,true));
        }
        check(PictureBrowser.sample(4000,3000,144)==32&&PictureBrowser.sample(640,320,640)==1,"sample bounds");
        check(PictureBrowser.sample(0,20,144)==0&&PictureBrowser.sample(10001,10000,640)==0,"malformed or oversized");
        check("a.b".equals(PictureBrowser.caption("a.b.jpeg"))&&".hidden".equals(PictureBrowser.caption(".hidden")),"picture label");
        System.out.println("PASS picture grid movement, folder and SAF filtering, viewer order and bounded sampling");
    }
}
