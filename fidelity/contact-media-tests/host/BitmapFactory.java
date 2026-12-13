package android.graphics;
public final class BitmapFactory {
    public static final class Options {
        public boolean inJustDecodeBounds;
        public int outWidth,outHeight,inSampleSize;
    }
    public static int probes,decodes;
    // A synthetic four-byte header lets tests request arbitrary dimensions without allocating pixels.
    public static Bitmap decodeByteArray(byte[] data,int offset,int size,Options options){
        assert offset==0;
        if(options.inJustDecodeBounds){
            probes++;
            if(size>=4){
                options.outWidth=((data[0]&255)<<8)|(data[1]&255);
                options.outHeight=((data[2]&255)<<8)|(data[3]&255);
            }
            return null;
        }
        decodes++;
        int n=options.inSampleSize;
        assert n>0&&(n&(n-1))==0;
        assert Math.max(options.outWidth,options.outHeight)/n<108;
        return new Bitmap(Math.max(1,options.outWidth/n),Math.max(1,options.outHeight/n));
    }
}
