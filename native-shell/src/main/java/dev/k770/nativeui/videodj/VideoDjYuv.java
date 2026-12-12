package dev.k770.nativeui.videodj;

/** BT.601 limited-range conversion; deterministic 2x2 chroma averaging, opaque ARGB input. */
public final class VideoDjYuv {
    private VideoDjYuv(){}
    private static int clamp(int v){return Math.max(0,Math.min(255,v));}
    public static void planar(int[] argb,int width,int height,byte[] yuv){
        if(width<2||height<2||(width&1)!=0||(height&1)!=0||argb.length!=width*height||yuv.length!=width*height*3/2)throw new IllegalArgumentException("Invalid YUV420 bounds");
        int area=width*height;
        for(int p=0;p<area;p++){int c=argb[p],r=c>>16&255,g=c>>8&255,b=c&255;yuv[p]=(byte)clamp(((66*r+129*g+25*b+128)>>8)+16);}
        for(int y=0;y<height;y+=2)for(int x=0;x<width;x+=2){
            int r=0,g=0,b=0;for(int yy=0;yy<2;yy++)for(int xx=0;xx<2;xx++){int c=argb[(y+yy)*width+x+xx];r+=c>>16&255;g+=c>>8&255;b+=c&255;}
            r=(r+2)/4;g=(g+2)/4;b=(b+2)/4;int pos=(y/2)*(width/2)+x/2;
            yuv[area+pos]=(byte)clamp(((-38*r-74*g+112*b+128)>>8)+128);
            yuv[area+area/4+pos]=(byte)clamp(((112*r-94*g-18*b+128)>>8)+128);
        }
    }
}
