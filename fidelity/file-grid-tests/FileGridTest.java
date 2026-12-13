package dev.k770.nativeui.files;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Rect;
import dev.k770.nativeui.SonyUi;
import dev.k770.nativeui.files.FilesTransfer.Info;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Collections;
import java.util.Locale;
import javax.imageio.ImageIO;

/** The production renderer emits every tested coordinate. Captures are optional host inputs. */
public final class FileGridTest {
    private static final SonyUi ui=new SonyUi();
    private static final PictureCanvas grid=new PictureCanvas(ui);
    private static int borderSamples,iconSamples,extentChecks;
    private static Path captures;

    private static void require(boolean valid,String message){
        if(!valid)throw new AssertionError(message);
    }
    private static Info row(String name,String mime){
        boolean folder=mime.isEmpty();
        return new Info("uri/"+name,"id/"+name,name,mime,0,0,folder,!folder,false,false,false);
    }
    private static BufferedImage lcd(int step)throws Exception{
        return ImageIO.read(captures.resolve(String.format(Locale.ROOT,"step-%03d.png",step)).toFile());
    }
    private static Canvas render(FilesSession session,int selected,int columns)throws Exception{
        Canvas c=new Canvas();
        grid.grid(c,session,selected,"Title","View","More",columns,null);
        require("View/More".equals(c.keys),"softkeys");
        return c;
    }
    private static int count(Canvas c,int id){
        int n=0;
        for(Canvas.Image image:c.images)if(image.bitmap.id==id)n++;
        return n;
    }

    private static void checkFrame(Canvas c,BufferedImage lcd,int columns){
        int n=0;
        for(int y=96;y<290;y++)for(int x=0;x<240;x++){
            int ink=c.pixels[y][x];
            if(ink==0xffffffff||ink==0xff9c999c){
                require(lcd.getRGB(x,y)==ink,"selection at "+x+","+y);
                n++;
            }
        }
        require(n==(columns==5?237:393),"incomplete selection "+n);
        borderSamples+=n;
    }

    private static void checkIcon(Canvas c,BufferedImage lcd,int id,int expected){
        int n=0;
        for(Canvas.Image image:c.images)if(image.bitmap.id==id){
            Bitmap icon=image.bitmap;
            for(int i=0;i<icon.pixels.length;i++){
                int raw=icon.pixels[i];
                if((raw>>>24)<250)continue;
                int x=image.box.left+i%icon.width,y=image.box.top+i/icon.width;
                int rgb=lcd.getRGB(x,y);
                // The native bank swaps R/B. These specific opaque samples differ by at most one.
                for(int s=0;s<=16;s+=8)
                    require(Math.abs(((rgb>>>s)&255)-((raw>>>(16-s))&255))<=1,
                            "icon "+id+" at "+x+","+y);
                n++;
            }
        }
        require(n==expected,"icon "+id+" sample count "+n);
        iconSamples+=n;
    }

    private static boolean filmstrip(Canvas c,int x,int y){
        for(Canvas.Image call:c.images)if(call.bitmap.id==60016){
            int i=x-call.box.left,j=y-call.box.top;
            if(i>=0&&j>=0&&i<call.bitmap.width&&j<call.bitmap.height
                    &&(call.bitmap.pixels[j*call.bitmap.width+i]>>>24)!=0)return true;
        }
        return false;
    }

    private static void checkBounds(Canvas c,BufferedImage lcd,Bitmap image,int x,int y,int w,int h){
        int l=x+w,t=y+h,r=x,b=y;
        for(int j=y;j<y+h;j++)for(int i=x;i<x+w;i++)if(lcd.getRGB(i,j)!=0xff000000&&!filmstrip(c,i,j)){
            l=Math.min(l,i);t=Math.min(t,j);r=Math.max(r,i+1);b=Math.max(b,j+1);
        }
        for(Canvas.Image call:c.images)if(call.bitmap==image){
            Rect box=call.box;
            require(l==box.left&&t==box.top&&r==box.right&&b==box.bottom,"image bounds at "+x+","+y);
            extentChecks++;
            return;
        }
        throw new AssertionError("missing image");
    }

    private static void captures(int cols)throws Exception{
        boolean small=cols==5;
        int w=small?42:72,h=small?32:54,y=small?103:110;
        FilesSession pictures=new FilesSession(row("A.jpg","image/jpeg"),row("B.jpg","image/jpeg"));
        pictures.images[0]=new Bitmap(176,144);
        pictures.images[1]=new Bitmap(240,320);
        Canvas c=render(pictures,0,cols);
        BufferedImage ref=lcd(small?59:65);
        checkFrame(c,ref,cols);
        checkIcon(c,ref,60012,363);
        checkIcon(c,ref,60014,236);
        checkBounds(c,ref,pictures.images[0],5,y,w,h);
        checkBounds(c,ref,pictures.images[1],5+w+3,y,w,h);
        require(c.caption.equals("A")&&pictures.focus==-1,"frozen picture");

        FilesSession videos=new FilesSession(row("Other",""),row("Demo tour.3gp","video/3gpp"),
                row("Take-off.3gp","video/3gpp"));
        videos.images[1]=new Bitmap(176,144);
        videos.images[2]=new Bitmap(176,144);
        c=render(videos,1,cols);
        ref=lcd(small?93:99);
        checkFrame(c,ref,cols);
        checkIcon(c,ref,60012,363);
        checkIcon(c,ref,60014,236);
        checkIcon(c,ref,60016,364);
        checkBounds(c,ref,videos.images[2],5+2*(w+3),y,w,h);
        require(c.caption.equals("Demo tour"),"video caption");

        FilesSession folders=new FilesSession(row("My friends",""));
        c=render(folders,0,cols);
        ref=lcd(small?113:115);
        checkFrame(c,ref,cols);
        checkIcon(c,ref,60012,363);
        checkIcon(c,ref,59975,401);
        require(count(c,60014)==0&&c.caption.equals("My friends"),"folder header");
    }

    private static void marks()throws Exception{
        Info[] rows=new Info[8];
        rows[0]=row("Other","");rows[1]=row("A","");
        for(int i=2;i<8;i++)rows[i]=row(i+".jpg","image/jpeg");
        FilesSession session=new FilesSession(rows);
        Canvas c=new Canvas();
        grid.grid(c,session,5,"Pictures","Mark","More",3,Collections.emptySet());
        checkFrame(c,lcd(31),3);
        checkIcon(c,lcd(31),58912,6*256);
        c=new Canvas();
        grid.grid(c,session,6,"Pictures","Unmark","More",3,
                new java.util.HashSet<>(Arrays.asList(rows[5].uri,rows[6].uri)));
        checkFrame(c,lcd(34),3);
        checkIcon(c,lcd(34),58912,4*256);
        checkIcon(c,lcd(34),58916,2*268);
    }

    private static void behavior()throws Exception{
        Info[] rows=new Info[26];
        for(int i=0;i<rows.length;i++)rows[i]=row(i+".gif","image/gif");
        FilesSession session=new FilesSession(rows);
        Canvas c=render(session,24,5);
        require(session.first==0&&session.count==25&&count(c,59982)==25
                &&c.pixels[241][183]==-1,"last small cell");
        c=render(session,25,5);
        require(session.first==25&&session.count==25&&count(c,59982)==1&&c.pixels[101][3]==-1,"tail");
        c=new Canvas();
        grid.grid(c,session,9,"Pictures","View","More");
        require(session.first==9&&session.count==9&&count(c,59982)==9,"old overload");

        session.frame=new Bitmap(24,16);
        ui.now=0;
        c=render(session,0,3);
        require(c.pixels[110][5]==0xff525552&&session.focus==-1,"initial outline");
        ui.now=120;
        c=render(session,0,3);
        require(session.focus==0&&count(c,0)==1,"one focused frame");
        ui.now=125;
        require(render(session,1,3).caption.equals("0"),"delayed name");
        ui.now=-1;
        require(render(session,2,5).caption.equals("2"),"frozen draw");
        ui.now=140;
        require(render(session,1,3).caption.equals("0"),"live motion preserved");
        require(render(session,1,5).pixels[103][50]==0xff525552,"new grid size starts reveal");

        ui.now=-1;
        FilesSession mixed=new FilesSession(row("A",""),row("song.mp3","audio/mpeg"),
                row("clip.mp4","video/mp4"),row("note.txt","text/plain"));
        c=new Canvas();
        grid.grid(c,mixed,2,"Mixed","Unmark","More",5,Collections.singleton(mixed.entries.get(2).uri));
        for(int id:new int[]{59975,59984,60008,59919,58916,60016})require(count(c,id)==1,"icon "+id);
        require(count(c,58912)==2,"only regular files markable");
        LocalFiles.Root card=new LocalFiles.Root(Paths.get(".").toFile(),"Card",false,false);
        mixed.tree=card.path.toString();
        mixed.places.add(new StorageLocations.Place(card,card.path,"Card",0));
        require(count(render(mixed,1,3),60013)==1,"card storage");
    }
    public static void main(String[] args)throws Exception{
        behavior();
        System.out.println("PASS grid paging, marks, motion, storage and fallbacks");
        if(args.length>0){
            captures=Paths.get(args[0]);
            captures(5);captures(3);marks();
            System.out.println("PASS "+borderSamples+" selection pixels, "+iconSamples+
                    " opaque icon samples, "+extentChecks+" thumbnail bounds");
        }
    }
}
