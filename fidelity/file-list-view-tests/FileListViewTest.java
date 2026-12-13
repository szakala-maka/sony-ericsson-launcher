package dev.k770.nativeui.files;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import dev.k770.nativeui.OriginalIcon;
import dev.k770.nativeui.SonyUi;
import dev.k770.nativeui.files.FilesTransfer.Info;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Instant;
import java.util.Arrays;
import java.util.Collections;
import java.util.Set;
import javax.imageio.ImageIO;

public final class FileListViewTest {
    private static final long DATE=Instant.parse("2026-12-03T04:35:00Z").toEpochMilli();
    private final SonyUi ui;
    private final FileListView view;

    private FileListViewTest(Path assets) throws Exception {
        ui=new SonyUi(assets);
        view=new FileListView(ui);
    }

    private static Info entry(String uri,String name,String mime){
        boolean folder=mime.equals(LocalFiles.DIRECTORY);
        return new Info(uri,uri,name,mime,42,DATE,folder,!folder,false,false,false);
    }

    private Canvas render(FilesSession session,int selected,boolean thumbnails,Set<String> marks) throws Exception {
        Canvas c=new Canvas();
        view.draw(c,session,selected,"A","View","More",thumbnails,marks);
        assert c.depth==0&&c.events.get(c.events.size()-1).equals("keys View More");
        return c;
    }

    private static void has(Canvas c,String... expected){
        for(String event:expected)assert c.events.contains(event):"Missing "+event+" in "+c.events;
    }

    private void rows(Path assets) throws Exception {
        FilesSession session=new FilesSession();
        session.entries.add(entry("a","A.JPG","image/jpeg"));
        session.entries.add(entry("b","Picture (1).jpg","image/jpeg"));
        session.frames[0]=new Bitmap("wide",176,144);
        session.frames[1]=new Bitmap("tall",240,320);
        Canvas c=render(session,0,false,null);
        has(c,"icon60012 97 35","Highlight_small_image 200x32 15 64","icon59920 4 68","icon59952 31 68",
                "A 58 88 25 1","Picture (1) 58 119 25 0","rect 57 142 175 143");
        assert session.first==-1&&ui.focused==0&&ui.available==173;
        assert session.entries.get(0).name.equals("A.JPG");
        c=render(session,0,true,null);
        has(c,"Highlight_image 194x58 18 64","wide 6 71 61 116","tall 17 135 50 180",
                "A 66 88 25 1","Picture (1) 66 152 25 0","rect 57 225 175 226");
        assert c.events.stream().anyMatch(e->e.startsWith("03-Dec-2026 04:")&&e.endsWith(" 66 110 22 1")):c.events;
        assert session.first==0&&session.count==2&&session.animated==-1;
        session.entries.set(0,entry("folder","My friends",LocalFiles.DIRECTORY));
        session.entries.set(1,entry("video","Demo tour.3gp","application/octet-stream"));
        session.frames[0]=null;
        session.frames[1]=new Bitmap("video",320,240);
        session.entries.add(entry("third","Take-off.mp4","video/mp4"));
        c=render(session,1,true,null);
        has(c,"Demo tour 97 152 25 1","clip 97 127 231 159");
        c=render(session,1,true,Collections.singleton("video"));
        has(c,"icon59975 13 77","My friends 66 88 25 0","Highlight_image 194x58 18 128",
                "video 4 135 64 180","icon59944 66 132","clip 97 127 201 159",
                "icon58916 202 132","icon58912 202 196","icon59944 66 196","rect 57 289 175 290");
        assert !c.events.contains("icon58912 202 68")&&ui.available==104&&ui.label.equals("Demo tour");
        c=render(session,1,false,null);
        has(c,"icon59911 4 68","My friends 31 88 25 0","icon59944 4 99","icon59952 31 99",
                "Demo tour 58 119 25 1","Highlight_small_image 200x32 15 95");
        assert !c.events.contains("icon59952 31 68");
        LocalFiles.Root card=new LocalFiles.Root(assets.toFile(),"Card",false,false);
        session.tree=card.path.toString();
        session.places.add(new StorageLocations.Place(card,card.path,"Card",0));
        c=render(session,2,false,Collections.emptySet());
        has(c,"icon59917 31 130","icon58912 202 130");
        for(int tab=1;tab<=2;tab++){
            Canvas one=new Canvas();
            view.draw(one,session,1,"Music","Play","More",false,null,tab);
            has(one,"Demo tour 31 119 25 1");
            assert !one.events.contains("icon59917 31 99")&&!one.events.contains("icon59952 31 99");
            String prefix=tab==1?"icon60013 ":"icon60014 ";
            assert one.events.stream().anyMatch(event->event.startsWith(prefix));
        }
        System.out.println("PASS compact and thumbnail geometry, dates, selection, video frames and storage");
    }

    private void scroll() throws Exception {
        FilesSession session=new FilesSession();
        render(session,0,true,null);
        assert session.first==-1;
        for(int i=0;i<10;i++)session.entries.add(entry("file"+i,"same.long.name.txt","text/plain"));
        session.entries.set(3,entry("file3","MusicDJ demo.mid","audio/midi"));
        session.entries.set(4,entry("file4","Wonderful alarm.m4a","audio/mp4"));
        session.entries.set(5,entry("file5","Clarity.thm","application/octet-stream"));
        ui.pan=12;
        Canvas c=render(session,9,false,Collections.singleton("file9"));
        has(c,"icon59932 4 68","icon59930 4 99","icon59942 4 130","icon58912 202 223","icon58916 202 254",
                "Highlight_small_image 200x32 15 250","same.long.name.txt 46 274 25 1",
                "clip 58 249 201 281","rect 232 133 239 289");
        assert ui.focused==9&&ui.available==143&&ui.label.equals("same.long.name.txt");
        assert session.first==-1;
        ui.pan=0;
        ui.now=1;
        session.entries.set(9,entry("file9","anim.gif","image/gif"));
        session.animation=new Bitmap("animated",60,45);
        c=render(session,9,true,null);
        assert session.first==7&&session.count==3&&session.animated==9;
        has(c,"animated 4 199 64 244","Highlight_image 194x58 18 192","rect 232 222 239 289");
        c=render(session,0,true,null);
        assert session.first==0&&session.count==3;
        has(c,"Highlight_image 194x58 18 64","rect 232 65 239 132");
        System.out.println("PASS empty list, bounded scrolling, URI marks, media types, active pan and GIF frame");
    }

    private void captures(Path root) throws Exception {
        // Original LCD palette uses BGR icon channels quantized to RGB565.
        int pixels=0;
        int[][] samples={{61,60012,97,35},{95,60012,73,35},{117,60012,77,35},{63,59920,4,68},
                {63,59952,31,68},{97,59944,4,99},{95,59944,66,132},{119,59911,4,68},{117,59975,13,77},
                {125,59954,4,99},{125,59932,4,161},{125,59930,4,223},{190,58912,202,68},{196,58916,202,68}};
        for(int[] s:samples){
            BufferedImage frame=ImageIO.read(root.resolve(String.format("step-%03d.png",s[0])).toFile());
            OriginalIcon icon=ui.original(s[1]);
            int[] argb=icon.copyArgb();
            for(int i=0;i<argb.length;i++){
                int p=argb[i];
                if((p>>>24)!=255)continue;
                int r=(p&255)/8*255/31,g=(p>>>8&255)/4*255/63,b=(p>>>16&255)/8*255/31;
                int actual=frame.getRGB(s[2]+i%icon.width,s[3]+i/icon.width)&0xffffff;
                assert actual==(r<<16|g<<8|b):Arrays.toString(s)+" pixel "+i;
                pixels++;
            }
        }
        for(int[] s:new int[][]{{61,225},{63,142},{95,289},{97,173},{117,161},{119,111}}){
            BufferedImage frame=ImageIO.read(root.resolve(String.format("step-%03d.png",s[0])).toFile());
            for(int x=57;x<175;x++)assert frame.getRGB(x,s[1])==-1:Arrays.toString(s);
        }
        System.out.println("PASS "+pixels+" opaque LCD icon pixels across "+samples.length+" samples and six dividers");
    }

    public static void main(String[] args) throws Exception {
        Path assets=Paths.get(args[0]);
        FileListViewTest test=new FileListViewTest(assets);
        test.rows(assets);
        test.scroll();
        if(args.length>1)test.captures(Paths.get(args[1]));
    }
}
