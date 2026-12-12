package dev.k770.nativeui.jme.midp.lcdui.game;
import dev.k770.nativeui.jme.midp.lcdui.*;
public final class Sprite {
    public static final int TRANS_NONE=0,TRANS_MIRROR_ROT180=1,TRANS_MIRROR=2,TRANS_ROT180=3,TRANS_MIRROR_ROT270=4,TRANS_ROT90=5,TRANS_ROT270=6,TRANS_MIRROR_ROT90=7;
    private final Image image; private final int w,h,count; private int frame,x,y,transform;
    public Sprite(Image image,int width,int height){this.image=image;w=width;h=height;count=(image.getWidth()/w)*(image.getHeight()/h);}
    public int getWidth(){return transform>=4?h:w;}
    public int getHeight(){return transform>=4?w:h;}
    public void nextFrame(){frame=(frame+1)%count;}
    public void setFrame(int n){if(n<0||n>=count)throw new IndexOutOfBoundsException();frame=n;}
    public void setPosition(int x,int y){this.x=x;this.y=y;}
    public void setTransform(int t){transform=t;}
    public void paint(Graphics g){int cols=image.getWidth()/w;g.drawRegion(image,(frame%cols)*w,(frame/cols)*h,w,h,transform,x,y,Graphics.TOP|Graphics.LEFT);}
}
