package dev.k770.nativeui.videodj;

import android.content.Context;
import android.graphics.*;
import android.media.*;
import android.app.Instrumentation;
import android.os.Bundle;
import java.io.*;
import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.util.*;

/** Standalone instrumentation using a unique private project directory. */
@SuppressWarnings("deprecation")
public final class VideoDjDeviceTest extends Instrumentation {
    @Override public void onCreate(Bundle args){super.onCreate(args);start();}
    @Override public void onStart(){
        Bundle result=new Bundle();
        try{
            testSilentTimelineExportColdReopenTranscodeAndFailureCleanup();
            result.putString("stream","PASS VideoDJ export, transcode and cleanup");
            finish(-1,result);
        }catch(Throwable failure){
            result.putString("stream",android.util.Log.getStackTraceString(failure));
            finish(0,result);
        }
    }
    private static void assertTrue(String message,boolean ok){if(!ok)throw new AssertionError(message);}
    private static void assertTrue(boolean ok){assertTrue("Expected true",ok);}
    private static void assertFalse(String message,boolean value){assertTrue(message,!value);}
    private static void assertFalse(boolean value){assertTrue(!value);}
    private static void assertNotNull(Object value){assertTrue("Missing result",value!=null);}
    private static void assertEquals(Object expected,Object actual){assertTrue("Expected "+expected+", got "+actual,Objects.equals(expected,actual));}
    private static void assertEquals(String message,int expected,int actual){assertTrue(message+" expected "+expected+", got "+actual,expected==actual);}
    public void testSilentTimelineExportColdReopenTranscodeAndFailureCleanup()throws Exception{
        Context context=getTargetContext();
        String identity=UUID.randomUUID().toString().replace("-","");
        VideoDjStore store=new VideoDjStore(context,"videodj-test-"+identity);
        try{
            Typeface font=new Typeface.Builder(context.getAssets(),"sony/fs/tpa/preset/system/fonts/Sans-Serif_Europe_Bd.ttf").build();assertNotNull(font);
            String pictureToken=identity+".pic";File picture=new File(store.media,pictureToken);
            Bitmap blue=Bitmap.createBitmap(176,144,Bitmap.Config.ARGB_8888);blue.eraseColor(0xff0000ff);
            try(FileOutputStream out=new FileOutputStream(picture)){assertTrue(blue.compress(Bitmap.CompressFormat.PNG,100,out));}finally{blue.recycle();}
            VideoDjTimeline source=new VideoDjTimeline(Arrays.asList(VideoDjTimeline.Clip.text("0"),VideoDjTimeline.Clip.picture(pictureToken),VideoDjTimeline.Clip.text("00").duration(5).colours(0xff00ff00,0xffff0000,VideoDjTimeline.Background.COLOUR,"")));
            store.recover(source);assertTrue(Arrays.equals(VideoDjProjectCodec.encode(source),VideoDjProjectCodec.encode(new VideoDjStore(context,"videodj-test-"+identity).recovery())));
            File output=store.output("three-items");List<Integer> progress=new ArrayList<>();VideoDjEncoder.export(source,store,font,output,new VideoDjEncoder.Job(),progress::add);
            assertTrue(output.isFile());assertEquals(Integer.valueOf(100),progress.get(progress.size()-1));
            int previous=-1;for(int current:progress){assertTrue(current>=previous&&current<=100);previous=current;}
            verifySamples(output,source.frames(),source.durationUs());
            MediaMetadataRetriever reader=new MediaMetadataRetriever();try{
                reader.setDataSource(output.getAbsolutePath());assertEquals("13000",reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION));
                Bitmap first=reader.getFrameAtTime(500000,MediaMetadataRetriever.OPTION_CLOSEST);assertNotNull(first);assertTrue("first black text frame",dominant(first,0)>first.getWidth()*first.getHeight()*8/10);first.recycle();
                Bitmap middle=reader.getFrameAtTime(4500000,MediaMetadataRetriever.OPTION_CLOSEST);assertNotNull(middle);assertTrue("second blue picture frame",dominant(middle,3)>middle.getWidth()*middle.getHeight()*9/10);middle.recycle();
                Bitmap last=reader.getFrameAtTime(8500000,MediaMetadataRetriever.OPTION_CLOSEST);assertNotNull(last);assertTrue("third red text background",dominant(last,1)>last.getWidth()*last.getHeight()*8/10);assertTrue("green text retained",dominant(last,2)>5);last.recycle();
            }finally{reader.release();}
            byte[] savedHash=hash(output);boolean collision=false;try{VideoDjEncoder.export(source,store,font,output,new VideoDjEncoder.Job(),ignored->{});}catch(IOException expected){collision=expected.getMessage().contains("Name already exists");}assertTrue("reject original-style name collision",collision);assertTrue("collision never changes saved bytes",Arrays.equals(savedHash,hash(output)));
            File cancelled=store.output("cancelled");VideoDjEncoder.Job cancellation=new VideoDjEncoder.Job();boolean stopped=false;try{VideoDjEncoder.export(source,store,font,cancelled,cancellation,value->{if(value>=5)cancellation.cancel();});}catch(IOException expected){stopped=expected.getMessage().contains("Cancelled");}assertTrue("in-flight cancellation",stopped);noPartial(cancelled);
            File failed=store.output("missing-source");VideoDjTimeline missing=new VideoDjTimeline(Collections.singletonList(VideoDjTimeline.Clip.picture("00000000000000000000000000000000.pic")));boolean rejected=false;try{VideoDjEncoder.export(missing,store,font,failed,new VideoDjEncoder.Job(),ignored->{});}catch(IOException expected){rejected=true;}assertTrue("missing media rejected",rejected);noPartial(failed);
            String imported=UUID.randomUUID().toString().replace("-","")+".vid";File importedFile=new File(store.media,imported);copy(output,importedFile);
            VideoDjTimeline transcode=new VideoDjTimeline(Arrays.asList(VideoDjTimeline.Clip.video(imported,13000000),VideoDjTimeline.Clip.text("after video").duration(2)));
            File transcoded=store.output("video-and-text");VideoDjEncoder.export(transcode,store,font,transcoded,new VideoDjEncoder.Job(),ignored->{});verifySamples(transcoded,225,15000000);
            MediaMetadataRetriever cold=new MediaMetadataRetriever();try{cold.setDataSource(transcoded.getAbsolutePath());Bitmap after=cold.getFrameAtTime(13500000,MediaMetadataRetriever.OPTION_CLOSEST);assertNotNull(after);assertTrue("text following transcoded video",dominant(after,0)>after.getWidth()*after.getHeight()*7/10);after.recycle();}finally{cold.release();}
            File[] files=store.outputs.listFiles();assertNotNull(files);for(File file:files)assertFalse("no partial output residue",file.getName().endsWith(".pending")||file.getName().endsWith(".reserve"));
        }finally{removeOwned(store.root,context.getFilesDir());}
    }
    private static void noPartial(File output){assertFalse(output.exists());assertFalse(new File(output.getPath()+".pending").exists());assertFalse(new File(output.getPath()+".reserve").exists());}
    private static void verifySamples(File file,int frames,long duration)throws IOException{
        VideoDjEncoder.verify(file,duration);MediaExtractor e=new MediaExtractor();try{e.setDataSource(file.getAbsolutePath());assertEquals(1,e.getTrackCount());e.selectTrack(0);int count=0;long previous=-1;ByteBuffer sample=ByteBuffer.allocate(1024*1024);while(e.getSampleTime()>=0){long current=e.getSampleTime();assertTrue("strict PTS",current>previous);assertTrue("sample before end",current<duration);assertTrue(e.readSampleData(sample,0)>0);previous=current;count++;e.advance();}assertEquals("all frames encoded",frames,count);}finally{e.release();}
    }
    private static int dominant(Bitmap bitmap,int colour){int count=0;for(int y=0;y<bitmap.getHeight();y++)for(int x=0;x<bitmap.getWidth();x++){int c=bitmap.getPixel(x,y),r=c>>16&255,g=c>>8&255,b=c&255;if(colour==0&&r<60&&g<60&&b<60||colour==1&&r>150&&g<100&&b<100||colour==2&&g>100&&g>r*3/2&&g>b*3/2||colour==3&&b>150&&r<80&&g<80)count++;}return count;}
    private static byte[] hash(File file)throws Exception{MessageDigest sha=MessageDigest.getInstance("SHA-256");try(InputStream in=new FileInputStream(file)){byte[] b=new byte[32768];int n;while((n=in.read(b))!=-1)sha.update(b,0,n);}return sha.digest();}
    private static void copy(File from,File to)throws IOException{try(InputStream in=new FileInputStream(from);OutputStream out=new FileOutputStream(to)){byte[] b=new byte[32768];int n;while((n=in.read(b))!=-1)out.write(b,0,n);}}
    private static void removeOwned(File file,File parent)throws IOException{
        String base=parent.getCanonicalPath()+File.separator,target=file.getCanonicalPath();if(!target.startsWith(base)||!new File(base).equals(file.getParentFile())&&!target.contains(File.separator+"videodj-test-"))throw new IOException("Refuse cleanup outside owned test directory");
        if(file.isDirectory()){File[] children=file.listFiles();if(children!=null)for(File child:children)removeOwned(child,parent);}if(!file.delete()&&file.exists())throw new IOException("Cannot clean owned VideoDJ test file");
    }
}
