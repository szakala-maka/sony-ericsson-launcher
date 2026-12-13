package dev.k770.nativeui.messages;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.media.AudioFormat;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.net.Uri;
import android.os.SystemClock;
import java.io.DataInputStream;
import java.io.InputStream;
import java.nio.ByteOrder;
import java.nio.ShortBuffer;
import java.util.Arrays;

/** Call from the instrumentation thread with the target context. Decode to memory only. */
public final class MessageToneDecode {
    private MessageToneDecode() {}

    public static void verify(Context context,StringBuilder log) throws Exception {
        // Original 3GP file sizes and audio track durations (ffprobe, rounded to ms).
        verifyTone(context,log,"messageclick",3044,107);
        verifyTone(context,log,"messagealert1",6084,836);
        verifyTone(context,log,"messagealert2",5236,697);
        verifyTone(context,log,"messagealert3",11187,1672);
        verifyTone(context,log,"messagealert4",14583,2229);
        verifyTone(context,log,"messagealert5",15713,2415);
        verifyTone(context,log,"messagealert6",9816,1440);
        verifyTone(context,log,"alarm_drops_message",10434,1579);
    }

    private static byte[] read(InputStream stream,int size) throws Exception {
        if(stream==null)throw new AssertionError("Missing tone stream");
        try(DataInputStream input=new DataInputStream(stream)){
            byte[] data=new byte[size];
            input.readFully(data);
            if(input.read()!=-1)throw new AssertionError("Trailing bytes after "+size);
            return data;
        }
    }

    private static void verifyTone(Context context,StringBuilder log,String name,int size,int expectedMs)
            throws Exception {
        Uri uri=Uri.parse("android.resource://dev.k770.launcher/raw/"+name);
        log.append("Tone ").append(uri).append('\n');
        byte[] resource=read(context.getContentResolver().openInputStream(uri),size);
        if(!"alarm_drops_message".equals(name)&&!Arrays.equals(resource,read(context.getAssets().open("sony/sounds/"+name+".3gp"),size)))
            throw new AssertionError("Resource differs from asset "+name);

        MediaExtractor source=new MediaExtractor();
        try(AssetFileDescriptor fd=context.getContentResolver().openAssetFileDescriptor(uri,"r")){
            if(fd==null||fd.getLength()!=size)throw new AssertionError("Invalid descriptor "+name);
            source.setDataSource(fd.getFileDescriptor(),fd.getStartOffset(),fd.getLength());
            // The click also carries non-audio tracks.
            for(int i=0;i<source.getTrackCount();i++){
                MediaFormat format=source.getTrackFormat(i);
                if(!MediaFormat.MIMETYPE_AUDIO_AAC.equals(format.getString(MediaFormat.KEY_MIME)))continue;
                long durationUs=format.getLong(MediaFormat.KEY_DURATION);
                if(Math.abs(durationUs-expectedMs*1000L)>5000)
                    throw new AssertionError(name+" expected "+expectedMs+" ms, got "+durationUs+" us");
                source.selectTrack(i);
                log.append("  resource ").append(size).append(" bytes, AAC ").append(durationUs).append(" us\n");
                decode(source,format,expectedMs,log);
                return;
            }
            throw new AssertionError("Missing AAC track "+name);
        }finally{source.release();}
    }

    private static void decode(MediaExtractor source,MediaFormat format,int expectedMs,StringBuilder log)
            throws Exception {
        MediaCodec decoder=MediaCodec.createDecoderByType(MediaFormat.MIMETYPE_AUDIO_AAC);
        try{
            decoder.configure(format,null,null,0);
            decoder.start();
            MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();
            boolean inputDone=false,outputDone=false;
            long pcmUs=0,nonzero=0;
            long deadline=SystemClock.elapsedRealtime()+5000;
            while(!outputDone&&SystemClock.elapsedRealtime()<deadline){
                int input=inputDone?-1:decoder.dequeueInputBuffer(10000);
                if(input>=0){
                    int bytes=source.readSampleData(decoder.getInputBuffer(input),0);
                    inputDone=bytes<0;
                    decoder.queueInputBuffer(input,0,Math.max(0,bytes),inputDone?0:source.getSampleTime(),
                            inputDone?MediaCodec.BUFFER_FLAG_END_OF_STREAM:0);
                    if(!inputDone)source.advance();
                }
                int output=decoder.dequeueOutputBuffer(info,10000);
                if(output<0)continue;
                try{
                    outputDone=(info.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0;
                    if(info.size==0||(info.flags&MediaCodec.BUFFER_FLAG_CODEC_CONFIG)!=0)continue;
                    // HE-AAC can change rate and channel count from the extractor's values.
                    MediaFormat pcm=decoder.getOutputFormat(output);
                    int rate=pcm.getInteger(MediaFormat.KEY_SAMPLE_RATE);
                    int channels=pcm.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
                    if(!MediaFormat.MIMETYPE_AUDIO_RAW.equals(pcm.getString(MediaFormat.KEY_MIME))
                            ||(pcm.containsKey(MediaFormat.KEY_PCM_ENCODING)
                            &&pcm.getInteger(MediaFormat.KEY_PCM_ENCODING)!=AudioFormat.ENCODING_PCM_16BIT)
                            ||rate<=0||channels<=0||info.size%(2*channels)!=0)
                        throw new AssertionError("Unexpected PCM format "+pcm+" bytes="+info.size);
                    // getOutputBuffer returns the valid range already positioned and limited.
                    ShortBuffer samples=decoder.getOutputBuffer(output).order(ByteOrder.nativeOrder()).asShortBuffer();
                    pcmUs+=samples.remaining()/channels*1000000L/rate;
                    while(samples.hasRemaining())if(samples.get()!=0)nonzero++;
                }finally{decoder.releaseOutputBuffer(output,false);}
            }
            log.append("  PCM ").append(pcmUs).append(" us, nonzero samples=").append(nonzero)
                    .append(", EOS=").append(outputDone).append('\n');
            if(!outputDone)throw new AssertionError("AAC decode timeout");
            if(nonzero==0)throw new AssertionError("Empty or silent PCM");
            // Allow AAC priming and end padding, with a tighter bound for the short LC click.
            long toleranceUs=expectedMs<200?50000:200000;
            if(Math.abs(pcmUs-expectedMs*1000L)>toleranceUs)
                throw new AssertionError("Decoded duration outside tolerance for "+expectedMs+" ms");
        }finally{decoder.release();}
    }
}
