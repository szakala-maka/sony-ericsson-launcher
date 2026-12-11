package dev.k770.nativeui.media;

import android.content.Context;
import android.media.MediaRecorder;
import android.os.Build;
import android.os.SystemClock;
import java.io.File;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Confined to SonyMediaApp's IO executor; callbacks are posted by the owner. */
final class NativeRecorder {
    private final Context context;
    private MediaRecorder recorder;
    private File output;
    long started;
    NativeRecorder(Context context){this.context=context.getApplicationContext();}
    boolean recording(){return recorder!=null;}
    void start(Runnable onLimit)throws IOException{
        if(recorder!=null)return;
        File directory=new File(context.getFilesDir(),"recordings");
        if(!directory.isDirectory()&&!directory.mkdirs())throw new IOException("Cannot create recording folder");
        output=File.createTempFile("Recording-"+new SimpleDateFormat("yyyyMMdd-HHmmss",Locale.ROOT).format(new Date())+"-",".m4a",directory);
        MediaRecorder value=Build.VERSION.SDK_INT>=31?new MediaRecorder(context):new MediaRecorder();
        try{
            value.setAudioSource(MediaRecorder.AudioSource.MIC);
            value.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            value.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            value.setAudioEncodingBitRate(96000);value.setAudioSamplingRate(44100);
            value.setMaxDuration(60*60*1000);value.setMaxFileSize(100L*1024*1024);
            value.setOutputFile(output.getAbsolutePath());
            value.setOnInfoListener((r,what,extra)->{if(what==MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED||what==MediaRecorder.MEDIA_RECORDER_INFO_MAX_FILESIZE_REACHED)onLimit.run();});
            value.setOnErrorListener((r,what,extra)->onLimit.run());
            value.prepare();value.start();recorder=value;started=SystemClock.elapsedRealtime();
        }catch(IOException|RuntimeException failure){value.release();output.delete();output=null;throw failure;}
    }
    File stop()throws IOException{
        if(recorder==null)return null;
        MediaRecorder value=recorder;recorder=null;File saved=output;output=null;
        try{value.stop();return saved;}catch(RuntimeException tooShort){if(saved!=null)saved.delete();throw new IOException("Recording too short or microphone unavailable",tooShort);}
        finally{value.release();}
    }
    File[] files(){File[] files=new File(context.getFilesDir(),"recordings").listFiles((dir,name)->name.endsWith(".m4a"));
        if(files==null)return new File[0];java.util.Arrays.sort(files,(a,b)->Long.compare(b.lastModified(),a.lastModified()));return files;}
}
