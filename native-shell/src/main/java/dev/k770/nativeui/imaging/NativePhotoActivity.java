package dev.k770.nativeui.imaging;

import android.Manifest;
import android.app.Activity;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.media.ExifInterface;
import android.net.Uri;
import android.os.*;
import dev.k770.nativeui.SonyApp;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

/** Bounded bitmap PhotoDJ editor. Originals are read-only; Save always inserts a copy. */
public final class NativePhotoActivity extends ImagingActivity {
    private static final int PICK=7792,WRITE_PERMISSION=7793,MAX_SIDE=1600,UNDO_LIMIT=3;
    private enum Page{EMPTY,PHOTO,MENU,CROP,RED_EYE,CONFIRM_OPEN,CONFIRM_EXIT}
    private Page page=Page.EMPTY;
    private final ExecutorService io=Executors.newSingleThreadExecutor(r->new Thread(r,"Sony PhotoDJ"));
    private final ArrayDeque<Bitmap> undo=new ArrayDeque<>();
    private final Paint pixels=new Paint(),mark=new Paint();
    private Bitmap image;
    private Uri source;
    private volatile boolean destroyed;
    private boolean busy,dirty;
    private String status="",recoveryName="photodj-"+UUID.randomUUID()+".png";
    private int selected,cx,cy,radius=16;
    private Rect crop;
    private final RectF displayed=new RectF();
    private static final String[] OPTIONS={"Rotate right","Rotate left","Crop","Brightness +","Brightness -","Contrast +","Contrast -","Red-eye removal","Undo","Save picture","Open picture"};
    private interface Edit{Bitmap run(Bitmap input);}
    @Override public void onCreate(Bundle state){
        super.onCreate(state);if(ui==null)return;pixels.setFilterBitmap(false);mark.setColor(Color.WHITE);mark.setStyle(Paint.Style.STROKE);mark.setStrokeWidth(1);
        String uri=state==null?getIntent().getStringExtra("uri"):state.getString("source");
        if(state!=null){String recovery=state.getString("recovery","");if(recovery.matches("photodj-[0-9a-fA-F-]{36}\\.png")&&new File(getCacheDir(),recovery).isFile()){recoveryName=recovery;load(Uri.fromFile(new File(getCacheDir(),recovery)),true);if(uri!=null)source=Uri.parse(uri);return;}}
        if(uri!=null&&"content".equalsIgnoreCase(Uri.parse(uri).getScheme()))load(Uri.parse(uri),false);
    }
    private void pick(){
        if(busy)return;
        Intent pick=new Intent(Intent.ACTION_OPEN_DOCUMENT);pick.setType("image/*");pick.addCategory(Intent.CATEGORY_OPENABLE);pick.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try{startActivityForResult(pick,PICK);}catch(RuntimeException unavailable){status="Picture picker unavailable";refresh();}
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);if(request!=PICK||result!=Activity.RESULT_OK||data==null||data.getData()==null)return;
        Uri uri=data.getData();if(!"content".equalsIgnoreCase(uri.getScheme())){status="Unsupported image source";refresh();return;}
        if((data.getFlags()&Intent.FLAG_GRANT_READ_URI_PERMISSION)!=0)try{getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(SecurityException ignored){}
        load(uri,false);
    }
    private InputStream input(Uri uri)throws IOException{
        if("file".equals(uri.getScheme())){File file=new File(uri.getPath());if(!file.getCanonicalFile().getParentFile().equals(getCacheDir().getCanonicalFile())||!file.getName().equals(recoveryName))throw new IOException("Invalid recovery");return new FileInputStream(file);}
        InputStream stream=getContentResolver().openInputStream(uri);if(stream==null)throw new IOException("Image unavailable");return stream;
    }
    private void load(Uri uri,boolean recovery){
        busy=true;status="Loading...";refresh();
        io.execute(()->{
            Bitmap decoded=null;
            try{
                BitmapFactory.Options options=new BitmapFactory.Options();options.inJustDecodeBounds=true;try(InputStream stream=input(uri)){BitmapFactory.decodeStream(stream,null,options);}
                if(options.outWidth<1||options.outHeight<1||(long)options.outWidth*options.outHeight>250000000L)throw new IOException("Unsupported image");
                options.inSampleSize=1;while(options.outWidth/options.inSampleSize>MAX_SIDE||options.outHeight/options.inSampleSize>MAX_SIDE)options.inSampleSize*=2;
                options.inJustDecodeBounds=false;options.inPreferredConfig=Bitmap.Config.ARGB_8888;options.inScaled=false;
                try(InputStream stream=input(uri)){decoded=BitmapFactory.decodeStream(stream,null,options);}if(decoded==null)throw new IOException("Unsupported image");
                if(!recovery){int orientation;try(InputStream stream=input(uri)){orientation=new ExifInterface(stream).getAttributeInt(ExifInterface.TAG_ORIENTATION,ExifInterface.ORIENTATION_NORMAL);}catch(IOException|RuntimeException noExif){orientation=ExifInterface.ORIENTATION_NORMAL;}
                    Matrix matrix=new Matrix();switch(orientation){
                        case ExifInterface.ORIENTATION_FLIP_HORIZONTAL:matrix.setScale(-1,1);break;case ExifInterface.ORIENTATION_ROTATE_180:matrix.setRotate(180);break;
                        case ExifInterface.ORIENTATION_FLIP_VERTICAL:matrix.setScale(1,-1);break;case ExifInterface.ORIENTATION_TRANSPOSE:matrix.setRotate(90);matrix.postScale(-1,1);break;
                        case ExifInterface.ORIENTATION_ROTATE_90:matrix.setRotate(90);break;case ExifInterface.ORIENTATION_TRANSVERSE:matrix.setRotate(270);matrix.postScale(-1,1);break;case ExifInterface.ORIENTATION_ROTATE_270:matrix.setRotate(270);break;
                    }
                    if(!matrix.isIdentity()){Bitmap rotated=Bitmap.createBitmap(decoded,0,0,decoded.getWidth(),decoded.getHeight(),matrix,false);if(rotated!=decoded)decoded.recycle();decoded=rotated;}
                }
                Bitmap result=decoded;runOnUiThread(()->{if(destroyed){result.recycle();return;}clearBitmaps();image=result;if(!recovery)source=uri;dirty=recovery;busy=false;page=Page.PHOTO;status=recovery?"Recovered unsaved copy":"";refresh();});
            }catch(IOException|RuntimeException|OutOfMemoryError failure){if(decoded!=null&&!decoded.isRecycled())decoded.recycle();runOnUiThread(()->{if(destroyed)return;busy=false;status="Picture could not be opened";refresh();});}
        });
    }
    private void edit(Edit operation){
        if(busy||image==null)return;busy=true;status="Working...";Bitmap input=image;refresh();
        io.execute(()->{Bitmap result=null;
            try{result=operation.run(input);if(result==null)throw new IllegalStateException("No bitmap");if(result==input)result=input.copy(Bitmap.Config.ARGB_8888,true);if(result==null)throw new IllegalStateException("No bitmap");
                recover(result);Bitmap output=result;
                runOnUiThread(()->{if(destroyed){output.recycle();return;}undo.addLast(input);while(undo.size()>UNDO_LIMIT)undo.removeFirst().recycle();image=output;busy=false;dirty=true;status="";page=Page.PHOTO;refresh();});
            }catch(RuntimeException|OutOfMemoryError failure){if(result!=null&&result!=input&&!result.isRecycled())result.recycle();runOnUiThread(()->{if(destroyed)return;busy=false;status="Edit could not be applied";page=Page.PHOTO;refresh();});}
        });
    }
    private void recover(Bitmap bitmap){
        File temporary=new File(getCacheDir(),recoveryName+".tmp"),target=new File(getCacheDir(),recoveryName);
        try(FileOutputStream output=new FileOutputStream(temporary)){if(!bitmap.compress(Bitmap.CompressFormat.PNG,100,output))throw new IOException("Recovery failed");}
        catch(IOException|RuntimeException failure){temporary.delete();return;}
        if(!temporary.renameTo(target))temporary.delete();
    }
    private void adjust(int brightness,float contrast){edit(input->{Bitmap output=input.copy(Bitmap.Config.ARGB_8888,true);int width=output.getWidth(),height=output.getHeight();int[] row=new int[width];for(int y=0;y<height;y++){output.getPixels(row,0,width,0,y,width,1);for(int x=0;x<width;x++)row[x]=ImagingAlgorithms.adjust(row[x],brightness,contrast);output.setPixels(row,0,width,0,y,width,1);}return output;});}
    private void saveCopy(){
        if(image==null||busy)return;
        if(Build.VERSION.SDK_INT<=28&&checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE)!=PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE},WRITE_PERMISSION);return;}
        busy=true;status="Saving...";Bitmap bitmap=image;refresh();
        io.execute(()->{try{Uri saved=ImagingStore.save(this,"PhotoDJ_",output->{if(!bitmap.compress(Bitmap.CompressFormat.JPEG,95,output))throw new IOException("JPEG save failed");});runOnUiThread(()->{if(destroyed)return;source=saved;busy=false;dirty=false;status="Copy saved to Pictures";page=Page.PHOTO;refresh();});}
            catch(IOException|RuntimeException failure){runOnUiThread(()->{if(destroyed)return;busy=false;status="Copy could not be saved";refresh();});}});
    }
    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] grants){super.onRequestPermissionsResult(request,permissions,grants);if(request==WRITE_PERMISSION){status=checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE)==PackageManager.PERMISSION_GRANTED?"Press Save as copy to save":"Storage permission denied";refresh();}}
    @Override void drawLcd(Canvas c)throws IOException{
        String title=symbol("MENU_PICTURE_EDITOR_TXT","PhotoDJ");
        if(page==Page.EMPTY){ui.message(c,title,status.isEmpty()?"Open a picture to edit":status,0,label("Open"),label("Back"));Bitmap icon=ui.artwork.icon("ENTERTAINMENT_MENU_PICTUREEDITOR_ICN");c.drawBitmap(icon,(240-icon.getWidth())/2f,185,pixels);return;}
        if(page==Page.CONFIRM_OPEN||page==Page.CONFIRM_EXIT){ui.message(c,title,"Discard unsaved changes?",0,label("Yes"),label("No"));return;}
        if(page==Page.MENU){ArrayList<String> rows=new ArrayList<>();for(String value:OPTIONS)rows.add(label(value));ui.list(c,title,rows,selected,label("Select"),label("Back"));return;}
        ui.title(c,title);
        if(image!=null){float scale=Math.min(240f/image.getWidth(),211f/image.getHeight());float width=image.getWidth()*scale,height=image.getHeight()*scale;displayed.set((240-width)/2,64+(211-height)/2,(240+width)/2,64+(211+height)/2);c.drawBitmap(image,null,displayed,pixels);
            if(page==Page.CROP&&crop!=null)c.drawRect(displayed.left+crop.left*scale,displayed.top+crop.top*scale,displayed.left+crop.right*scale,displayed.top+crop.bottom*scale,mark);
            if(page==Page.RED_EYE){float x=displayed.left+cx*scale,y=displayed.top+cy*scale;c.drawCircle(x,y,radius*scale,mark);c.drawLine(x-4,y,x+4,y,mark);c.drawLine(x,y-4,x,y+4,mark);}
        }
        String line=busy?status:page==Page.CROP?"Move: arrows  Size: 1/3":page==Page.RED_EYE?"Move: arrows  Radius: 1/3":status;
        int save=c.save();c.clipRect(0,273,240,290);ui.text(c,line,3,287,14,ui.artwork.color("Text"));c.restoreToCount(save);
        ui.softkeys(c,busy?"...":label(page==Page.PHOTO?"More":"Apply"),label("Back"));
    }
    @Override boolean key(int key,int unicode,int repeat){
        if(busy){if(key==SonyApp.BACK||key==SonyApp.RSK)status="Please wait";return true;}
        if(key==SonyApp.END){leave();return true;}
        if(key==SonyApp.BACK||key==SonyApp.RSK){
            if(page==Page.CONFIRM_EXIT||page==Page.CONFIRM_OPEN||page==Page.MENU||page==Page.CROP||page==Page.RED_EYE)page=Page.PHOTO;else leave();refresh();return true;
        }
        if(page==Page.EMPTY){if(key==SonyApp.SELECT||key==SonyApp.LSK)pick();return true;}
        if(page==Page.CONFIRM_OPEN||page==Page.CONFIRM_EXIT){if(key==SonyApp.SELECT||key==SonyApp.LSK){if(page==Page.CONFIRM_EXIT){dirty=false;finish();}else{page=Page.PHOTO;pick();}}refresh();return true;}
        if(page==Page.PHOTO){if(key==SonyApp.SELECT||key==SonyApp.LSK){page=Page.MENU;selected=0;}refresh();return true;}
        if(page==Page.MENU){if(key==SonyApp.UP)selected=(selected+OPTIONS.length-1)%OPTIONS.length;else if(key==SonyApp.DOWN)selected=(selected+1)%OPTIONS.length;else if(key==SonyApp.SELECT||key==SonyApp.LSK)option();refresh();return true;}
        if(page==Page.CROP){
            int step=Math.max(1,Math.min(image.getWidth(),image.getHeight())/40);int dx=key==SonyApp.LEFT?-step:key==SonyApp.RIGHT?step:0,dy=key==SonyApp.UP?-step:key==SonyApp.DOWN?step:0;
            dx=Math.max(-crop.left,Math.min(image.getWidth()-crop.right,dx));dy=Math.max(-crop.top,Math.min(image.getHeight()-crop.bottom,dy));crop.offset(dx,dy);
            if(unicode=='1'&&crop.width()>step*2+1&&crop.height()>step*2+1)crop.inset(step,step);
            if(unicode=='3'){crop.inset(-step,-step);if(!crop.intersect(0,0,image.getWidth(),image.getHeight()))crop.set(0,0,image.getWidth(),image.getHeight());}
            if(key==SonyApp.SELECT||key==SonyApp.LSK){Rect chosen=new Rect(crop);edit(input->Bitmap.createBitmap(input,chosen.left,chosen.top,chosen.width(),chosen.height()));}
        }else if(page==Page.RED_EYE){int step=Math.max(1,Math.min(image.getWidth(),image.getHeight())/80);if(key==SonyApp.LEFT)cx-=step;if(key==SonyApp.RIGHT)cx+=step;if(key==SonyApp.UP)cy-=step;if(key==SonyApp.DOWN)cy+=step;cx=Math.max(0,Math.min(image.getWidth()-1,cx));cy=Math.max(0,Math.min(image.getHeight()-1,cy));if(unicode=='1')radius=Math.max(1,radius-2);if(unicode=='3')radius=Math.min(128,radius+2);
            if(key==SonyApp.SELECT||key==SonyApp.LSK){final int x=cx,y=cy,r=radius;edit(input->{Bitmap output=input.copy(Bitmap.Config.ARGB_8888,true);int w=output.getWidth(),h=output.getHeight();int[] data=new int[w*h];output.getPixels(data,0,w,0,0,w,h);ImagingAlgorithms.redEye(data,w,h,x,y,r);output.setPixels(data,0,w,0,0,w,h);return output;});}
        }refresh();return true;
    }
    private void option(){
        switch(selected){
            case 0:case 1:final int angle=selected==0?90:270;edit(input->{Matrix matrix=new Matrix();matrix.setRotate(angle);return Bitmap.createBitmap(input,0,0,input.getWidth(),input.getHeight(),matrix,false);});break;
            case 2:int x=image.getWidth()/10,y=image.getHeight()/10;crop=new Rect(x,y,Math.max(x+1,image.getWidth()-x),Math.max(y+1,image.getHeight()-y));page=Page.CROP;break;
            case 3:adjust(12,1);break;case 4:adjust(-12,1);break;case 5:adjust(0,1.1f);break;case 6:adjust(0,.9f);break;
            case 7:cx=image.getWidth()/2;cy=image.getHeight()/2;radius=Math.max(2,Math.min(64,Math.min(image.getWidth(),image.getHeight())/30));page=Page.RED_EYE;break;
            case 8:if(!undo.isEmpty()){image.recycle();image=undo.removeLast();dirty=true;Bitmap restored=image;busy=true;io.execute(()->{recover(restored);runOnUiThread(()->{busy=false;refresh();});});status="";}else status="Nothing to undo";page=Page.PHOTO;break;
            case 9:saveCopy();break;case 10:if(dirty)page=Page.CONFIRM_OPEN;else pick();break;
        }
    }
    private void leave(){if(dirty)page=Page.CONFIRM_EXIT;else finish();}
    @Override void touch(float x,float y){if(image!=null&&page==Page.RED_EYE&&displayed.contains(x,y)){cx=Math.min(image.getWidth()-1,Math.max(0,(int)((x-displayed.left)*image.getWidth()/displayed.width())));cy=Math.min(image.getHeight()-1,Math.max(0,(int)((y-displayed.top)*image.getHeight()/displayed.height())));}else super.touch(x,y);}
    private void clearBitmaps(){if(image!=null&&!image.isRecycled())image.recycle();image=null;while(!undo.isEmpty())undo.removeFirst().recycle();}
    @Override protected void onSaveInstanceState(Bundle state){super.onSaveInstanceState(state);if(source!=null)state.putString("source",source.toString());if(dirty)state.putString("recovery",recoveryName);}
    @Override protected void onDestroy(){destroyed=true;io.execute(this::clearBitmaps);io.shutdown();if(!isChangingConfigurations()&&!dirty)new File(getCacheDir(),recoveryName).delete();super.onDestroy();}
}
