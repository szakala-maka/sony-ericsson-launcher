package dev.k770.nativeui.imaging;

import android.content.Context;
import android.content.ContextWrapper;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.opengl.EGLConfig;
import android.opengl.EGLContext;
import android.opengl.EGLDisplay;
import android.opengl.EGLExt;
import android.opengl.EGLSurface;
import android.view.Surface;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.concurrent.atomic.AtomicBoolean;

import static android.opengl.EGL14.*;
import static android.opengl.GLES20.*;

/** Exercises the recorder on the instrumentation thread with only synthetic input. */
final class MovieEncoderChecks {
    private static final int WIDTH=320, HEIGHT=240, ROTATION=90;
    private static final Uri RECEIPT=Uri.parse("test://private/movie");
    private final AtomicBoolean limit=new AtomicBoolean();
    private File published;
    private String result;

    static String run(Context context) throws Exception {
        File cache=Files.createTempDirectory(context.getCacheDir().toPath(),"movie-check-").toFile();
        try {
            return new MovieEncoderChecks().check(new ContextWrapper(context) {
                @Override public File getCacheDir() { return cache; }
            });
        } finally {
            // Even a failed cleanup assertion should leave no test footage behind.
            File[] leftovers=cache.listFiles();
            if(leftovers!=null)for(File file:leftovers)file.delete();
            cache.delete();
        }
    }

    private String check(Context context) throws Exception {
        CameraMovie.Publisher publisher=this::inspect;
        CameraMovie movie=new CameraMovie(context,publisher);
        try {
            Surface input=movie.prepare(WIDTH,HEIGHT,ROTATION,false,()->limit.set(true));
            require(input.isValid(),"invalid recorder input");
            movie.start();
            draw(input,32);
            require(RECEIPT.equals(movie.finish()),"publisher result lost");
            require(published!=null && context.getCacheDir().equals(published.getParentFile()),
                    "expected one private publication");
            require(!published.exists(),"finish left a temporary movie");
            checkCache(context,0);
            require(!input.isValid(),"finish retained the input surface");
        } finally {
            movie.discard();
        }

        CameraMovie cancelled=new CameraMovie(context,publisher);
        Surface input;
        try {
            input=cancelled.prepare(WIDTH,HEIGHT,ROTATION,false,()->limit.set(true));
            cancelled.start();
            draw(input,12);
            checkCache(context,1);
        } finally {
            cancelled.discard();
        }
        require(!input.isValid(),"discard retained the input surface");
        checkCache(context,0);
        require(!limit.get(),"unexpected recorder error or limit");
        return result+", discard clean";
    }

    private static void checkCache(Context context,int expected) {
        String[] files=context.getCacheDir().list();
        require(files!=null && files.length==expected,"expected "+expected+" temporary movies");
    }

    // CameraMovie deletes its file immediately after this callback returns.
    private Uri inspect(File file) throws IOException {
        require(published==null,"unexpected second publication");
        published=file;
        long bytes=file.length();
        require(bytes>1024,"short movie: "+bytes+" bytes");
        MediaExtractor tracks=new MediaExtractor();
        int samples=0;
        try {
            tracks.setDataSource(file.getAbsolutePath());
            require(tracks.getTrackCount()==1,"expected only one video track");
            MediaFormat video=tracks.getTrackFormat(0);
            require(MediaFormat.MIMETYPE_VIDEO_AVC.equals(video.getString(MediaFormat.KEY_MIME))
                    && video.getInteger(MediaFormat.KEY_WIDTH)==WIDTH
                    && video.getInteger(MediaFormat.KEY_HEIGHT)==HEIGHT,"unexpected track: "+video);
            tracks.selectTrack(0);
            while(tracks.getSampleTime()>=0) {
                samples++;
                if(!tracks.advance())break;
            }
            require(samples>=4,"too few video samples: "+samples);
        } finally {
            tracks.release();
        }
        MediaMetadataRetriever reader=new MediaMetadataRetriever();
        try {
            reader.setDataSource(file.getAbsolutePath());
            String mime=reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE);
            String angle=reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION);
            require("video/mp4".equals(mime),"unexpected container: "+mime);
            require(Integer.toString(ROTATION).equals(angle),"unexpected rotation: "+angle);
            long ms=Long.parseLong(reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION));
            require(ms>=500 && ms<30000,"unexpected duration: "+ms+" ms");
            checkFrame(reader,0,true);
            checkFrame(reader,ms*1000*9/10,false);
            result="silent MP4/AVC "+WIDTH+"x"+HEIGHT+", "+angle+" degrees, "+bytes+" bytes, "
                    +ms+" ms, "+samples+" samples, distinct decoded frames";
        } finally {
            reader.release();
        }
        return RECEIPT;
    }

    private static void checkFrame(MediaMetadataRetriever reader,long timeUs,boolean whiteCenter) {
        Bitmap frame=reader.getFrameAtTime(timeUs,MediaMetadataRetriever.OPTION_CLOSEST);
        require(frame!=null,"failed to decode at "+timeUs+" us");
        try {
            int w=frame.getWidth(),h=frame.getHeight();
            int center=Color.green(frame.getPixel(w/2,h/2));
            int corner=Color.green(frame.getPixel(w/8,h/8));
            require((whiteCenter?center-corner:corner-center)>128,
                    "wrong pattern at "+timeUs+" us: center="+center+", corner="+corner);
        } finally {
            frame.recycle();
        }
    }

    // A centered rectangle survives rotation. Reverse its contrast halfway through.
    private static void draw(Surface input,int frames) throws InterruptedException {
        EGLDisplay display=eglGetDisplay(EGL_DEFAULT_DISPLAY);
        egl(eglInitialize(display,null,0,null,0),"initialize");
        EGLContext context=EGL_NO_CONTEXT;
        EGLSurface window=EGL_NO_SURFACE;
        try {
            int[] attributes={EGL_RENDERABLE_TYPE,EGL_OPENGL_ES2_BIT,EGL_SURFACE_TYPE,EGL_WINDOW_BIT,
                    EGL_RED_SIZE,8,EGL_GREEN_SIZE,8,EGL_BLUE_SIZE,8,EGLExt.EGL_RECORDABLE_ANDROID,1,EGL_NONE};
            EGLConfig[] config=new EGLConfig[1];
            int[] count=new int[1];
            egl(eglChooseConfig(display,attributes,0,config,0,1,count,0) && count[0]>0,"recordable config");
            context=eglCreateContext(display,config[0],EGL_NO_CONTEXT,
                    new int[]{EGL_CONTEXT_CLIENT_VERSION,2,EGL_NONE},0);
            egl(!EGL_NO_CONTEXT.equals(context),"create context");
            window=eglCreateWindowSurface(display,config[0],input,new int[]{EGL_NONE},0);
            egl(!EGL_NO_SURFACE.equals(window),"create recorder window");
            egl(eglMakeCurrent(display,window,window,context),"make current");
            for(int i=0;i<frames;i++) {
                float bg=i<frames/2?0f:1f;
                glDisable(GL_SCISSOR_TEST);
                glClearColor(bg,bg,bg,1);
                glClear(GL_COLOR_BUFFER_BIT);
                glEnable(GL_SCISSOR_TEST);
                glScissor(WIDTH/4,HEIGHT/4,WIDTH/2,HEIGHT/2);
                glClearColor(1-bg,1-bg,1-bg,1);
                glClear(GL_COLOR_BUFFER_BIT);
                egl(EGLExt.eglPresentationTimeANDROID(display,window,System.nanoTime()),"timestamp");
                egl(eglSwapBuffers(display,window),"submit frame");
                Thread.sleep(50);
            }
        } finally {
            eglMakeCurrent(display,EGL_NO_SURFACE,EGL_NO_SURFACE,EGL_NO_CONTEXT);
            if(!EGL_NO_SURFACE.equals(window))eglDestroySurface(display,window);
            if(!EGL_NO_CONTEXT.equals(context))eglDestroyContext(display,context);
            eglTerminate(display);
        }
    }

    private static void egl(boolean success,String operation) {
        if(!success)throw new AssertionError("EGL "+operation+" failed: 0x"+Integer.toHexString(eglGetError()));
    }

    private static void require(boolean ok,String message) {
        if(!ok)throw new AssertionError(message);
    }
}
