package android.media;

import android.graphics.Bitmap;

public final class MediaMetadataRetriever {
    public static String mime = "video/mp4", duration = "1400";
    public static Bitmap frame;
    public static int active;

    public MediaMetadataRetriever() { active++; }
    public void setDataSource(String path) {
        MediaRecorder recorder = MediaRecorder.last;
        if (!recorder.released || !recorder.file.getAbsolutePath().equals(path))
            throw new AssertionError("Validate only the finalized file");
    }
    public String extractMetadata(int key) {
        if (key == 12) return mime;
        if (key == 9) return duration;
        throw new AssertionError("Unexpected key " + key);
    }
    public Bitmap getFrameAtTime(long time, int option) { return frame; }
    public void release() { active--; }
}
