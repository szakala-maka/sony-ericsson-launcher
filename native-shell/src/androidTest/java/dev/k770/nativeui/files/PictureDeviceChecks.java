package dev.k770.nativeui.files;

import android.graphics.*;
import android.os.Bundle;
import dev.k770.nativeui.*;
import java.io.*;

/** Isolate the file UI from mounted volumes and SAF. No live storage permissions. */
public final class PictureDeviceChecks {
    private final SonyFilesApp app;
    private final FilesSession session;
    private final File dir;
    private PictureDeviceChecks(NativeLauncherActivity host,File dir){
        this.dir=dir;
        SonyUi ui=new SonyUi(host,host.originalView.artwork,host.originalView.chrome,()->{},()->{},(route,args)->{});
        app=new SonyFilesApp(ui);
        session=FilesSession.obtain(host,null);
    }
    private void key(int code){app.key(code,0,0);}
    private static void require(boolean value,String what){if(!value)throw new AssertionError(what);}
    private void expect(String mode){require(mode.equals(app.save().getString("mode")),"expected "+mode+" got "+app.save().getString("mode"));}
    private Bitmap export(String label)throws Exception{
        Bitmap image=Bitmap.createBitmap(240,320,Bitmap.Config.ARGB_8888);
        app.draw(new Canvas(image));
        try(FileOutputStream out=new FileOutputStream(new File(dir,label+".png"))){
            require(image.compress(Bitmap.CompressFormat.PNG,100,out),"export "+label);
        }
        return image;
    }
    public static void verify(NativeLauncherActivity host,File dir)throws Exception{
        PictureDeviceChecks checks=new PictureDeviceChecks(host,dir);
        try{checks.run();}finally{checks.app.destroy();}
    }
    private void run()throws Exception{
        session.writable=session.started=session.ready=true;session.title="Pictures";
        File volume=new File(session.context.getCacheDir(),"testVolume-"+java.util.UUID.randomUUID());
        String[] folders={"DCIM","Pictures","Music","Games","Movies","Applications"};
        require(volume.mkdir(),"test volume");
        try{
            for(String name:folders)require(new File(volume,name).mkdir(),"fixture folder");
            LocalFiles.Root phone=new LocalFiles.Root(volume,"Phone memory",true,true);
            session.places.addAll(StorageLocations.scan(java.util.Collections.singletonList(phone)));
            require(session.places.size()==7,"six categories and volume");
            app.restore(session.save());key(SonyApp.DOWN);
            require(app.save().getInt("selected")==1,"Pictures row");
            export("files-folders");
            key(SonyApp.RSK);expect("locations-more");export("files-folder-options");
            key(SonyApp.SELECT);expect("result");
            require(app.save().getString("result_body").contains("Pictures"),"folder details");
            key(SonyApp.BACK);expect("browse");
            key(SonyApp.RIGHT);key(SonyApp.RIGHT);
            require(app.save().getInt("storageTab")==2,"phone tab");
            key(SonyApp.RIGHT);require(app.save().getInt("selected")==1,"tab selection restored");
        }finally{
            session.places.clear();
            for(String name:folders)new File(volume,name).delete();
            volume.delete();
        }
        session.tree="content://fixture/tree/images";session.path.add(session.tree);
        session.folder=new FilesTransfer.Info(session.tree,"images","Pictures","inode/directory",0,0,true,false,false,false,false);
        for(String name:new String[]{"Call.jpg","Contour.jpg","Sony Ericsson.gif","Picture_Sony Ericsson_6023.1.png"})
            session.entries.add(new FilesTransfer.Info(session.tree+"/"+name,name,name,"image/test",101,0,false,true,true,true,false));
        session.pictures=new PictureBrowser(session.entries,"Pictures");
        Bundle state=session.save();app.restore(state);
        Bitmap[] page=session.thumbnails(0);
        OriginalGif gif=null;
        for(int i=0;i<4;i++)try(InputStream input=session.context.getAssets().open("sony/idle/"+session.entries.get(i).name)){
            if(i==2){
                gif=FilesSession.readAnimation(input,new android.os.CancellationSignal());
                require(gif!=null&&gif.frameCount()==15,"animated original GIF");
                page[i]=FilesSession.still(gif,true);
            }else page[i]=BitmapFactory.decodeStream(input);
            require(page[i]!=null,"original image decode");
        }
        key(SonyApp.RIGHT);key(SonyApp.DOWN);
        require(app.save().getInt("selected")==3,"last picture");
        Bitmap grid=export("files-grid");require(grid.getPixel(41,137)!=Color.BLACK,"first thumbnail");
        session.previewBitmap=FilesSession.still(gif,false);
        session.startAnimation(gif,10);
        Bitmap first=session.previewBitmap.copy(Bitmap.Config.ARGB_8888,false);
        session.advanceAnimation(10+gif.frame(0).delayMs+gif.frame(1).delayMs+50);
        require(!first.sameAs(session.previewBitmap),"viewer animates original GIF");
        session.clearPreview();
        session.previewEntry=session.entries.get(3);session.previewBitmap=page[3];
        state=app.save();state.putString("mode","preview");app.restore(state);
        expect("preview");Bitmap portrait=export("files-view");
        key(SonyApp.LSK);require(app.save().getBoolean("landscape"),"landscape");
        require(!portrait.sameAs(export("files-landscape")),"rotation");
        key(SonyApp.BACK);require(!app.save().getBoolean("landscape"),"Back returns to portrait");
        key(SonyApp.RSK);key(SonyApp.DOWN);key(SonyApp.SELECT);expect("more");
        require("Use as".equals(app.save().getString("submenu")),"use as");export("files-use");
        key(SonyApp.BACK);key(SonyApp.BACK);expect("preview");
        key(SonyApp.RSK);key(SonyApp.UP);key(SonyApp.SELECT);expect("result");key(SonyApp.BACK);expect("preview");
        key(SonyApp.CLEAR);expect("confirm");app.key(SonyApp.SELECT,0,1);expect("confirm");
        key(SonyApp.BACK);expect("preview");key(SonyApp.BACK);expect("browse");
        require(!session.busy&&session.entries.size()==4,"no destructive work");
        for(int pass=0;pass<2;pass++){
            key(SonyApp.RSK);key(SonyApp.UP);key(SonyApp.UP);key(SonyApp.SELECT);
            require("Sort by".equals(app.save().getString("submenu"))&&app.save().getInt("menu_selected")==pass*2,"sort selection");
            int direction=pass==0?SonyApp.DOWN:SonyApp.UP;
            key(direction);key(direction);key(SonyApp.SELECT);
            require(app.save().getInt("selected")==3-pass&&session.entries.get(3-pass).name.endsWith(".png"),"sorted selection");
        }
        key(SonyApp.RSK);key(SonyApp.UP);key(SonyApp.SELECT);
        app.key(9,'2',0);key(SonyApp.SELECT);
        require(session.entries.size()==1&&session.entries.get(0).name.equals("Call.jpg"),"filter Call");
        key(SonyApp.BACK);require(session.entries.size()==4&&app.save().getInt("selected")==0,"clear search");
        app.key(16,'9',0);key(SonyApp.SELECT);
        require(session.entries.isEmpty(),"direct search no matches");
        key(SonyApp.BACK);require(session.entries.size()==4,"restore folder");
    }
}
