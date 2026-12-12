package dev.k770.nativeui.jme.midp.lcdui;
import android.graphics.*;
/** MIDP pixel anchors, inclusive outlines, transforms and unclipped mutable buffers. */
public final class Graphics {
    public static final int HCENTER=1,VCENTER=2,LEFT=4,RIGHT=8,TOP=16,BOTTOM=32,BASELINE=64;
    public static final int SOLID=0,DOTTED=1;
    final android.graphics.Canvas canvas;
    final Paint paint=new Paint();
    private Font font=Font.getDefaultFont();
    private int tx,ty,clipX,clipY,clipW,clipH;
    public Graphics(Bitmap bitmap){canvas=new android.graphics.Canvas(bitmap);clipW=bitmap.getWidth();clipH=bitmap.getHeight();canvas.save();setColor(0);}
    public void setColor(int rgb){paint.setColor(0xff000000|(rgb&0xffffff));}
    public void setColor(int r,int g,int b){setColor((r<<16)|(g<<8)|b);}
    public void setARGBColor(int argb){paint.setColor(argb);}
    public int getColor(){return paint.getColor()&0xffffff;}
    public void setGrayScale(int v){setColor(v,v,v);}
    public void setFont(Font f){font=f==null?Font.getDefaultFont():f;}
    public Font getFont(){return font;}
    public int getClipX(){return clipX-tx;} public int getClipY(){return clipY-ty;}
    public int getClipWidth(){return clipW;} public int getClipHeight(){return clipH;}
    public int getTranslateX(){return tx;}public int getTranslateY(){return ty;}
    public void translate(int x,int y){tx+=x;ty+=y;}
    public void setClip(int x,int y,int w,int h){clipX=x+tx;clipY=y+ty;clipW=Math.max(0,w);clipH=Math.max(0,h);canvas.restore();canvas.save();canvas.clipRect(clipX,clipY,clipX+clipW,clipY+clipH);}
    public void clipRect(int x,int y,int w,int h){int l=Math.max(clipX,x+tx),t=Math.max(clipY,y+ty);setClip(l-tx,t-ty,Math.max(0,Math.min(clipX+clipW,x+tx+w)-l),Math.max(0,Math.min(clipY+clipH,y+ty+h)-t));}
    public void fillRect(int x,int y,int w,int h){if(w<=0||h<=0)return;paint.setStyle(Paint.Style.FILL);canvas.drawRect(x+tx,y+ty,x+tx+w,y+ty+h,paint);}
    public void drawRect(int x,int y,int w,int h){if(w<0||h<0)return;drawLine(x,y,x+w,y);drawLine(x,y+h,x+w,y+h);drawLine(x,y,x,y+h);drawLine(x+w,y,x+w,y+h);}
    public void drawLine(int x,int y,int xx,int yy){paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(1);canvas.drawLine(x+tx+0.5f,y+ty+0.5f,xx+tx+0.5f,yy+ty+0.5f,paint);paint.setStyle(Paint.Style.FILL);fillRect(xx,yy,1,1);}
    public void fillRoundRect(int x,int y,int w,int h,int aw,int ah){round(x,y,w,h,aw,ah,false);}
    public void drawRoundRect(int x,int y,int w,int h,int aw,int ah){round(x,y,w+1,h+1,aw,ah,true);}
    private void round(int x,int y,int w,int h,int aw,int ah,boolean line){paint.setStyle(line?Paint.Style.STROKE:Paint.Style.FILL);canvas.drawRoundRect(x+tx,y+ty,x+tx+w,y+ty+h,aw/2f,ah/2f,paint);paint.setStyle(Paint.Style.FILL);}
    public void drawString(String s,int x,int y,int anchor){
        if((anchor&RIGHT)!=0)x-=font.stringWidth(s);else if((anchor&HCENTER)!=0)x-=font.stringWidth(s)/2;
        if((anchor&BOTTOM)!=0)y-=font.getHeight();
        if((anchor&BASELINE)==0)y+=font.getBaselinePosition();
        Paint p=new Paint(font.paint);p.setColor(paint.getColor());canvas.drawText(s,x+tx,y+ty,p);
    }
    public void drawSubstring(String s,int o,int n,int x,int y,int anchor){drawString(s.substring(o,o+n),x,y,anchor);}
    public void drawChars(char[] c,int o,int n,int x,int y,int anchor){drawString(new String(c,o,n),x,y,anchor);}
    public void drawChar(char c,int x,int y,int anchor){drawString(String.valueOf(c),x,y,anchor);}
    private int anchorX(int x,int width,int a){return (a&RIGHT)!=0?x-width:(a&HCENTER)!=0?x-width/2:x;}
    private int anchorY(int y,int height,int a){return (a&BOTTOM)!=0?y-height:(a&VCENTER)!=0?y-height/2:y;}
    public void drawImage(Image image,int x,int y,int a){canvas.drawBitmap(image.bitmap,anchorX(x,image.getWidth(),a)+tx,anchorY(y,image.getHeight(),a)+ty,null);}
    public void drawRegion(Image src,int sx,int sy,int w,int h,int transform,int x,int y,int anchor){
        if(w<=0||h<=0)return;
        if(transform<0||transform>7)throw new IllegalArgumentException("transform");
        Matrix m=new Matrix();
        switch(transform){case 1:m.setScale(1,-1);break;case 2:m.setScale(-1,1);break;case 3:m.setRotate(180);break;case 4:m.setScale(-1,1);m.postRotate(270);break;case 5:m.setRotate(90);break;case 6:m.setRotate(270);break;case 7:m.setScale(-1,1);m.postRotate(90);break;}
        Bitmap b=Bitmap.createBitmap(src.bitmap,sx,sy,w,h,m,false);
        canvas.drawBitmap(b,anchorX(x,b.getWidth(),anchor)+tx,anchorY(y,b.getHeight(),anchor)+ty,null);
        if(b!=src.bitmap)b.recycle();
    }
    public void drawRGB(int[] rgb,int offset,int scan,int x,int y,int w,int h,boolean alpha){
        if(w<=0||h<=0)return;canvas.drawBitmap(rgb,offset,scan,x+tx,y+ty,w,h,alpha,null);
    }
    public void setStrokeStyle(int style){}
}
