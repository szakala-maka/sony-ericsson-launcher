package dev.k770.nativeui.videodj;

import android.graphics.*;
import android.media.*;
import java.io.*;
import java.nio.ByteBuffer;
import java.util.concurrent.atomic.AtomicBoolean;

/** Real bounded silent AVC/MP4 encoder, no playback/recording and no source mutation. */
public final class VideoDjEncoder {
    private VideoDjEncoder(){}
    public interface Progress {void update(int percent);}
    public static final class Job implements VideoDjStore.Cancellation {
        private final AtomicBoolean cancelled=new AtomicBoolean();
        public void cancel(){cancelled.set(true);}
        @Override public void check()throws IOException{if(cancelled.get()||Thread.currentThread().isInterrupted())throw new IOException("Cancelled");}
    }
    public static void export(VideoDjTimeline timeline,VideoDjStore store,Typeface font,File destination,Job job,Progress progress)throws IOException{
        if(timeline.size()==0)throw new IOException("Add a picture, video clip or text first");
        if(!destination.getCanonicalFile().getParentFile().equals(store.outputs.getCanonicalFile()))throw new IOException("Invalid output location");
        // An exclusive reservation prevents races between Save jobs; existing files are never replaced.
        File reservation=new File(destination.getPath()+".reserve");
        if(destination.exists()||!reservation.createNewFile())throw new IOException("Name already exists");
        File partial=new File(destination.getPath()+".pending");MediaCodec encoder=null;MediaMuxer muxer=null;boolean success=false,started=false,codecStarted=false,ownsPartial=false;
        try{
            if(destination.exists()||!partial.createNewFile())throw new IOException("Name already exists");ownsPartial=true;job.check();
            MediaCodecInfo selected=null;int colour=0;
            for(MediaCodecInfo info:new MediaCodecList(MediaCodecList.REGULAR_CODECS).getCodecInfos()){
                if(!info.isEncoder())continue;
                for(String type:info.getSupportedTypes())if(type.equalsIgnoreCase(MediaFormat.MIMETYPE_VIDEO_AVC)){
                    MediaCodecInfo.CodecCapabilities caps=info.getCapabilitiesForType(type);
                    if(!caps.getVideoCapabilities().areSizeAndRateSupported(176,144,15))continue;
                    for(int candidate:new int[]{MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Planar,MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420SemiPlanar,MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible}){
                        for(int advertised:caps.colorFormats)if(advertised==candidate){selected=info;colour=candidate;break;}
                        if(selected!=null)break;
                    }
                }if(selected!=null)break;
            }
            if(selected==null)throw new IOException("This device has no compatible AVC video encoder");
            MediaFormat format=MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC,176,144);
            format.setInteger(MediaFormat.KEY_COLOR_FORMAT,colour);format.setInteger(MediaFormat.KEY_BIT_RATE,384000);format.setInteger(MediaFormat.KEY_FRAME_RATE,15);format.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL,1);
            format.setInteger(MediaFormat.KEY_PROFILE,MediaCodecInfo.CodecProfileLevel.AVCProfileBaseline);
            encoder=MediaCodec.createByCodecName(selected.getName());encoder.configure(format,null,null,MediaCodec.CONFIGURE_FLAG_ENCODE);encoder.start();codecStarted=true;
            muxer=new MediaMuxer(partial.getAbsolutePath(),MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            int[] argb=new int[176*144];byte[] yuv=new byte[176*144*3/2];int submitted=0,track=-1,framesWritten=0;boolean eosQueued=false,eosSeen=false;long lastPts=-1,deadline=System.nanoTime()+30_000_000_000L,overall=System.nanoTime()+600_000_000_000L;
            MediaCodec.BufferInfo bufferInfo=new MediaCodec.BufferInfo();
            try(VideoDjRenderer renderer=new VideoDjRenderer(store,font)){
                while(!eosSeen){
                    job.check();if(System.nanoTime()>deadline||System.nanoTime()>overall)throw new IOException("Video encoder timed out");boolean advanced=false;
                    if(!eosQueued){int slot=encoder.dequeueInputBuffer(10000);if(slot>=0){
                        if(submitted==timeline.frames()){encoder.queueInputBuffer(slot,0,0,timeline.durationUs(),MediaCodec.BUFFER_FLAG_END_OF_STREAM);eosQueued=true;}
                        else{
                            Bitmap frame=renderer.frame(timeline,submitted);frame.getPixels(argb,0,176,0,0,176,144);VideoDjYuv.planar(argb,176,144,yuv);
                            Image image=encoder.getInputImage(slot);
                            if(image!=null){fillImage(image,yuv);}
                            else{
                                ByteBuffer input=encoder.getInputBuffer(slot);if(input==null||input.capacity()<yuv.length)throw new IOException("Unsupported encoder input layout");input.clear();
                                if(colour==MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Planar)input.put(yuv);
                                else if(colour==MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420SemiPlanar){int area=176*144;input.put(yuv,0,area);for(int p=0;p<area/4;p++){input.put(yuv[area+p]);input.put(yuv[area+area/4+p]);}}
                                else throw new IOException("Encoder exposes no writable YUV420 image");
                            }
                            encoder.queueInputBuffer(slot,0,yuv.length,VideoDjTimeline.timestampUs(submitted),0);submitted++;
                        }advanced=true;
                    }}
                    int slot=encoder.dequeueOutputBuffer(bufferInfo,10000);
                    if(slot==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED){if(started)throw new IOException("Encoder changed format twice");track=muxer.addTrack(encoder.getOutputFormat());muxer.start();started=true;advanced=true;}
                    else if(slot>=0){
                        try{
                            if((bufferInfo.flags&MediaCodec.BUFFER_FLAG_CODEC_CONFIG)==0&&bufferInfo.size>0){
                                if(!started||bufferInfo.presentationTimeUs<=lastPts)throw new IOException("Encoder returned invalid sample timing");
                                ByteBuffer output=encoder.getOutputBuffer(slot);if(output==null)throw new IOException("Missing encoded output");output.position(bufferInfo.offset);output.limit(bufferInfo.offset+bufferInfo.size);muxer.writeSampleData(track,output,bufferInfo);lastPts=bufferInfo.presentationTimeUs;framesWritten++;
                                progress.update(Math.min(99,framesWritten*100/timeline.frames()));
                            }
                            eosSeen=(bufferInfo.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0;
                        }finally{encoder.releaseOutputBuffer(slot,false);}advanced=true;
                    }
                    if(advanced)deadline=System.nanoTime()+30_000_000_000L;
                }
            }
            if(framesWritten!=timeline.frames()||!started)throw new IOException("Video encoder returned an incomplete timeline");
            // Explicit EOS timestamp makes the final sample duration equal to the rational frame duration.
            MediaCodec.BufferInfo end=new MediaCodec.BufferInfo();end.set(0,0,timeline.durationUs(),MediaCodec.BUFFER_FLAG_END_OF_STREAM);muxer.writeSampleData(track,ByteBuffer.allocate(0),end);
            muxer.stop();started=false;muxer.release();muxer=null;encoder.stop();codecStarted=false;encoder.release();encoder=null;
            job.check();verify(partial,timeline.durationUs());job.check();
            if(destination.exists()||!partial.renameTo(destination))throw new IOException("Could not publish video without replacing an existing file");success=true;progress.update(100);
        }catch(RuntimeException ex){throw new IOException("Video export failed: "+ex.getMessage(),ex);}
        finally{
            if(encoder!=null){if(codecStarted)try{encoder.stop();}catch(Exception ignored){}try{encoder.release();}catch(Exception ignored){}}
            if(muxer!=null){if(started)try{muxer.stop();}catch(Exception ignored){}try{muxer.release();}catch(Exception ignored){}}
            if(!success&&ownsPartial)partial.delete();reservation.delete();
        }
    }
    private static void fillImage(Image image,byte[] yuv)throws IOException{
        if(image.getWidth()!=176||image.getHeight()!=144||image.getFormat()!=ImageFormat.YUV_420_888||image.getPlanes().length!=3)throw new IOException("Unsupported encoder image layout");
        Image.Plane[] planes=image.getPlanes();int[] starts={0,176*144,176*144*5/4};
        for(int p=0;p<3;p++){int w=p==0?176:88,h=p==0?144:72;ByteBuffer plane=planes[p].getBuffer();int origin=plane.position();for(int y=0;y<h;y++)for(int x=0;x<w;x++){int pos=origin+y*planes[p].getRowStride()+x*planes[p].getPixelStride();if(pos>=plane.limit())throw new IOException("Encoder image plane is truncated");plane.put(pos,yuv[starts[p]+y*w+x]);}}
    }
    /** Reopen before declaring Save complete; reject missing video, audio tracks or wrong duration. */
    public static void verify(File file,long durationUs)throws IOException{
        MediaExtractor extractor=new MediaExtractor();try{
            extractor.setDataSource(file.getAbsolutePath());if(extractor.getTrackCount()!=1)throw new IOException("Export must contain exactly one silent video track");MediaFormat f=extractor.getTrackFormat(0);
            if(!MediaFormat.MIMETYPE_VIDEO_AVC.equals(f.getString(MediaFormat.KEY_MIME))||f.getInteger(MediaFormat.KEY_WIDTH)!=176||f.getInteger(MediaFormat.KEY_HEIGHT)!=144||!f.containsKey(MediaFormat.KEY_DURATION)||Math.abs(f.getLong(MediaFormat.KEY_DURATION)-durationUs)>100000)throw new IOException("Export metadata does not match the timeline");
            extractor.selectTrack(0);if(extractor.getSampleTime()<0)throw new IOException("Export has no encoded frames");
        }catch(RuntimeException ex){throw new IOException("Export cannot be reopened",ex);}finally{extractor.release();}
    }
}
